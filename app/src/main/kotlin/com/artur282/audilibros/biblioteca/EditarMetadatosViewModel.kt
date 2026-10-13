package com.artur282.audilibros.biblioteca

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.artur282.audilibros.AudilibrosApp
import com.artur282.audilibros.data.BookEntity
import com.artur282.audilibros.data.BookRepository
import com.artur282.audilibros.data.CollectionEntity
import com.artur282.audilibros.data.CollectionRepository
import com.artur282.audilibros.data.MetadataPatch
import com.artur282.audilibros.data.TagEntity
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** Campos editables del formulario, tal y como se teclean (sin normalizar). */
data class CamposMetadatos(
    val titulo: String = "",
    val autor: String = "",
    val serie: String = "",
    val numeroSerie: String = "",
    val idioma: String = "",
)

/**
 * Estado del editor. [guardado] es la señal de un solo uso que cierra la hoja;
 * [tituloObligatorio] pinta el error del campo y [etiquetas]/[colecciones] son
 * los chips ya asignados al libro, con sus catálogos para no duplicar nombres.
 */
data class EditarMetadatosUiState(
    val campos: CamposMetadatos = CamposMetadatos(),
    val saving: Boolean = false,
    val error: String? = null,
    val tituloObligatorio: Boolean = false,
    val guardado: Boolean = false,
    val etiquetas: List<TagEntity> = emptyList(),
    val colecciones: List<CollectionEntity> = emptyList(),
    val catalogoEtiquetas: List<TagEntity> = emptyList(),
    val catalogoColecciones: List<CollectionEntity> = emptyList(),
    val cargando: Boolean = true,
)

/**
 * Dueño del formulario de edición de metadatos: carga el libro, valida antes
 * de escribir y guarda con [BookRepository.updateMetadata]. Etiquetas y
 * colecciones (decisión 4 de la fase: chips, sin pantalla propia) se asignan
 * y quitan al momento a través de [CollectionRepository].
 */
class EditarMetadatosViewModel(
    private val bookId: String,
    private val books: BookRepository,
    private val collections: CollectionRepository,
) : ViewModel() {

    private val _uiState = MutableStateFlow(EditarMetadatosUiState())
    val uiState: StateFlow<EditarMetadatosUiState> = _uiState.asStateFlow()

    init {
        cargarLibro()
        observarEtiquetas()
        observarColecciones()
    }

    fun onTituloChange(valor: String) = actualizar { it.copy(titulo = valor) }

    fun onAutorChange(valor: String) = actualizar { it.copy(autor = valor) }

    fun onSerieChange(valor: String) = actualizar { it.copy(serie = valor) }

    fun onNumeroSerieChange(valor: String) = actualizar { it.copy(numeroSerie = valor) }

    fun onIdiomaChange(valor: String) = actualizar { it.copy(idioma = valor) }

    /** Valida título y volumen; escribe sólo si ambos son válidos. */
    fun onGuardar() {
        val campos = _uiState.value.campos
        val titulo = campos.titulo.trim()
        if (titulo.isEmpty()) {
            _uiState.update { it.copy(tituloObligatorio = true, error = TITULO_OBLIGATORIO) }
            return
        }
        val numero = campos.numeroSerie.trim()
        val seriesIndex = if (numero.isEmpty()) null else numero.toIntOrNull()?.takeIf { it > 0 }
        if (numero.isNotEmpty() && seriesIndex == null) {
            _uiState.update { it.copy(error = NUMERO_INVALIDO) }
            return
        }

        _uiState.update { it.copy(saving = true, error = null, tituloObligatorio = false) }
        viewModelScope.launch {
            try {
                val filas = books.updateMetadata(
                    bookId = bookId,
                    patch = MetadataPatch(
                        title = titulo,
                        author = campos.autor.trim().ifEmpty { null },
                        series = campos.serie.trim().ifEmpty { null },
                        seriesIndex = seriesIndex,
                        language = campos.idioma.trim().ifEmpty { null },
                    ),
                )
                if (filas == 0) {
                    _uiState.update { it.copy(saving = false, error = "El libro ya no existe") }
                } else {
                    _uiState.update { it.copy(saving = false, guardado = true) }
                }
            } catch (cancelada: CancellationException) {
                throw cancelada
            } catch (error: Exception) {
                _uiState.update { it.copy(saving = false, error = error.readableMessage()) }
            }
        }
    }

    /** Crea la etiqueta si no existe (sin distinguir mayúsculas) y la asigna. */
    fun onAgregarEtiqueta(nombre: String) {
        val limpio = nombre.trim()
        if (limpio.isEmpty()) return
        viewModelScope.launch {
            try {
                val existente = _uiState.value.catalogoEtiquetas
                    .firstOrNull { it.name.equals(limpio, ignoreCase = true) }
                val id = existente?.id ?: collections.createTag(limpio)
                collections.addBookTag(bookId, id)
            } catch (cancelada: CancellationException) {
                throw cancelada
            } catch (error: Exception) {
                _uiState.update { it.copy(error = error.readableMessage()) }
            }
        }
    }

    fun onQuitarEtiqueta(id: Long) {
        viewModelScope.launch {
            try {
                collections.removeBookTag(bookId, id)
            } catch (cancelada: CancellationException) {
                throw cancelada
            } catch (error: Exception) {
                _uiState.update { it.copy(error = error.readableMessage()) }
            }
        }
    }

    /** Crea la colección si no existe (sin distinguir mayúsculas) y la asigna. */
    fun onAgregarColeccion(nombre: String) {
        val limpio = nombre.trim()
        if (limpio.isEmpty()) return
        viewModelScope.launch {
            try {
                val existente = _uiState.value.catalogoColecciones
                    .firstOrNull { it.name.equals(limpio, ignoreCase = true) }
                val id = existente?.id ?: collections.createCollection(limpio)
                collections.addBookToCollection(bookId, id)
            } catch (cancelada: CancellationException) {
                throw cancelada
            } catch (error: Exception) {
                _uiState.update { it.copy(error = error.readableMessage()) }
            }
        }
    }

    fun onQuitarColeccion(id: Long) {
        viewModelScope.launch {
            try {
                collections.removeBookFromCollection(bookId, id)
            } catch (cancelada: CancellationException) {
                throw cancelada
            } catch (error: Exception) {
                _uiState.update { it.copy(error = error.readableMessage()) }
            }
        }
    }

    /** La hoja se cerró: limpia la señal de guardado y el error pendiente. */
    fun onEdicionCerrada() {
        _uiState.update { it.copy(guardado = false, error = null) }
    }

    private fun actualizar(cambio: (CamposMetadatos) -> CamposMetadatos) {
        _uiState.update {
            it.copy(campos = cambio(it.campos), tituloObligatorio = false, error = null)
        }
    }

    private fun cargarLibro() {
        viewModelScope.launch {
            try {
                val book = books.find(bookId)
                _uiState.update {
                    it.copy(campos = book?.aCampos() ?: it.campos, cargando = false)
                }
            } catch (cancelada: CancellationException) {
                throw cancelada
            } catch (error: Exception) {
                _uiState.update { it.copy(cargando = false, error = error.readableMessage()) }
            }
        }
    }

    private fun observarEtiquetas() {
        viewModelScope.launch {
            collections.observeTagsForBook(bookId)
                .catch { error -> _uiState.update { it.copy(error = error.readableMessage()) } }
                .collect { lista -> _uiState.update { it.copy(etiquetas = lista) } }
        }
        viewModelScope.launch {
            collections.observeTags()
                .catch { error -> _uiState.update { it.copy(error = error.readableMessage()) } }
                .collect { lista -> _uiState.update { it.copy(catalogoEtiquetas = lista) } }
        }
    }

    private fun observarColecciones() {
        viewModelScope.launch {
            collections.observeCollectionsForBook(bookId)
                .catch { error -> _uiState.update { it.copy(error = error.readableMessage()) } }
                .collect { lista -> _uiState.update { it.copy(colecciones = lista) } }
        }
        viewModelScope.launch {
            collections.observeCollections()
                .catch { error -> _uiState.update { it.copy(error = error.readableMessage()) } }
                .collect { lista -> _uiState.update { it.copy(catalogoColecciones = lista) } }
        }
    }

    companion object {
        const val TITULO_OBLIGATORIO = "El título es obligatorio"
        const val NUMERO_INVALIDO = "El número de serie debe ser un número positivo"

        /** Cablea la hoja con el contenedor de la app (producción). */
        fun factory(app: AudilibrosApp, bookId: String): ViewModelProvider.Factory =
            viewModelFactory {
                initializer {
                    EditarMetadatosViewModel(
                        bookId = bookId,
                        books = app.books,
                        collections = app.collections,
                    )
                }
            }
    }
}

private fun BookEntity.aCampos() = CamposMetadatos(
    titulo = title,
    autor = author.orEmpty(),
    serie = series.orEmpty(),
    numeroSerie = seriesIndex?.toString().orEmpty(),
    idioma = language.orEmpty(),
)

private fun Throwable.readableMessage(): String =
    message?.takeIf { it.isNotBlank() } ?: this::class.java.simpleName
