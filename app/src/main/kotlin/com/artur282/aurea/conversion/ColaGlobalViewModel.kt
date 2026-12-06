package com.artur282.aurea.conversion

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.artur282.aurea.AureaApp
import com.artur282.aurea.data.BookQueueSummary
import com.artur282.aurea.data.BookRepository
import com.artur282.aurea.data.ConversionJobRepository
import com.artur282.aurea.data.JobState
import com.artur282.aurea.data.QueueRow
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** Autor y portada de un libro, para su tarjeta de la cola. */
data class LibroEnColaUi(
    val autor: String?,
    val portada: String?,
)

/**
 * Estado observable de la cola global de conversión.
 *
 * @property cola trabajos activos de todos los libros (RUNNING primero, luego
 *   PENDING por antigüedad), con los títulos resueltos por SQL.
 * @property libros resumen por libro de todos sus trabajos, con los activos
 *   primero.
 * @property fichas autor y portada por libro, leídos de la biblioteca; un
 *   libro sin fila en la tabla de libros simplemente no tiene ficha.
 * @property pausados libros que la cola dejó de reencolar tras cancelarlos.
 * @property completadosOcultos libros terminados que el usuario apartó de la
 *   vista con «Vaciar completados»; no se borra ni un trabajo.
 */
data class ColaGlobalUiState(
    val cola: List<QueueRow> = emptyList(),
    val libros: List<BookQueueSummary> = emptyList(),
    val fichas: Map<String, LibroEnColaUi> = emptyMap(),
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

    /** Resumen de la cabecera: totales, libro activo y porcentaje global. */
    val resumen: ResumenColaGlobal
        get() = resumenDeCola(cola, librosVisibles, pausados)

    /**
     * Queda algo que el usuario pueda resolver: capítulos en curso o en cola,
     * fallidos o liberados por la caché. Un libro sólo terminado no cuenta.
     */
    val hayTrabajoPendiente: Boolean
        get() = cola.isNotEmpty() ||
            librosVisibles.any { it.activos > 0 || it.failed > 0 || it.evicted > 0 }
}

/** Cuánto trabajo queda, sumando los libros que la pantalla pinta. */
data class ResumenColaGlobal(
    val libroActivo: LibroActivoCola?,
    val total: Int,
    val listos: Int,
    val enCurso: Int,
    val enCola: Int,
    val fallidos: Int,
    val liberados: Int,
) {

    /** Capítulos con audio sobre el total; 0 mientras no haya trabajo. */
    val porcentaje: Int get() = if (total == 0) 0 else listos * 100 / total
}

/** Libro que la cola está convirtiendo o que será el siguiente. */
data class LibroActivoCola(
    val bookId: String,
    val titulo: String,
    val porcentaje: Int,
    val estado: EstadoLibroActivo,
)

/** Qué está haciendo la cola con el libro activo. */
enum class EstadoLibroActivo {
    CONVIRTIENDO,
    PAUSADO,
    EN_ESPERA,
}

/** Estado que pinta la tarjeta de un libro. */
enum class EstadoTarjetaCola {
    CONVIRTIENDO,
    PAUSADO,
    EN_COLA,
    FALLIDO,
    LIBERADO,
    TERMINADO,
}

/** Acción principal que ofrece la tarjeta de un libro. */
enum class AccionTarjetaCola {
    PAUSAR,
    REANUDAR,
    REINTENTAR,
}

/**
 * Suma los libros visibles y elige el libro activo: el capítulo RUNNING o, si
 * no hay ninguno convirtiendo, el PENDING más antiguo de la cola.
 *
 * Es pura para probarla en JVM: la pantalla sólo traduce el resultado a
 * tarjetas y botones.
 */
internal fun resumenDeCola(
    cola: List<QueueRow>,
    libros: List<BookQueueSummary>,
    pausados: Set<String>,
): ResumenColaGlobal {
    val fila = cola.firstOrNull { it.state == JobState.RUNNING }
        ?: cola.firstOrNull { it.state == JobState.PENDING }
    val activoPorResumen = libros.firstOrNull { it.running > 0 }
        ?: libros.firstOrNull { it.activos > 0 }
    val libroActivo = fila?.let { row ->
        val libro = libros.firstOrNull { it.bookId == row.bookId }
        LibroActivoCola(
            bookId = row.bookId,
            titulo = libro?.bookTitle ?: row.bookTitle,
            porcentaje = libro?.porcentaje ?: 0,
            estado = when {
                row.state == JobState.RUNNING -> EstadoLibroActivo.CONVIRTIENDO
                row.bookId in pausados -> EstadoLibroActivo.PAUSADO
                else -> EstadoLibroActivo.EN_ESPERA
            },
        )
    } ?: activoPorResumen?.let { libro ->
        // La cola y el resumen llegan de dos consultas: si la fila todavía no
        // llegó, el resumen ya sabe qué libro tiene trabajo.
        LibroActivoCola(
            bookId = libro.bookId,
            titulo = libro.bookTitle,
            porcentaje = libro.porcentaje,
            estado = when {
                libro.running > 0 -> EstadoLibroActivo.CONVIRTIENDO
                libro.bookId in pausados -> EstadoLibroActivo.PAUSADO
                else -> EstadoLibroActivo.EN_ESPERA
            },
        )
    }
    return ResumenColaGlobal(
        libroActivo = libroActivo,
        total = libros.sumOf { it.total },
        listos = libros.sumOf { it.done },
        enCurso = libros.sumOf { it.running },
        enCola = libros.sumOf { it.pending },
        fallidos = libros.sumOf { it.failed },
        liberados = libros.sumOf { it.evicted },
    )
}

/**
 * Estado visible de la tarjeta. Un libro pausado conserva la pausa como
 * estado principal aunque tenga capítulos fallidos; la tarjeta explica esos
 * fallos y ofrece «Reintentar» igual.
 */
internal fun estadoDeTarjeta(
    libro: BookQueueSummary,
    pausado: Boolean,
): EstadoTarjetaCola = when {
    libro.running > 0 -> EstadoTarjetaCola.CONVIRTIENDO
    pausado && libro.activos > 0 -> EstadoTarjetaCola.PAUSADO
    libro.failed > 0 -> EstadoTarjetaCola.FALLIDO
    libro.evicted > 0 -> EstadoTarjetaCola.LIBERADO
    libro.completado -> EstadoTarjetaCola.TERMINADO
    else -> EstadoTarjetaCola.EN_COLA
}

/**
 * Acción principal de la tarjeta. Reintentar gana sobre reanudar porque un
 * libro con fallos o liberados necesita volver a encolarlos primero.
 */
internal fun accionDeTarjeta(
    libro: BookQueueSummary,
    pausado: Boolean,
): AccionTarjetaCola? = when {
    libro.failed > 0 || libro.evicted > 0 -> AccionTarjetaCola.REINTENTAR
    pausado && libro.activos > 0 -> AccionTarjetaCola.REANUDAR
    libro.activos > 0 -> AccionTarjetaCola.PAUSAR
    else -> null
}

/** Capítulo que la tarjeta de un libro muestra: el que convierte o el próximo. */
internal fun capituloEnCola(cola: List<QueueRow>, bookId: String): QueueRow? =
    cola.firstOrNull { it.bookId == bookId && it.state == JobState.RUNNING }
        ?: cola.firstOrNull { it.bookId == bookId }

/** «1 de 1 capítulo» / «3 de 12 capítulos», con la concordancia correcta. */
internal fun textoDeCapitulos(hechos: Int, total: Int): String =
    "$hechos de $total ${if (total == 1) "capítulo" else "capítulos"}"

/** «Cap. 1 — El tablero»; sin título, sólo «Cap. 1». */
internal fun etiquetaDeCapitulo(chapterIndex: Int, chapterTitle: String?): String {
    val numero = "Cap. ${chapterIndex + 1}"
    val titulo = chapterTitle?.takeIf { it.isNotBlank() }
    return if (titulo == null) numero else "$numero — $titulo"
}

/** Progreso del capítulo activo; en espera, el estado lo pone la tarjeta. */
internal fun etiquetaDeEstadoCapitulo(fila: QueueRow, pausado: Boolean): String = when {
    fila.state == JobState.RUNNING -> "Convirtiendo ${fila.progress} %"
    pausado -> "En espera"
    else -> "En cola"
}

/** Foto atómica de las fuentes que alimentan la pantalla. */
private data class FuenteCola(
    val cola: List<QueueRow>,
    val libros: List<BookQueueSummary>,
    val pausados: Set<String>,
    val fichas: Map<String, LibroEnColaUi>,
)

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
    private val books: BookRepository? = null,
) : ViewModel() {

    private val _uiState = MutableStateFlow(ColaGlobalUiState())
    val uiState: StateFlow<ColaGlobalUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            combine(
                repository.observeQueue(),
                repository.observeSummaries(),
                queue.pausados,
                fichasDeLibros(),
            ) { cola, libros, pausados, fichas ->
                FuenteCola(cola, libros, pausados, fichas)
            }
                .catch { error ->
                    _uiState.update { it.copy(error = error.readableMessage()) }
                }
                .collect { fuente ->
                    _uiState.update { actual ->
                        actual.copy(
                            cola = fuente.cola,
                            libros = fuente.libros,
                            pausados = fuente.pausados,
                            fichas = fuente.fichas,
                        )
                    }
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
    /** Pausa todos los libros con trabajo activo. */
    fun onPausarTodo() = ejecutar {
        _uiState.value.libros
            .filter { it.activos > 0 }
            .forEach { queue.cancelBook(it.bookId) }
    }

    /** Reanuda todos los libros que tienen trabajo activo. */
    fun onReanudarTodo() = ejecutar {
        _uiState.value.libros
            .filter { it.activos > 0 }
            .forEach { queue.resumeBook(it.bookId) }
    }

    fun onVaciarCompletados() {
        _uiState.update { state ->
            state.copy(
                completadosOcultos = state.completadosOcultos +
                    state.libros.filter { it.completado }.map { it.bookId },
            )
        }
    }

    /**
     * Autor y portada de cada libro con trabajo. Observa la biblioteca por id
     * para que editar metadatos o la portada se refleje sin recargar.
     */
    @OptIn(ExperimentalCoroutinesApi::class)
    private fun fichasDeLibros(): Flow<Map<String, LibroEnColaUi>> {
        val fuente = books ?: return flowOf(emptyMap<String, LibroEnColaUi>())
        return repository.observeSummaries()
            .map { libros -> libros.map { it.bookId }.distinct().sorted() }
            .distinctUntilChanged()
            .flatMapLatest { ids ->
                if (ids.isEmpty()) {
                    flowOf(emptyMap<String, LibroEnColaUi>())
                } else {
                    combine(
                        ids.map { id -> fuente.observe(id).map { libro -> id to libro } },
                    ) { pares ->
                        pares.mapNotNull { (id, libro) ->
                            libro?.let { fila ->
                                id to LibroEnColaUi(autor = fila.author, portada = fila.coverPath)
                            }
                        }.toMap()
                    }
                }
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
        fun factory(app: AureaApp): ViewModelProvider.Factory = viewModelFactory {
            initializer { ColaGlobalViewModel(app.conversionJobs, app.conversionQueue, app.books) }
        }
    }
}
