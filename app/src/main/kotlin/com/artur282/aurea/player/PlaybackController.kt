package com.artur282.aurea.player

import com.artur282.aurea.playback.PlayerUiState
import kotlinx.coroutines.flow.StateFlow

/**
 * Puerta de [ReproductorViewModel] al reproductor de Media3.
 * [com.artur282.aurea.playback.PlaybackConnection] la implementa en
 * producción y los tests JVM del ViewModel usan un doble, de modo que el estado
 * y los controles se prueban sin servicio ni dispositivo.
 */
interface PlaybackController {

    /** Estado que publica el reproductor: capítulo, posición, velocidad… */
    val state: StateFlow<PlayerUiState>

    /** Carga la cola de [bookId] y empieza a sonar donde se quedó. */
    fun play(bookId: String)

    /**
     * Carga la cola de [bookId] y empieza a sonar en el capítulo
     * [chapterIndex] desde [positionMs] (p. ej. el inicio de un párrafo del
     * modo lectura). Si ese capítulo no está en la cola, reanuda como [play].
     */
    fun playFrom(bookId: String, chapterIndex: Int, positionMs: Long)

    /** Alterna reproducción y pausa. */
    fun toggle()

    /** Detiene la reproducción y descarta la cola cargada. */
    fun stop()

    /** Salta a [positionMs] dentro del capítulo. */
    fun seekTo(positionMs: Long)

    /** Salta al siguiente capítulo de la cola. */
    fun next()

    /** Vuelve al capítulo anterior de la cola. */
    fun previous()

    /** Cambia la velocidad de reproducción (0,5×–3×). */
    fun setSpeed(speed: Float)

    /** Salta al capítulo [chapterIndex] si está en la cola. */
    fun seekToChapter(chapterIndex: Int)

    /** Ajusta el volumen 0..1; el temporizador lo usa para el fundido. */
    fun setVolume(volume: Float)

    /**
     * Si [bookId] es el libro que suena, detiene la reproducción y vacía la
     * cola antes de borrar sus ficheros; con otro libro en curso no toca nada.
     */
    suspend fun stopIfCurrent(bookId: String)
}
