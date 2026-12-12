package com.artur282.aurea.biblioteca

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.artur282.aurea.AureaApp
import com.artur282.aurea.conversion.ConversionQueue
import com.artur282.aurea.data.BookRepository
import com.artur282.aurea.data.BookSort
import com.artur282.aurea.data.ChapterRepository
import com.artur282.aurea.data.LibraryFilter
import com.artur282.aurea.voz.MENSAJE_VOZ_EN_PREPARACION
import com.artur282.aurea.voz.VoiceResolver
import com.artur282.aurea.data.LibraryRow
import com.artur282.aurea.data.ListeningSessionRepository
import com.artur282.aurea.data.settings.AjustesDeReproduccion
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * Estado observable de la Biblioteca. [query] es el texto del campo (inmediato
 * al teclear) y [books] son siempre las filas que devuelve la consulta SQL
 * vigente: la UI no ordena ni filtra nada.
 */
data class BibliotecaUiState(
    val sort: BookSort = BookSort.RECENT,
    val filter: LibraryFilter = LibraryFilter.TODOS,
    val query: String = "",
    val books: List<LibraryRow> = emptyList(),
    val importing: ImportProgress? = null,
    val importReport: ImportReport? = null,
    val loading: Boolean = true,
    val error: String? = null,
    val seleccion: Set<String> = emptySet(),
    val minutosHoyMs: Long = 0L,
    val velocidad: Float = AjustesDeReproduccion.VELOCIDAD_POR_DEFECTO,
) {

    /**
     * Libros con punto de reanudación guardado, el más reciente primero
     * (carrusel «Continuar escuchando»). La verdad es `progress`: un libro
     * abierto sin fila de progreso no se puede continuar y no aparece. Se
     * repiten con la rejilla a propósito: el carrusel es un atajo.
     */
    val continuarEscuchando: List<LibraryRow>
        get() = books.filter { it.progress != null }
            .sortedByDescending { it.progress?.updatedAt }

    /**
     * Filas de la rejilla: **toda** la biblioteca, en el orden de la consulta.
     * El carrusel es un atajo de «Continuar escuchando», no un reparto: si la
     * rejilla excluyera lo empezado, un libro desaparecería de «Tus
     * Documentos» en cuanto se abriera una vez.
     */
    val rejilla: List<LibraryRow>
        get() = books

    /** Hay búsqueda o chip activo: con la lista vacía, «sin resultados». */
    val hayBusqueda: Boolean
        get() = query.isNotBlank() || filter != LibraryFilter.TODOS

    /** Biblioteca sin nada que mostrar (CTA de importar). */
    val estaVacia: Boolean
        get() = !loading && books.isEmpty() && !hayBusqueda

    /** La consulta vigente no devuelve filas (estado «sin resultados»). */
    val sinResultados: Boolean
        get() = !loading && books.isEmpty() && hayBusqueda

    /** Hay al menos un libro marcado: la rejilla está en modo selección. */
    val enModoSeleccion: Boolean get() = seleccion.isNotEmpty()
}

/**
 * Dueño de la consulta de la Biblioteca y de la importación.
 *
 * Orden, filtro y búsqueda sólo cambian el SQL que se pide a
 * [BookRepository.observeLibrary]; Room reejecuta el `Flow` con cada cambio y
 * nada se recarga ni se reordena en memoria. La búsqueda espera un debounce de
 * [RETARDO_BUSQUEDA_MS] para no consultar en cada pulsación (el campo de texto
 * sí se actualiza al momento). La importación publica «X de N», el informe y el
 * error; [reintentar] repite la última importación.
 *
 * La pulsación larga entra en modo selección: [onToggleSeleccion] alterna libros
 * y [onConvertirSeleccionados] los encola todos —los capítulos ya `DONE` no se
 * reencolan— y deja que la [ConversionQueue] los convierta en serie.
 */
class BibliotecaViewModel(
    private val books: BookRepository,
    private val importador: ImportadorBiblioteca,
    private val queue: ConversionQueue,
    private val chapters: ChapterRepository,
    private val sesiones: ListeningSessionRepository,
    private val velocidadPorDefecto: Flow<Float> =
        flowOf(AjustesDeReproduccion.VELOCIDAD_POR_DEFECTO),
    private val vozDisponible: () -> Boolean = { true },
    private val retardoBusquedaMs: Long = RETARDO_BUSQUEDA_MS,
) : ViewModel() {

    private val _uiState = MutableStateFlow(BibliotecaUiState())
    val uiState: StateFlow<BibliotecaUiState> = _uiState.asStateFlow()

    private val sort = MutableStateFlow(BookSort.RECENT)
    private val filter = MutableStateFlow(LibraryFilter.TODOS)
    private val busqueda = MutableStateFlow("")

    private var busquedaJob: Job? = null
    private var ultimaImportacion: SolicitudImportacion? = null
    private var importacionEnCurso: Job? = null

    init {
        observarBiblioteca()
        observarMinutosDeHoy()
        observarVelocidad()
    }

    fun onSort(nuevo: BookSort) {
        _uiState.update { it.copy(sort = nuevo) }
        sort.value = nuevo
    }

    fun onFilter(nuevo: LibraryFilter) {
        _uiState.update { it.copy(filter = nuevo) }
        filter.value = nuevo
    }

    /** Texto de búsqueda: el campo se pinta ya; la consulta espera el debounce. */
    fun onQuery(texto: String) {
        _uiState.update { it.copy(query = texto) }
        busquedaJob?.cancel()
        busquedaJob = viewModelScope.launch {
            delay(retardoBusquedaMs)
            busqueda.value = texto
        }
    }

    /** Importa las URIs del picker múltiple de SAF. */
    fun onImport(uris: List<Uri>) {
        if (uris.isEmpty()) return
        lanzarImportacion(
            SolicitudImportacion(total = uris.size) { onProgress ->
                importador.importar(uris, onProgress)
            },
        )
    }

    /** Escanea la carpeta elegida con SAF y importa sus EPUB/PDF. */
    fun onImportarCarpeta(treeUri: Uri) {
        lanzarImportacion(
            SolicitudImportacion(total = 0) { onProgress ->
                importador.importarCarpeta(treeUri, onProgress)
            },
        )
    }

    /** Importa el ZIP de un bundle ya convertido por Aurea Studio. */
    fun onImportarAurea(uri: Uri) {
        lanzarImportacion(
            SolicitudImportacion(total = 1) { onProgress ->
                importador.importarAurea(uri, onProgress)
            },
        )
    }

    /** Cancela el barrido o la importación en curso. */
    fun onCancelarImportacion() {
        val enCurso = importacionEnCurso ?: return
        importacionEnCurso = null
        enCurso.cancel()
        _uiState.update { it.copy(importing = null) }
    }

    /** Repite la última importación (tras un error). */
    fun reintentar() {
        ultimaImportacion?.let(::lanzarImportacion)
    }

    /** Cierra el informe de la última importación (importados/duplicados/fallos). */
    fun onDescartarInforme() {
        _uiState.update { it.copy(importReport = null) }
    }

    /** Pulsación larga: entra en modo selección marcando el libro pulsado. */
    fun onPulsacionLarga(bookId: String) {
        _uiState.update { it.copy(seleccion = it.seleccion + bookId) }
    }

    /** Alterna el libro en la selección (toque normal en modo selección). */
    fun onToggleSeleccion(bookId: String) {
        _uiState.update { estado ->
            estado.copy(
                seleccion = if (bookId in estado.seleccion) {
                    estado.seleccion - bookId
                } else {
                    estado.seleccion + bookId
                },
            )
        }
    }

    /** Marca todos los libros de la consulta vigente. */
    fun onSeleccionarTodos() {
        _uiState.update { estado ->
            estado.copy(seleccion = estado.books.map { fila -> fila.book.id }.toSet())
        }
    }

    /** Sale del modo selección sin encolar nada. */
    fun onLimpiarSeleccion() {
        _uiState.update { it.copy(seleccion = emptySet()) }
    }

    /**
     * Encola todos los capítulos de cada libro seleccionado: los ya `DONE` no
     * se reencolan (el alta ignora lo existente) y [ConversionQueue] los
     * convierte en serie, un capítulo a la vez entre libros. Al terminar, la
     * selección se limpia.
     */
    fun onConvertirSeleccionados() {
        val ids = _uiState.value.seleccion.toList()
        if (ids.isEmpty()) return
        if (!vozDisponible()) {
            _uiState.update { it.copy(error = MENSAJE_VOZ_EN_PREPARACION) }
            return
        }
        _uiState.update { it.copy(error = null) }
        viewModelScope.launch {
            try {
                ids.forEach { bookId ->
                    queue.enqueueBook(bookId, chapters.forBook(bookId).map { it.index })
                }
                _uiState.update { it.copy(seleccion = emptySet()) }
            } catch (cancelada: CancellationException) {
                throw cancelada
            } catch (error: Exception) {
                _uiState.update { it.copy(error = error.readableMessage()) }
            }
        }
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    private fun observarBiblioteca() {
        viewModelScope.launch {
            combine(sort, filter, busqueda) { orden, chip, texto ->
                Consulta(orden, chip, texto)
            }
                .flatMapLatest { consulta ->
                    books.observeLibrary(
                        sort = consulta.sort,
                        filter = consulta.filter,
                        query = consulta.query.ifBlank { null },
                    )
                }
                .catch { error ->
                    _uiState.update { it.copy(loading = false, error = error.readableMessage()) }
                }
                .collect { filas ->
                    _uiState.update { it.copy(books = filas, loading = false) }
                }
        }
    }

    /** Velocidad por defecto de los ajustes: el hero ajusta el restante. */
    private fun observarVelocidad() {
        viewModelScope.launch {
            velocidadPorDefecto.collect { velocidad ->
                _uiState.update { it.copy(velocidad = velocidad) }
            }
        }
    }

    /** Minutos escuchados hoy para la píldora de la cabecera (fase 8). */
    private fun observarMinutosDeHoy() {
        viewModelScope.launch {
            sesiones.observePerDay(days = 1).collect { filas ->
                _uiState.update { it.copy(minutosHoyMs = filas.lastOrNull()?.totalMs ?: 0L) }
            }
        }
    }

    private fun lanzarImportacion(solicitud: SolicitudImportacion) {        if (_uiState.value.importing != null) return
        ultimaImportacion = solicitud
        _uiState.update {
            it.copy(
                importing = ImportProgress(current = 0, total = solicitud.total, title = ""),
                importReport = null,
                error = null,
            )
        }
        importacionEnCurso = viewModelScope.launch {
            try {
                val informe = solicitud.ejecutar { progreso ->
                    _uiState.update { it.copy(importing = progreso) }
                }
                _uiState.update { it.copy(importing = null, importReport = informe) }
            } catch (cancelada: CancellationException) {
                throw cancelada
            } catch (error: Exception) {
                _uiState.update { it.copy(importing = null, error = error.readableMessage()) }
            }
        }
    }

    private fun Throwable.readableMessage(): String =
        message?.takeIf { it.isNotBlank() } ?: this::class.java.simpleName

    /** Orden + chip + búsqueda ya debounced: lo que se traduce a SQL. */
    private data class Consulta(
        val sort: BookSort,
        val filter: LibraryFilter,
        val query: String,
    )

    private class SolicitudImportacion(
        val total: Int,
        val ejecutar: suspend ((ImportProgress) -> Unit) -> ImportReport,
    )

    companion object {
        /** Debounce de la búsqueda: consultar sólo cuando se deja de teclear. */
        const val RETARDO_BUSQUEDA_MS = 150L

        /** Cablea la pantalla con el contenedor de la app (producción). */
        fun factory(app: AureaApp): ViewModelProvider.Factory = viewModelFactory {
            initializer {
                BibliotecaViewModel(
                    books = app.books,
                    importador = app.importadorBiblioteca,
                    queue = app.conversionQueue,
                    chapters = app.chapters,
                    sesiones = app.listeningSessions,
                    velocidadPorDefecto = app.settings.velocidadPorDefecto,
                    vozDisponible = { VoiceResolver.resolve(app) != null },
                )
            }
        }
    }
}
