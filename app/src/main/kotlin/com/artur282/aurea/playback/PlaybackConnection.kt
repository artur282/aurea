package com.artur282.aurea.playback

import android.content.ComponentName
import android.content.Context
import androidx.core.content.ContextCompat
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.artur282.aurea.data.BookRepository
import com.artur282.aurea.data.ChapterRepository
import com.artur282.aurea.data.ConversionJobRepository
import com.artur282.aurea.data.ProgressRepository
import com.artur282.aurea.player.PlaybackController
import java.io.File
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/**
 * Estado que la UI del reproductor observa: capítulo sonando, posición y
 * velocidad. `sleepRestante` y demás ajustes de pantalla viven en el
 * ViewModel (fase 5, tarea 3).
 */
data class PlayerUiState(
    val bookId: String? = null,
    val chapterIndex: Int = 0,
    val title: String? = null,
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    val isPlaying: Boolean = false,
    val speed: Float = 1f,
    val hasMedia: Boolean = false,
    val error: String? = null,
)

/**
 * Puente de la UI con [PlaybackService]: carga la cola de un libro desde Room,
 * la envía al `MediaController` y publica el estado del reproductor.
 *
 * La restauración es explícita porque Media3 no persiste la posición:
 * `setMediaItems(items, startIndex, startPositionMs)` arranca donde quedó
 * `ProgressEntity` (o en el primer capítulo si no hay progreso).
 *
 * Se construye en el hilo principal y posee su propio [scope] en
 * `Dispatchers.Main.immediate`: Media3 exige que el `MediaController` se use
 * desde el hilo de su looper, y [close] cancela el trabajo y suelta el
 * controller (la reproducción sigue en el servicio).
 */
class PlaybackConnection(
    context: Context,
    private val jobs: ConversionJobRepository,
    private val chapters: ChapterRepository,
    private val progress: ProgressRepository,
    private val books: BookRepository,
) : PlaybackController, AutoCloseable {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val appContext = context.applicationContext
    private val controllerFuture = MediaController.Builder(
        appContext,
        SessionToken(appContext, ComponentName(appContext, PlaybackService::class.java)),
    ).buildAsync()
    private var controller: MediaController? = null

    private val _state = MutableStateFlow(PlayerUiState())
    override val state: StateFlow<PlayerUiState> = _state.asStateFlow()

    /** Observación de los trabajos del libro cargado: refresca la cola al convertir. */
    private var queueJob: Job? = null
    private var loadedQueue: PlaybackQueue? = null
    private var tituloDelLibro: String? = null
    private var portadaDelLibro: File? = null

    /** Arranque explícito pedido por `playFrom`: se consume en la primera cola. */
    private var pendingStart: PlaybackStart? = null

    private val listener = object : Player.Listener {

        override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
            _state.update { it.copy(error = null) }
            publishMetadata()
        }

        override fun onIsPlayingChanged(isPlaying: Boolean) {
            _state.update { it.copy(isPlaying = isPlaying) }
        }

        override fun onPlaybackParametersChanged(playbackParameters: PlaybackParameters) {
            _state.update { it.copy(speed = playbackParameters.speed) }
        }

        override fun onPlayerError(error: PlaybackException) {
            _state.update {
                it.copy(error = "No se pudo reproducir (${error.errorCodeName})")
            }
        }
    }

    init {
        controllerFuture.addListener(
            {
                val connected = runCatching { controllerFuture.get() }.getOrNull()
                    ?: return@addListener
                controller = connected
                connected.addListener(listener)
                publishMetadata()
                scope.launch {
                    while (true) {
                        delay(POSITION_POLL_MS)
                        publishPosition()
                    }
                }
            },
            ContextCompat.getMainExecutor(appContext),
        )
    }

    /**
     * Carga la cola de [bookId] y empieza a sonar donde quedó el progreso. La
     * cola se reobserva: si un capítulo termina de convertirse con el
     * reproductor abierto, entra en la lista de Media3 sin reabrir la pantalla.
     * Un libro sin capítulos `DONE` deja el estado sin música; no es un error.
     */
    override fun play(bookId: String) {
        scope.launch {
            val connected = awaitController()
            _state.update { it.copy(bookId = bookId, error = null) }
            queueJob?.cancel()
            loadedQueue = null
            pendingStart = null
            queueJob = scope.launch { observeQueue(bookId, connected) }
            books.touchLastOpened(bookId)
        }
    }

    /**
     * Igual que [play], pero arranca en el capítulo [chapterIndex] y la
     * posición [positionMs] explícitos. La petición se guarda hasta que la
     * primera cola llega (`pendingStart`); si el capítulo no está publicado,
     * cae al arranque normal de la cola para no mentir con una posición.
     */
    override fun playFrom(bookId: String, chapterIndex: Int, positionMs: Long) {
        require(chapterIndex >= 0) {
            "El capítulo de playFrom no puede ser negativo: $chapterIndex"
        }
        require(positionMs >= 0) {
            "La posición de playFrom no puede ser negativa: $positionMs"
        }
        scope.launch {
            val connected = awaitController()
            _state.update { it.copy(bookId = bookId, error = null) }
            queueJob?.cancel()
            loadedQueue = null
            pendingStart = PlaybackStart(chapterIndex, positionMs)
            queueJob = scope.launch { observeQueue(bookId, connected) }
            books.touchLastOpened(bookId)
        }
    }

    private suspend fun observeQueue(bookId: String, connected: MediaController) {
        val libro = books.find(bookId)
        tituloDelLibro = libro?.title
        portadaDelLibro = libro?.coverPath?.let(::File)
        combine(
            jobs.observeJobsForBook(bookId),
            chapters.observeForBook(bookId),
        ) { jobRows, chapterRows -> jobRows to chapterRows }
            .collect { (jobRows, chapterRows) ->
                applyQueue(
                    connected = connected,
                    updated = PlaybackQueue.of(
                        bookId = bookId,
                        jobs = jobRows,
                        chapters = chapterRows,
                        progress = progress.find(bookId),
                    ),
                )
            }
    }

    /** Items de la cola con la carátula y el título del libro para la notificación. */
    private fun PlaybackQueue.toMediaItems(): List<MediaItem> =
        chapters.map { it.toMediaItem(tituloDelLibro, portadaDelLibro) }

    /**
     * Aplica la cola nueva sobre Media3 conservando el capítulo y la posición
     * actuales. Un cambio que no altera los capítulos publicados (progreso,
     * estado intermedio) no toca el reproductor. Un `playFrom` pendiente manda
     * sobre la reanudación normal.
     */
    private fun applyQueue(connected: MediaController, updated: PlaybackQueue) {
        val start = pendingStart
        if (start != null) {
            pendingStart = null
            if (arrancarEn(connected, updated, start)) return
        }
        if (loadedQueue?.hasSameChaptersAs(updated) == true) return
        val hadMedia = connected.mediaItemCount > 0
        val currentChapter = connected.currentMediaItem?.chapterRef()?.chapterIndex
        val currentPosition = if (hadMedia) connected.currentPosition.coerceAtLeast(0) else 0L
        if (updated.isEmpty) {
            connected.stop()
            connected.clearMediaItems()
            loadedQueue = updated
            _state.update { it.copy(hasMedia = false) }
            return
        }
        val plan = PlaybackQueueRefresh.plan(
            updated = updated,
            currentChapterIndex = currentChapter,
            currentPositionMs = currentPosition,
            wasPlaying = connected.isPlaying,
            hadMedia = hadMedia,
        )
        connected.setMediaItems(
            updated.toMediaItems(),
            plan.startIndex,
            plan.startPositionMs,
        )
        connected.prepare()
        if (plan.playWhenReady) connected.play()
        loadedQueue = updated
        publishMetadata()
        publishPosition()
    }

    /**
     * Carga la cola empezando en el capítulo pedido por `playFrom`. Devuelve
     * `false` si el capítulo aún no está publicado, para que el refresco normal
     * decida el arranque.
     */
    private fun arrancarEn(
        connected: MediaController,
        updated: PlaybackQueue,
        start: PlaybackStart,
    ): Boolean {
        if (updated.isEmpty) return false
        val startIndex = updated.chapters.indexOfFirst { it.chapterIndex == start.chapterIndex }
        if (startIndex < 0) return false
        connected.setMediaItems(
            updated.toMediaItems(),
            startIndex,
            start.positionMs,
        )
        connected.prepare()
        connected.play()
        loadedQueue = updated
        publishMetadata()
        publishPosition()
        return true
    }

    override fun toggle() {
        scope.launch {
            val connected = awaitController()
            if (connected.isPlaying) connected.pause() else connected.play()
        }
    }

    /** Cierra el mini player: detiene, vacía la cola y limpia el estado. */
    override fun stop() {
        scope.launch {
            val connected = awaitController()
            queueJob?.cancel()
            queueJob = null
            loadedQueue = null
            pendingStart = null
            connected.stop()
            connected.clearMediaItems()
            _state.value = PlayerUiState()
        }
    }

    override fun seekTo(positionMs: Long) {
        scope.launch { awaitController().seekTo(positionMs.coerceAtLeast(0)) }
    }

    override fun next() {
        scope.launch { awaitController().seekToNextMediaItem() }
    }

    override fun previous() {
        scope.launch { awaitController().seekToPreviousMediaItem() }
    }

    override fun setSpeed(speed: Float) {
        require(speed > 0f) { "La velocidad de reproducción debe ser positiva: $speed" }
        scope.launch { awaitController().setPlaybackSpeed(speed) }
    }

    /** Salta al capítulo del libro [chapterIndex] si está en la cola. */
    override fun seekToChapter(chapterIndex: Int) {
        scope.launch {
            val connected = awaitController()
            val itemIndex = (0 until connected.mediaItemCount).firstOrNull { position ->
                connected.getMediaItemAt(position).chapterRef()?.chapterIndex == chapterIndex
            }
            if (itemIndex != null) connected.seekTo(itemIndex, 0L)
        }
    }

    /**
     * Ajusta el volumen del reproductor (0..1); el temporizador de apagado lo
     * usa para el fundido gradual de los últimos 30 s.
     */
    override fun setVolume(volume: Float) {
        require(volume in 0f..1f) { "El volumen debe estar entre 0 y 1: $volume" }
        scope.launch { awaitController().volume = volume }
    }

    /**
     * Detiene la reproducción y vacía la cola si suena [bookId]; con otro libro
     * en curso o sin controller no toca nada. El estado se limpia a mano:
     * `publishMetadata` conserva el `bookId` anterior cuando ya no hay media.
     */
    override suspend fun stopIfCurrent(bookId: String) {
        val connected = controller ?: return
        withContext(Dispatchers.Main.immediate) {
            val sonando = connected.currentMediaItem?.chapterRef()?.bookId
            if (sonando != bookId) return@withContext
            queueJob?.cancel()
            queueJob = null
            loadedQueue = null
            connected.stop()
            connected.clearMediaItems()
            _state.value = PlayerUiState()
        }
    }

    /** Suelta el controller; la reproducción sigue en el servicio. */
    override fun close() {
        scope.cancel()
        val connected = controller
        if (connected != null) {
            connected.release()
        } else {
            MediaController.releaseFuture(controllerFuture)
        }
    }

    private suspend fun awaitController(): MediaController {
        controller?.let { return it }
        return suspendCancellableCoroutine { continuation ->
            controllerFuture.addListener(
                {
                    runCatching { controllerFuture.get() }
                        .onSuccess { continuation.resume(it) }
                        .onFailure { continuation.resumeWithException(it) }
                },
                ContextCompat.getMainExecutor(appContext),
            )
        }
    }

    private fun publishMetadata() {
        val connected = controller ?: return
        val ref = connected.currentMediaItem?.chapterRef()
        _state.update {
            it.copy(
                bookId = ref?.bookId ?: it.bookId,
                chapterIndex = ref?.chapterIndex ?: it.chapterIndex,
                title = connected.mediaMetadata.title?.toString() ?: it.title,
                hasMedia = connected.mediaItemCount > 0,
            )
        }
    }

    private fun publishPosition() {
        val connected = controller ?: return
        _state.update {
            it.copy(
                positionMs = connected.currentPosition.coerceAtLeast(0),
                durationMs = connected.duration.takeIf { duration -> duration != C.TIME_UNSET } ?: 0L,
                isPlaying = connected.isPlaying,
                speed = connected.playbackParameters.speed,
            )
        }
    }

    private companion object {
        /** Sondeo del estado para la UI; no es el guardado de progreso. */
        const val POSITION_POLL_MS = 250L
    }
}

/** Arranque explícito de `playFrom`, pendiente de aplicarse sobre la cola. */
private data class PlaybackStart(val chapterIndex: Int, val positionMs: Long)
