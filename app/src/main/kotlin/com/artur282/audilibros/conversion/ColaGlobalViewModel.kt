package com.artur282.audilibros.conversion

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.artur282.audilibros.AudilibrosApp
import com.artur282.audilibros.data.BookQueueSummary
import com.artur282.audilibros.data.ConversionJobRepository
import com.artur282.audilibros.data.QueueRow
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * Estado observable de la cola global de conversión.
 *
 * @property cola trabajos activos de todos los libros (RUNNING primero, luego
 *   PENDING por antigüedad), con los títulos resueltos por SQL.
 * @property libros resumen por libro de todos sus trabajos, con los activos
 *   primero.
 * @property pausados libros que la cola dejó de reencolar tras cancelarlos.
 * @property completadosOcultos libros terminados que el usuario apartó de la
 *   vista con «Vaciar completados»; no se borra ni un trabajo.
 */
data class ColaGlobalUiState(
    val cola: List<QueueRow> = emptyList(),
    val libros: List<BookQueueSummary> = emptyList(),
    val pausados: Set<String> = emptySet(),
    val completadosOcultos: Set<String> = emptySet(),
    val error: String? = null,
) {

    /** Cola activa tal y como la pinta la pantalla. */
    val colaActiva: List<QueueRow> get() = cola

    /** Libros que la pantalla lista: los completados ocultos no se pintan. */
    val librosVisibles: List<BookQueueSummary>
        get() = libros.filterNot { it.completado && it.bookId in completadosOcultos }

    /** Hay algún libro completado sin apartar: se puede ofrecer «Vaciar completados». */
    val hayCompletados: Boolean
        get() = libros.any { it.completado && it.bookId !in completadosOcultos }

    /** No hay nada activo ni visible: la cola está vacía de verdad. */
    val vacia: Boolean get() = cola.isEmpty() && librosVisibles.isEmpty()
}

/**
 * Dueño de la cola de conversión global: observa los trabajos activos de todos
 * los libros y el resumen por libro, y traduce los botones de la pantalla a
 * operaciones de [ConversionQueue].
 *
 * La cola sigue convirtiendo **un capítulo a la vez entre libros**: las
 * acciones por libro (pausar, reanudar, reintentar) sólo cambian qué capítulo
 * elige la cola, nunca convierten en paralelo.
 */
class ColaGlobalViewModel(
    private val repository: ConversionJobRepository,
    private val queue: ConversionQueue,
) : ViewModel() {

    private val _uiState = MutableStateFlow(ColaGlobalUiState())
    val uiState: StateFlow<ColaGlobalUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            combine(
                repository.observeQueue(),
                repository.observeSummaries(),
                queue.pausados,
            ) { cola, libros, pausados ->
                Triple(cola, libros, pausados)
            }
                .catch { error ->
                    _uiState.update { it.copy(error = error.readableMessage()) }
                }
                .collect { (cola, libros, pausados) ->
                    _uiState.update { it.copy(cola = cola, libros = libros, pausados = pausados) }
                }
        }
    }

    /** Pausa el libro: cancela su trabajo y deja sus capítulos para retomarlo. */
    fun onCancelar(bookId: String) = ejecutar { queue.cancelBook(bookId) }

    /** Levanta la pausa y devuelve el libro a la cola. */
    fun onReanudar(bookId: String) = ejecutar { queue.resumeBook(bookId) }

    /**
     * Reintenta el libro: los `FAILED` vuelven a `PENDING` y los `EVICTED`
     * (liberados por la caché) se reencolan. Un `DONE` conserva su audio.
     */
    fun onReintentar(bookId: String) = ejecutar {
        queue.retryBook(bookId)
        queue.retryEvicted(bookId)
    }

    /**
     * Acepta un libro terminado: lo aparta de la lista para que la cola sólo
     * muestre lo que aún tiene trabajo. No borra audio ni trabajos; si el libro
     * recibe capítulos nuevos, vuelve a aparecer.
     */
    fun onVaciarCompletados() {
        _uiState.update { state ->
            state.copy(
                completadosOcultos = state.completadosOcultos +
                    state.libros.filter { it.completado }.map { it.bookId },
            )
        }
    }

    private fun ejecutar(accion: suspend () -> Unit) {
        _uiState.update { it.copy(error = null) }
        viewModelScope.launch {
            try {
                accion()
            } catch (cancelada: CancellationException) {
                throw cancelada
            } catch (error: Exception) {
                _uiState.update { it.copy(error = error.readableMessage()) }
            }
        }
    }

    private fun Throwable.readableMessage(): String =
        message?.takeIf { it.isNotBlank() } ?: this::class.java.simpleName

    companion object {
        /** Cablea la pantalla con el contenedor de la app (producción). */
        fun factory(app: AudilibrosApp): ViewModelProvider.Factory = viewModelFactory {
            initializer { ColaGlobalViewModel(app.conversionJobs, app.conversionQueue) }
        }
    }
}
