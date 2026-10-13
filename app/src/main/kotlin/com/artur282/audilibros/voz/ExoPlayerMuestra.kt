package com.artur282.audilibros.voz

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import java.io.IOException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * [ReproductorDeMuestra] con un `ExoPlayer` propio y mínimo (sin sesión ni
 * servicio: la muestra es una escucha corta en primer plano). Se construye en
 * la primera reproducción y se libera con [liberar], que el ViewModel llama en
 * `onCleared`; terminar o fallar la reproducción deja [urlSonando] a `null`.
 *
 * Sin permiso `INTERNET` no se reproduce nada: [reproducir] falla con un
 * [IOException] que la UI convierte en mensaje, en vez de reventar.
 */
class ExoPlayerMuestra(private val context: Context) : ReproductorDeMuestra {

    private val _urlSonando = MutableStateFlow<String?>(null)
    override val urlSonando: StateFlow<String?> = _urlSonando.asStateFlow()

    private var player: ExoPlayer? = null

    private val listener = object : Player.Listener {

        override fun onPlaybackStateChanged(playbackState: Int) {
            if (playbackState == Player.STATE_ENDED || playbackState == Player.STATE_IDLE) {
                _urlSonando.value = null
            }
        }

        override fun onPlayerError(error: PlaybackException) {
            _urlSonando.value = null
        }
    }

    override fun reproducir(url: String) {
        if (context.checkSelfPermission(Manifest.permission.INTERNET) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            throw IOException("Sin permiso de INTERNET no se puede escuchar la muestra")
        }
        val exo = player ?: ExoPlayer.Builder(context).build().also {
            it.addListener(listener)
            player = it
        }
        exo.stop()
        exo.setMediaItem(MediaItem.fromUri(url))
        exo.prepare()
        exo.play()
        _urlSonando.value = url
    }

    override fun detener() {
        player?.stop()
        _urlSonando.value = null
    }

    override fun liberar() {
        player?.release()
        player = null
        _urlSonando.value = null
    }
}
