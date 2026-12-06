package com.artur282.aurea.playback

import android.content.Intent
import android.os.Build
import android.os.SystemClock
import android.view.KeyEvent
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.session.DefaultMediaNotificationProvider
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import com.artur282.aurea.AureaApp
import com.artur282.aurea.R
import com.artur282.aurea.data.settings.AjustesDeReproduccion
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking

/**
 * Servicio de reproducción en primer plano (tipo `mediaPlayback`): Media3
 * gestiona la notificación y hace sonar el audio con la pantalla apagada,
 * mientras este servicio guarda el punto de reanudación en Room.
 *
 * La cola no se construye aquí: [PlaybackConnection] la lee de Room y la envía
 * por el `MediaController`. El servicio sólo resuelve, para cada item, el
 * capítulo que suena (libro, índice y sidecar) desde los extras del
 * [MediaItem] y persiste la posición con [PlaybackProgressWriter].
 *
 * Guarda en pausa/parada, al cambiar de capítulo y cada
 * [PlaybackProgressWriter] con su cadencia de 5 s; en [onDestroy] el guardado
 * es bloqueante porque es la última ocasión antes de morir el servicio. Al
 * terminar la cola sella el libro como escuchado (`progress.completed`).
 *
 * [ListeningSessionRecorder] abre y cierra las filas de `listening_sessions`
 * con el tiempo realmente escuchado: empieza al sonar, la pausa no suma y el
 * cierre llega al parar o al terminar la cola.
 *
 * [AudioEffectsController] aplica sobre el mismo `ExoPlayer` los ajustes de
 * audio persistidos (saltar silencios, EQ y graves): un dispositivo sin motor
 * de efectos sólo deja los controles deshabilitados, jamás toca la
 * reproducción.
 *
 * Los botones del auricular Bluetooth (que llegan como `KEYCODE_MEDIA_NEXT`
 * o `KEYCODE_MEDIA_PREVIOUS`) pasan por [DoubleTapDetector]: con el doble
 * toque activo el primer toque espera 350 ms antes de saltar de capítulo y el
 * segundo cancela ese salto para buscar 30 s adelante o 15 s atrás. Con la
 * preferencia apagada Media3 conserva su comportamiento de siempre.
 */
@androidx.annotation.OptIn(UnstableApi::class)
class PlaybackService : MediaSessionService() {

    private var player: ExoPlayer? = null
    private var session: MediaSession? = null
    private var writer: PlaybackProgressWriter? = null
    private var sessions: ListeningSessionRecorder? = null
    private var effects: AudioEffectsController? = null
    private var ticker: Job? = null
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var dobleToqueBluetoothActivo = AjustesDeReproduccion.DOBLE_TOQUE_POR_DEFECTO
    private val doubleTapDetector = DoubleTapDetector()
    private var pendingChapterJump: Job? = null

    private val mediaButtonCallback = object : MediaSession.Callback {
        override fun onMediaButtonEvent(
            session: MediaSession,
            controllerInfo: MediaSession.ControllerInfo,
            intent: Intent,
        ): Boolean = handleMediaButton(intent)
    }

    private val listener = object : Player.Listener {

        override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
            persist(force = true)
        }

        override fun onIsPlayingChanged(isPlaying: Boolean) {
            val ref = player?.currentMediaItem?.chapterRef()
            if (isPlaying) {
                ref?.let { sessions?.onPlaybackStarted(it.bookId) }
                return
            }
            sessions?.onPlaybackPaused()
            if (player?.playbackState != Player.STATE_ENDED) persist(force = true)
        }

        override fun onPlaybackStateChanged(playbackState: Int) {
            if (playbackState != Player.STATE_ENDED) return
            sessions?.onPlaybackStopped()
            persist(force = true)
        }
    }

    override fun onCreate() {
        super.onCreate()
        val app = application as AureaApp
        val exoPlayer = ExoPlayer.Builder(this).build()
        player = exoPlayer
        exoPlayer.addListener(listener)
        scope.launch {
            app.settings.dobleToqueBluetooth.collect { activo ->
                dobleToqueBluetoothActivo = activo
                if (!activo) {
                    doubleTapDetector.reset()
                    cancelPendingChapterJump()
                }
            }
        }
        session = MediaSession.Builder(this, exoPlayer)
            .setCallback(mediaButtonCallback)
            .build()
        // Notificación de reproducción con la identidad de la app: canal propio
        // y el icono monocromo de la marca (pisado por merge de recursos).
        setMediaNotificationProvider(
            DefaultMediaNotificationProvider.Builder(this)
                .setChannelId(CANAL_REPRODUCCION)
                .setChannelName(R.string.reproduccion_channel)
                .setNotificationId(NOTIFICACION_REPRODUCCION)
                .build(),
        )
        writer = PlaybackProgressWriter(app.progress, scope)
        sessions = ListeningSessionRecorder(app.listeningSessions, scope)
        effects = AudioEffectsController(exoPlayer, app.settings, app.effectsState, scope)
            .also { controller -> controller.start() }
        ticker = scope.launch {
            while (true) {
                delay(POSITION_POLL_MS)
                if (exoPlayer.isPlaying) persist(force = false)
            }
        }
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? = session

    override fun onTaskRemoved(rootIntent: Intent?) {
        val exoPlayer = player ?: return
        if (!exoPlayer.playWhenReady || exoPlayer.mediaItemCount == 0) stopSelf()
    }

    override fun onDestroy() {
        persistBlocking()
        runBlocking { sessions?.stopNow() }
        ticker?.cancel()
        cancelPendingChapterJump()
        doubleTapDetector.reset()
        effects?.release()
        effects = null
        session?.release()
        player?.release()
        player = null
        session = null
        scope.cancel()
        super.onDestroy()
    }

    /**
     * Intercepta NEXT/PREVIOUS del auricular con el doble toque activo: el
     * primer toque espera [DoubleTapDetector.WINDOW_MS] antes del salto de
     * capítulo normal y el segundo cancela ese salto para buscar 30 s
     * adelante o 15 s atrás. Con la preferencia apagada devuelve `false`
     * para que Media3 aplique su comportamiento por defecto.
     *
     * La verificación con un auricular real queda pendiente; los tests JVM
     * cubren el detector y el clampeo del salto, no la ruta del sistema
     * operativo.
     */
    private fun handleMediaButton(intent: Intent): Boolean {
        if (!dobleToqueBluetoothActivo) return false
        val keyEvent = intent.mediaButtonKeyEvent() ?: return false
        if (keyEvent.action != KeyEvent.ACTION_DOWN || keyEvent.repeatCount > 0) return false
        val button = keyEvent.keyCode.asDoubleTapButton()
        if (button == null) {
            flushPendingChapterJump()
            return false
        }
        return when (val tap = doubleTapDetector.onTap(button, SystemClock.uptimeMillis())) {
            is DoubleTapDetector.Tap.First -> {
                scheduleChapterJump(tap.button)
                true
            }

            is DoubleTapDetector.Tap.DoubleTap -> {
                cancelPendingChapterJump()
                seekByDoubleTap(tap.button)
                true
            }

            is DoubleTapDetector.Tap.Flush -> {
                cancelPendingChapterJump()
                jumpToChapter(tap.pending)
                scheduleChapterJump(tap.button)
                true
            }
        }
    }

    /** Ejecuta ya la pulsación pendiente cuando llega otra tecla distinta. */
    private fun flushPendingChapterJump() {
        val pending = doubleTapDetector.pending() ?: return
        doubleTapDetector.reset()
        cancelPendingChapterJump()
        jumpToChapter(pending)
    }

    private fun scheduleChapterJump(button: DoubleTapDetector.Button) {
        cancelPendingChapterJump()
        pendingChapterJump = scope.launch {
            delay(DoubleTapDetector.WINDOW_MS)
            doubleTapDetector.reset()
            pendingChapterJump = null
            jumpToChapter(button)
        }
    }

    private fun cancelPendingChapterJump() {
        pendingChapterJump?.cancel()
        pendingChapterJump = null
    }

    /** Salto de capítulo de un toque, el mismo que el control del reproductor. */
    private fun jumpToChapter(button: DoubleTapDetector.Button) {
        val exoPlayer = player ?: return
        if (exoPlayer.mediaItemCount == 0) return
        when (button) {
            DoubleTapDetector.Button.NEXT -> exoPlayer.seekToNextMediaItem()
            DoubleTapDetector.Button.PREVIOUS -> exoPlayer.seekToPreviousMediaItem()
        }
    }

    private fun seekByDoubleTap(button: DoubleTapDetector.Button) {
        val exoPlayer = player ?: return
        if (exoPlayer.currentMediaItem == null) return
        exoPlayer.seekTo(DoubleTapSeek.targetFrom(exoPlayer.currentPosition, button))
    }

    @Suppress("DEPRECATION")
    private fun Intent.mediaButtonKeyEvent(): KeyEvent? =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            getParcelableExtra(Intent.EXTRA_KEY_EVENT, KeyEvent::class.java)
        } else {
            getParcelableExtra(Intent.EXTRA_KEY_EVENT)
        }

    private fun Int.asDoubleTapButton(): DoubleTapDetector.Button? = when (this) {
        KeyEvent.KEYCODE_MEDIA_NEXT -> DoubleTapDetector.Button.NEXT
        KeyEvent.KEYCODE_MEDIA_PREVIOUS -> DoubleTapDetector.Button.PREVIOUS
        else -> null
    }

    private fun persist(force: Boolean) {
        val exoPlayer = player ?: return
        val ref = exoPlayer.currentMediaItem?.chapterRef() ?: return
        val progressWriter = writer ?: return
        val positionMs = exoPlayer.currentPosition
        if (!force) {
            progressWriter.record(ref.bookId, ref.chapterIndex, ref.sidecarPath, positionMs)
            return
        }
        val terminado = exoPlayer.playbackState == Player.STATE_ENDED
        scope.launch {
            progressWriter.saveNow(
                ref.bookId,
                ref.chapterIndex,
                ref.sidecarPath,
                positionMs,
                completed = terminado,
            )
        }
    }

    private fun persistBlocking() {
        val exoPlayer = player ?: return
        val ref = exoPlayer.currentMediaItem?.chapterRef() ?: return
        val progressWriter = writer ?: return
        val terminado = exoPlayer.playbackState == Player.STATE_ENDED
        runBlocking {
            progressWriter.saveNow(
                ref.bookId,
                ref.chapterIndex,
                ref.sidecarPath,
                exoPlayer.currentPosition,
                completed = terminado,
            )
        }
    }

    private companion object {
        /** Sondeo del guardado periódico; el intervalo real lo aplica el writer. */
        const val POSITION_POLL_MS = 1_000L

        /** Canal de la notificación de reproducción (fase 8). */
        const val CANAL_REPRODUCCION = "reproduccion"

        /** Id fijo de la notificación de reproducción. */
        const val NOTIFICACION_REPRODUCCION = 4114
    }
}
