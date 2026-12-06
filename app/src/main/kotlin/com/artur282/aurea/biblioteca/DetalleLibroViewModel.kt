package com.artur282.aurea.biblioteca

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.artur282.aurea.AureaApp
import com.artur282.aurea.almacenamiento.ExportadorDeAudio
import com.artur282.aurea.almacenamiento.ResultadoDeExportacion
import com.artur282.aurea.conversion.ConversionQueue
import com.artur282.aurea.data.BookEntity
import com.artur282.aurea.data.BookRepository
import com.artur282.aurea.data.BookStatus
import com.artur282.aurea.data.ChapterEntity
import com.artur282.aurea.data.ChapterRepository
import com.artur282.aurea.data.ConversionJobEntity
import com.artur282.aurea.data.ConversionJobRepository
import com.artur282.aurea.data.JobState
import com.artur282.aurea.data.ProgressEntity
import com.artur282.aurea.data.ProgressRepository
import com.artur282.aurea.data.VoiceEntity
import com.artur282.aurea.voz.MENSAJE_VOZ_EN_PREPARACION
import com.artur282.aurea.voz.VoiceResolver
import com.artur282.aurea.data.VoiceRepository
import com.artur282.aurea.player.PlaybackController
import com.artur282.aurea.player.formatearTiempo
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * Un capítulo en la lista del detalle: lo estable de `chapters` más el estado
 * real de su trabajo en `conversion_jobs`. [state] es `null` cuando el
 * capítulo aún no tiene trabajo encolado.
 */
data class ChapterRow(
    val index: Int,
    val title: String?,
    val state: JobState?,
    val progress: Int,
    val durationMs: Long?,
    val error: String?,
)

/**
 * Resumen de la conversión de un libro, siempre derivado de los trabajos
 * persistidos: no hay barra animada, [percent] es la media honesta de los
 * capítulos hechos (100) y el progreso real de los que están en curso.
 */
data class ConvertState(
    val total: Int = 0,
    val done: Int = 0,
    val running: Int = 0,
    val failed: Int = 0,
    val evicted: Int = 0,
    val pending: Int = 0,
    val percent: Int = 0,
) {
    /** Todos los capítulos tienen audio publicado. */
    val todosListos: Boolean get() = total > 0 && done == total

    /** Hay algún capítulo fallido: se puede reintentar. */
    val hayFallidos: Boolean get() = failed > 0

    /** La caché liberó audio: se puede reconvertir. */
    val hayEvictados: Boolean get() = evicted > 0
}

/**
 * Punto por el que seguir escuchando un libro: capítulo y milisegundos
 * guardados en `progress`. Sólo se ofrece cuando ese capítulo sigue convertido;
 * si no, el reproductor empezaría por otro y el botón mentiría.
 */
data class PuntoReanudacion(
    val chapterIndex: Int,
    val positionMs: Long,
) {
    /** Número de capítulo tal y como lo lee una persona (1-based). */
    val capitulo: Int get() = chapterIndex + 1
}

/**
 * Estado observable del detalle. [voz] resuelve el `voiceId` del libro contra
 * el catálogo; [noEncontrado] cubre un `bookId` que ya no existe.
 */
data class DetalleLibroUiState(
    val book: BookEntity? = null,
    val chapters: List<ChapterRow> = emptyList(),
    val convertState: ConvertState = ConvertState(),
    val voices: List<VoiceEntity> = emptyList(),
    val progreso: ProgressEntity? = null,
    val cargando: Boolean = true,
    val borrado: Boolean = false,
    val error: String? = null,
    val informeExportacion: String? = null,
) {
    /** El `bookId` de la ruta no está en la biblioteca. */
    val noEncontrado: Boolean get() = !cargando && book == null

    /** PDF sin capa de texto: se avisa, no se promete conversión (Q8). */
    val requiereOcr: Boolean get() = book?.status == BookStatus.NEEDS_OCR

    /** Voz asignada al libro, o `null` si no tiene o ya no existe. */
    val voz: VoiceEntity? get() = voices.firstOrNull { it.id == book?.voiceId }

    /** Hay algún capítulo convertido: el botón principal puede sonar. */
    val puedeReproducir: Boolean get() = convertState.done > 0

    /**
     * Se puede abrir el modo lectura: hay capítulos registrados y el libro no
     * es un PDF sin capa de texto (en `NEEDS_OCR` se avisa, no se promete OCR).
     */
    val puedeLeer: Boolean get() = !requiereOcr && chapters.isNotEmpty()

    /** Punto de reanudación guardado, si su capítulo sigue convertido. */
    val puntoReanudacion: PuntoReanudacion?
        get() = progreso
            ?.takeIf { punto ->
                chapters.any { it.index == punto.chapterIndex && it.state == JobState.DONE }
            }
            ?.let { PuntoReanudacion(it.chapterIndex, it.positionMs) }
}

/**
 * Etiqueta del botón principal del detalle: continuar por donde iba o empezar
 * de cero. Es una función pura para poder probarla sin componer la pantalla.
 */
fun etiquetaReproducir(state: DetalleLibroUiState): String =
    state.puntoReanudacion?.let { punto ->
        "Continuar en capítulo ${punto.capitulo} · ${formatearTiempo(punto.positionMs)}"
    } ?: "Reproducir"

/** Mensaje honesto del resultado de exportar el audio a `Audiobooks/`. */
fun mensajeDeExportacion(resultado: ResultadoDeExportacion): String = when {
    !resultado.soportado ->
        "Esta versión de Android no permite exportar a Audiobooks/; usa «Guardar copia en…»"
    resultado.exportados == 0 && resultado.fallidos == 0 ->
        "No hay capítulos convertidos que exportar"
    resultado.fallidos == 0 ->
        "Exportados ${resultado.exportados} capítulos a Audiobooks/"
    else ->
        "Exportados ${resultado.exportados} capítulos a Audiobooks/; " +
            "${resultado.fallidos} fallaron"
}

/**
 * Dueño de la pantalla de detalle: observa libro, capítulos, trabajos y el
 * catálogo de voces, y traduce las acciones de la UI a operaciones sobre los
 * repositorios y la cola de conversión.
 *
 * El estado de conversión sale **sólo** de `conversion_jobs` (fase 3); aquí no
 * se guarda una copia. [onBorrarDatos] primero detiene la reproducción si el
 * libro está sonando, luego cancela los trabajos del libro, después borra disco
 * y por último las filas, cuyo `CASCADE` limpia capítulos, cola, progreso y
 * marcadores.
 *
 * @param playback acceso perezoso al reproductor (null si nunca se abrió); es
 *   una función para no arrancar el servicio por el mero hecho de abrir el
 *   detalle y para poder doblarlo en los tests JVM.
 * @param ioDispatcher dispatcher del trabajo de disco; inyectable en tests.
 */
class DetalleLibroViewModel(
    private val bookId: String,
    private val books: BookRepository,
    private val chapters: ChapterRepository,
    private val jobs: ConversionJobRepository,
    private val progress: ProgressRepository,
    private val queue: ConversionQueue,
    private val voices: VoiceRepository,
    private val cleaner: BookDataCleaner,
    private val vozDisponible: () -> Boolean = { true },
    private val playback: () -> PlaybackController? = { null },
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
    private val exportador: ExportadorDeAudio? = null,
) : ViewModel() {

    private val _uiState = MutableStateFlow(DetalleLibroUiState())
    val uiState: StateFlow<DetalleLibroUiState> = _uiState.asStateFlow()

    init {
        observarLibro()
        observarCapitulos()
        observarVoces()
    }

    /** Anclar/desanclar el libro (preferencia, no metadatos). */
    fun onAnclar() {
        val book = _uiState.value.book ?: return
        enDisco { books.setPinned(bookId, !book.pinned) }
    }

    /**
     * Botón Convertir/Reintentar de una fila. Un capítulo `FAILED` se reintenta
     * por el camino de la cola (devuelve los fallidos del libro a `PENDING`);
     * uno `EVICTED` se reconvierte con `retryEvicted`; el resto sólo despierta
     * la cola con ese capítulo.
     */
    fun onConvertirCapitulo(index: Int) {
        if (!vozDisponible()) {
            _uiState.update { it.copy(error = MENSAJE_VOZ_EN_PREPARACION) }
            return
        }
        val fila = _uiState.value.chapters.firstOrNull { it.index == index }
        enDisco {
            when (fila?.state) {
                JobState.FAILED -> queue.retryBook(bookId)
                JobState.EVICTED -> queue.retryEvicted(bookId)
                else -> queue.enqueueBook(bookId, listOf(index))
            }
        }
    }

    /**
     * «Convertir todo»: encola los capítulos sin trabajo o pendientes y
     * reintenta los fallidos/liberados. Los ya convertidos no se reencolan.
     */
    fun onConvertirTodo() {
        if (!vozDisponible()) {
            _uiState.update { it.copy(error = MENSAJE_VOZ_EN_PREPARACION) }
            return
        }
        val estado = _uiState.value
        val pendientes = estado.chapters
            .filter { it.state == null || it.state == JobState.PENDING }
            .map { it.index }
        enDisco {
            if (pendientes.isNotEmpty()) queue.enqueueBook(bookId, pendientes)
            if (estado.convertState.hayFallidos) queue.retryBook(bookId)
            if (estado.convertState.hayEvictados) queue.retryEvicted(bookId)
        }
    }

    /** Devuelve a la cola todos los capítulos fallidos del libro. */
    fun onReintentarFallidos() {
        if (!vozDisponible()) {
            _uiState.update { it.copy(error = MENSAJE_VOZ_EN_PREPARACION) }
            return
        }
        enDisco { queue.retryBook(bookId) }
    }

    /** Reencola los capítulos que la caché liberó para volver a convertirlos. */
    fun onReconvertirLiberados() {
        if (!vozDisponible()) {
            _uiState.update { it.copy(error = MENSAJE_VOZ_EN_PREPARACION) }
            return
        }
        enDisco { queue.retryEvicted(bookId) }
    }

    /** Asigna la voz del libro (o la quita con `null`). */
    fun onAsignarVoz(voiceId: String?) = enDisco { books.setVoiceId(bookId, voiceId) }

    /** Borra los datos del libro: reproducción, cola, ficheros y filas. */
    fun onBorrarDatos() {
        enDisco {
            playback()?.stopIfCurrent(bookId)
            val book = books.find(bookId)
            queue.cancelBook(bookId)
            if (book != null) cleaner.delete(book)
            books.delete(bookId)
            _uiState.update { it.copy(borrado = true) }
        }
    }

    /** El usuario ya vio el error (banner/sección); se limpia. */
    fun onErrorVisto() {
        _uiState.update { it.copy(error = null) }
    }

    /** Exporta a `Audiobooks/` los capítulos ya convertidos del libro. */
    fun onExportarAudio() {
        val exportador = exportador ?: return
        val titulo = _uiState.value.book?.title.orEmpty()
        viewModelScope.launch(ioDispatcher) {
            try {
                val resultado = exportador.exportar(bookId, titulo)
                _uiState.update {
                    it.copy(informeExportacion = mensajeDeExportacion(resultado))
                }
            } catch (cancelada: CancellationException) {
                throw cancelada
            } catch (error: Exception) {
                _uiState.update { it.copy(error = error.readableMessage()) }
            }
        }
    }

    /** El usuario ya leyó el informe de exportación; se limpia. */
    fun onInformeExportacionVisto() {
        _uiState.update { it.copy(informeExportacion = null) }
    }

    private fun observarLibro() {
        viewModelScope.launch {
            books.observe(bookId)
                .catch { error ->
                    _uiState.update { it.copy(cargando = false, error = error.readableMessage()) }
                }
                .collect { book ->
                    _uiState.update { it.copy(book = book, cargando = false) }
                }
        }
    }

    private fun observarCapitulos() {
        viewModelScope.launch {
            combine(
                chapters.observeForBook(bookId),
                jobs.observeJobsForBook(bookId),
                progress.observe(bookId),
            ) { filas, trabajos, punto ->
                CapitulosYProgreso(
                    filas = filas.aFilas(trabajos),
                    progreso = punto,
                )
            }
                .catch { error -> _uiState.update { it.copy(error = error.readableMessage()) } }
                .collect { datos ->
                    _uiState.update {
                        it.copy(
                            chapters = datos.filas,
                            convertState = datos.filas.aConvertState(),
                            progreso = datos.progreso,
                        )
                    }
                }
        }
    }

    private fun observarVoces() {
        viewModelScope.launch {
            voices.observeAll().collect { catalogo ->
                _uiState.update { it.copy(voices = catalogo) }
            }
        }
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
        fun factory(app: AureaApp, bookId: String): ViewModelProvider.Factory =
            viewModelFactory {
                initializer {
                    DetalleLibroViewModel(
                        bookId = bookId,
                        books = app.books,
                        chapters = app.chapters,
                        jobs = app.conversionJobs,
                        progress = app.progress,
                        queue = app.conversionQueue,
                        voices = app.voices,
                        cleaner = app.bookDataCleaner,
                        vozDisponible = { VoiceResolver.resolve(app) != null },
                        playback = { app.playbackConnectionIfStarted },
                        exportador = app.exportarAudiobooks,
                    )
                }
            }
    }
}

/** Capítulos ya mapeados y su punto de reanudación, en una sola publicación. */
private data class CapitulosYProgreso(
    val filas: List<ChapterRow>,
    val progreso: ProgressEntity?,
)

private fun List<ChapterEntity>.aFilas(trabajos: List<ConversionJobEntity>): List<ChapterRow> {
    val porCapitulo = trabajos.associateBy { it.chapterIndex }
    return sortedBy { it.index }.map { chapter ->
        val job = porCapitulo[chapter.index]
        ChapterRow(
            index = chapter.index,
            title = chapter.title,
            state = job?.state,
            progress = job?.progress ?: 0,
            durationMs = chapter.durationMs,
            error = job?.error,
        )
    }
}

private fun List<ChapterRow>.aConvertState(): ConvertState {
    val total = size
    val completado = sumOf { if (it.state == JobState.DONE) 100 else it.progress }
    return ConvertState(
        total = total,
        done = count { it.state == JobState.DONE },
        running = count { it.state == JobState.RUNNING },
        failed = count { it.state == JobState.FAILED },
        evicted = count { it.state == JobState.EVICTED },
        pending = count { it.state == JobState.PENDING || it.state == null },
        percent = if (total == 0) 0 else completado / total,
    )
}

private fun Throwable.readableMessage(): String =
    message?.takeIf { it.isNotBlank() } ?: this::class.java.simpleName
