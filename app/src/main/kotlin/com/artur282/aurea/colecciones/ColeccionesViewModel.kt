package com.artur282.aurea.colecciones

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.artur282.aurea.AureaApp
import com.artur282.aurea.data.BookEntity
import com.artur282.aurea.data.BookRepository
import com.artur282.aurea.data.BookSort
import com.artur282.aurea.data.CollectionEntity
import com.artur282.aurea.data.CollectionRepository
import com.artur282.aurea.data.LibraryFilter
import com.artur282.aurea.data.LibraryRow
import com.artur282.aurea.data.TagEntity
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** Resumen de una serie derivada del campo `series` de los libros. */
data class SerieResumen(
    val nombre: String,
    val libros: Int,
)

/** Colección o etiqueta abierta para ver y editar sus libros. */
enum class TipoOrganizacion { COLECCION, ETIQUETA }

data class OrganizacionSeleccionada(
    val id: Long,
    val nombre: String,
    val tipo: TipoOrganizacion,
)

data class ColeccionesUiState(
    val colecciones: List<CollectionEntity> = emptyList(),
    val conteoPorColeccion: Map<Long, Int> = emptyMap(),
    val etiquetas: List<TagEntity> = emptyList(),
    val conteoPorEtiqueta: Map<Long, Int> = emptyMap(),
    val series: List<SerieResumen> = emptyList(),
    val librosIndexados: Int = 0,
    val libros: List<LibraryRow> = emptyList(),
)

/**
 * Dueño del estado de la pantalla Colecciones y Etiquetas (fase 8): observa el
 * catálogo y sus cruces en Room y expone crear/borrar. Las series no viven en
 * una tabla propia: se agrupan aquí a partir de los libros.
 */
class ColeccionesViewModel(
    private val collections: CollectionRepository,
    private val books: BookRepository,
) : ViewModel() {

    private val _uiState = MutableStateFlow(ColeccionesUiState())
    val uiState: StateFlow<ColeccionesUiState> = _uiState.asStateFlow()

    private val _seleccion = MutableStateFlow<OrganizacionSeleccionada?>(null)
    val seleccion: StateFlow<OrganizacionSeleccionada?> = _seleccion.asStateFlow()

    /** Libros de la colección o etiqueta abierta, en orden alfabético. */
    @OptIn(ExperimentalCoroutinesApi::class)
    val librosDeSeleccion: StateFlow<List<BookEntity>> = _seleccion
        .flatMapLatest { elegida ->
            when (elegida?.tipo) {
                TipoOrganizacion.COLECCION -> collections.observeBooksForCollection(elegida.id)
                TipoOrganizacion.ETIQUETA -> collections.observeBooksForTag(elegida.id)
                null -> flowOf(emptyList())
            }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    init {
        viewModelScope.launch {
            collections.observeCollections().collect { lista ->
                _uiState.update { it.copy(colecciones = lista) }
            }
        }
        viewModelScope.launch {
            collections.observeCollectionCounts().collect { conteos ->
                _uiState.update { it.copy(conteoPorColeccion = conteos) }
            }
        }
        viewModelScope.launch {
            collections.observeTags().collect { lista ->
                _uiState.update { it.copy(etiquetas = lista) }
            }
        }
        viewModelScope.launch {
            collections.observeTagCounts().collect { conteos ->
                _uiState.update { it.copy(conteoPorEtiqueta = conteos) }
            }
        }
        viewModelScope.launch {
            combine(
                books.observeLibrary(BookSort.SERIES, LibraryFilter.TODOS, null),
                books.observeLibrary(BookSort.RECENT, LibraryFilter.TODOS, null),
            ) { porSerie, todos ->
                val series = porSerie
                    .mapNotNull { it.book.series?.takeIf(String::isNotBlank) }
                    .groupingBy { it }
                    .eachCount()
                    .map { (nombre, libros) -> SerieResumen(nombre, libros) }
                    .sortedBy { it.nombre.lowercase() }
                series to todos
            }.collect { (series, todos) ->
                _uiState.update {
                    it.copy(
                        series = series,
                        librosIndexados = todos.size,
                        libros = todos,
                    )
                }
            }
        }
    }

    fun crearColeccion(nombre: String) {
        val limpio = nombre.trim()
        if (limpio.isEmpty()) return
        viewModelScope.launch { collections.createCollection(limpio) }
    }

    fun borrarColeccion(id: Long) {
        viewModelScope.launch { collections.deleteCollection(id) }
    }

    fun crearEtiqueta(nombre: String) {
        val limpio = nombre.trim()
        if (limpio.isEmpty()) return
        viewModelScope.launch { collections.createTag(limpio) }
    }

    fun borrarEtiqueta(id: Long) {
        viewModelScope.launch { collections.deleteTag(id) }
    }

    fun abrirOrganizacion(elegida: OrganizacionSeleccionada) {
        _seleccion.value = elegida
    }

    fun cerrarOrganizacion() {
        _seleccion.value = null
    }

    /** Renombra la colección/etiqueta abierta y refresca su cabecera. */
    fun renombrarAbierta(nombre: String) {
        val limpio = nombre.trim()
        val actual = _seleccion.value ?: return
        if (limpio.isEmpty() || limpio == actual.nombre) return
        viewModelScope.launch {
            when (actual.tipo) {
                TipoOrganizacion.COLECCION -> collections.renameCollection(actual.id, limpio)
                TipoOrganizacion.ETIQUETA -> collections.renameTag(actual.id, limpio)
            }
            _seleccion.value = actual.copy(nombre = limpio)
        }
    }

    fun agregarLibro(bookId: String) {
        val actual = _seleccion.value ?: return
        viewModelScope.launch {
            when (actual.tipo) {
                TipoOrganizacion.COLECCION ->
                    collections.addBookToCollection(bookId, actual.id)
                TipoOrganizacion.ETIQUETA -> collections.addBookTag(bookId, actual.id)
            }
        }
    }

    fun quitarLibro(bookId: String) {
        val actual = _seleccion.value ?: return
        viewModelScope.launch {
            when (actual.tipo) {
                TipoOrganizacion.COLECCION ->
                    collections.removeBookFromCollection(bookId, actual.id)
                TipoOrganizacion.ETIQUETA -> collections.removeBookTag(bookId, actual.id)
            }
        }
    }

    companion object {
        fun factory(app: AureaApp): ViewModelProvider.Factory = viewModelFactory {
            initializer { ColeccionesViewModel(app.collections, app.books) }
        }
    }
}
