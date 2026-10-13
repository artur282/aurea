package com.artur282.audilibros.playback

import android.content.Intent
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.session.DefaultMediaNotificationProvider
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import com.artur282.audilibros.AudilibrosApp
import com.artur282.audilibros.R
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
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
        val app = application as AudilibrosApp
        val exoPlayer = ExoPlayer.Builder(this).build()
        player = exoPlayer
        exoPlayer.addListener(listener)
        session = MediaSession.Builder(this, exoPlayer).build()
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
        effects?.release()
        effects = null
        session?.release()
        player?.release()
        player = null
        session = null
        scope.cancel()
        super.onDestroy()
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
