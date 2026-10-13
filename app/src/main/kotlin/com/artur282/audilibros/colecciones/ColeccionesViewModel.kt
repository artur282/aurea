package com.artur282.audilibros.colecciones

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.artur282.audilibros.AudilibrosApp
import com.artur282.audilibros.data.BookRepository
import com.artur282.audilibros.data.BookSort
import com.artur282.audilibros.data.CollectionEntity
import com.artur282.audilibros.data.CollectionRepository
import com.artur282.audilibros.data.LibraryFilter
import com.artur282.audilibros.data.TagEntity
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** Resumen de una serie derivada del campo `series` de los libros. */
data class SerieResumen(
    val nombre: String,
    val libros: Int,
)

data class ColeccionesUiState(
    val colecciones: List<CollectionEntity> = emptyList(),
    val conteoPorColeccion: Map<Long, Int> = emptyMap(),
    val etiquetas: List<TagEntity> = emptyList(),
    val conteoPorEtiqueta: Map<Long, Int> = emptyMap(),
    val series: List<SerieResumen> = emptyList(),
    val librosIndexados: Int = 0,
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
                series to todos.size
            }.collect { (series, total) ->
                _uiState.update { it.copy(series = series, librosIndexados = total) }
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

    companion object {
        fun factory(app: AudilibrosApp): ViewModelProvider.Factory = viewModelFactory {
            initializer { ColeccionesViewModel(app.collections, app.books) }
        }
    }
}
