package com.artur282.audilibros.almacenamiento

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.artur282.audilibros.AudilibrosApp
import com.artur282.audilibros.data.BookRepository
import com.artur282.audilibros.data.BookSort
import com.artur282.audilibros.data.LibraryFilter
import com.artur282.audilibros.data.LibraryRow
import com.artur282.audilibros.data.settings.AjustesDeCache
import com.artur282.audilibros.voz.VoiceCatalog
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** Un libro de la lista de anclaje: lo mínimo para pintar y alternar el ancla. */
data class LibroAnclable(
    val id: String,
    val title: String,
    val author: String?,
    val pinned: Boolean,
)

/**
 * Estado observable de la pantalla de almacenamiento. [vocesBytes] no sale de
 * [CacheManager] porque las voces viven fuera de `ConversionStorage`; se mide
 * con [VoiceCatalog]. [reporte] es el resultado de la última liberación.
 */
data class AlmacenamientoUiState(
    val cargando: Boolean = true,
    val usage: StorageUsage = StorageUsage(),
    val vocesBytes: Long = 0,
    val limiteBytes: Long = AjustesDeCache.LIMITE_POR_DEFECTO,
    val libros: List<LibroAnclable> = emptyList(),
    val ocupado: Boolean = false,
    val reporte: EvictionReport? = null,
    val error: String? = null,
) {
    /** Todo lo que ocupa la app: caché de audio, libros, voces y texto preparado. */
    val totalBytes: Long get() = usage.totalBytes + vocesBytes

    /** La caché de audio supera el límite: el botón de ajustar tiene sentido. */
    val superaLimite: Boolean get() = usage.audioBytes > limiteBytes
}

/**
 * Dueño de la pantalla de almacenamiento: publica el uso real de disco, el
 * límite persistido y los libros anclables, y traduce las acciones a
 * operaciones de [CacheManager] y [BookRepository].
 *
 * El filtro de «lo que suena» vive aquí, no en el SQL: [playingBookId] sale
 * del estado del reproductor y ningún candidato de ese libro se desaloja.
 *
 * @param playingBookId libro en reproducción, o `null` si no suena nada.
 * @param vocesBytes medidor del catálogo de voces; inyectable en tests.
 * @param ioDispatcher dispatcher del trabajo de disco; inyectable en tests.
 */
class AlmacenamientoViewModel(
    private val cache: CacheManager,
    private val books: BookRepository,
    private val settings: AjustesDeCache,
    private val playingBookId: () -> String?,
    private val vocesBytes: suspend () -> Long,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
) : ViewModel() {

    private val _uiState = MutableStateFlow(AlmacenamientoUiState())
    val uiState: StateFlow<AlmacenamientoUiState> = _uiState.asStateFlow()

    init {
        observarAjustes()
        observarLibros()
        onRefrescar()
    }

    /** Persiste el límite elegido (los chips de 2/4/8 GB). */
    fun onLimite(bytes: Long) = enDisco { settings.setCacheLimitBytes(bytes) }

    /** Ancla o desancla un libro: sus capítulos dejan o vuelven a ser candidatos. */
    fun onAnclar(bookId: String, pinned: Boolean) = enDisco { books.setPinned(bookId, pinned) }

    /** «Liberar escuchados»: desaloja todo el audio ya escuchado que la política permite. */
    fun onLiberarEscuchados() = desalojar { cache.evictListened(playingBookId()) }

    /** «Ajustar al límite»: desaloja lo mínimo, del más antiguo al más reciente. */
    fun onAjustarAlLimite() = desalojar {
        cache.enforceLimit(_uiState.value.limiteBytes, playingBookId())
    }

    /** Relee el uso de disco (al volver a la pantalla o tras una conversión). */
    fun onRefrescar() = enDisco { actualizarUso() }

    /** El usuario ya vio el error; se limpia. */
    fun onErrorVisto() {
        _uiState.update { it.copy(error = null) }
    }

    private fun observarAjustes() {
        viewModelScope.launch {
            settings.cacheLimitBytes.collect { limite ->
                _uiState.update { it.copy(limiteBytes = limite) }
            }
        }
    }

    private fun observarLibros() {
        viewModelScope.launch {
            books.observeLibrary(BookSort.TITLE, LibraryFilter.TODOS, null)
                .catch { error -> _uiState.update { it.copy(error = error.readableMessage()) } }
                .collect { filas ->
                    _uiState.update { it.copy(libros = filas.map(LibraryRow::aAnclable)) }
                }
        }
    }

    private fun desalojar(accion: suspend () -> EvictionReport) {
        viewModelScope.launch(ioDispatcher) {
            _uiState.update { it.copy(ocupado = true, error = null) }
            try {
                val reporte = accion()
                actualizarUso()
                _uiState.update { it.copy(ocupado = false, reporte = reporte) }
            } catch (cancelada: CancellationException) {
                throw cancelada
            } catch (error: Exception) {
                _uiState.update { it.copy(ocupado = false, error = error.readableMessage()) }
            }
        }
    }

    private suspend fun actualizarUso() {
        val uso = cache.usage()
        val voces = vocesBytes()
        _uiState.update { it.copy(usage = uso, vocesBytes = voces, cargando = false) }
    }

    private fun enDisco(accion: suspend () -> Unit) {
        viewModelScope.launch(ioDispatcher) {
            try {
                accion()
            } catch (cancelada: CancellationException) {
                throw cancelada
            } catch (error: Exception) {
                _uiState.update { it.copy(error = error.readableMessage()) }
            }
        }
    }

    companion object {
        /** Cablea la pantalla con el contenedor de la app (producción). */
        fun factory(app: AudilibrosApp): ViewModelProvider.Factory = viewModelFactory {
            initializer {
                AlmacenamientoViewModel(
                    cache = app.cacheManager,
                    books = app.books,
                    settings = app.settings,
                    playingBookId = {
                        app.playbackConnectionIfStarted?.state?.value?.bookId
                    },
                    vocesBytes = { VoiceCatalog.list(app).sumOf { it.sizeBytes } },
                )
            }
        }
    }
}

private fun LibraryRow.aAnclable(): LibroAnclable = LibroAnclable(
    id = book.id,
    title = book.title,
    author = book.author,
    pinned = book.pinned,
)

private fun Throwable.readableMessage(): String =
    message?.takeIf { it.isNotBlank() } ?: this::class.java.simpleName
