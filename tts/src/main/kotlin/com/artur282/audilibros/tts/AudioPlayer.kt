package com.artur282.audilibros.tts

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import kotlin.math.roundToInt

/**
 * Reproductor PCM mono sobre un [AudioTrack] propio en modo streaming.
 *
 * Existe para saltarse el buffer pequeño del `TextToSpeech` del sistema: la voz
 * se sintetiza por frases y se encola aquí; con un buffer amplio el
 * `AudioTrack` aguanta los huecos entre frases sin underruns (el bug que este
 * proyecto viene a arreglar).
 *
 * **Hilos:** no crea ni gestiona hilos; es un envoltorio fino. [write] es
 * bloqueante (ver su documentación) y la política productor/consumidor es
 * responsabilidad del pipeline (tarea 4).
 *
 * @param sampleRate frecuencia de muestreo del audio sintetizado (p. ej.
 *   `GeneratedAudio.sampleRate`, 22050 Hz para la voz por defecto).
 */
class AudioPlayer(sampleRate: Int) : AutoCloseable {

    private val track: AudioTrack = createTrack(sampleRate)
    private var released = false

    /** `true` mientras el `AudioTrack` esté reproduciendo. */
    val isPlaying: Boolean
        get() = !released && track.playState == AudioTrack.PLAYSTATE_PLAYING

    /** Frames presentados por el altavoz desde el inicio (diagnóstico). */
    val playbackHeadFrames: Int
        get() = if (released) 0 else track.playbackHeadPosition

    /** Underruns acumulados; 0 es lo deseable (diagnóstico). */
    val underrunCount: Int
        get() = if (released) 0 else track.underrunCount

    /** Arranca o reanuda la reproducción. Idempotente. */
    fun play() {
        if (released || isPlaying) return
        track.play()
    }

    /**
     * Convierte [samples] (float en [-1, 1]) a PCM 16 bits y los encola.
     *
     * **Bloquea** hasta copiar todos los frames al buffer interno (si
     * [samples] no cabe, tarda lo que el altavoz tarde en consumirlos); ese
     * bloqueo es la contrapresión natural del pipeline. Requiere [play]
     * previo: un `AudioTrack` parado no bloquea y sólo acepta lo que quepa.
     *
     * @return frames aceptados; 0 si ya se liberó o [samples] está vacío.
     */
    fun write(samples: FloatArray): Int {
        if (released || samples.isEmpty()) return 0
        val pcm = ShortArray(samples.size) { toPcm16(samples[it]) }
        return track.write(pcm, 0, pcm.size)
    }

    /** Pausa la reproducción conservando lo encolado. Idempotente. */
    fun pause() {
        if (released || !isPlaying) return
        track.pause()
    }

    /**
     * Detiene la reproducción descartando lo pendiente. Idempotente.
     *
     * `AudioTrack.stop()` en modo streaming termina de reproducir el último
     * buffer encolado; aquí hace falta el corte inmediato, así que se pausa,
     * se vacía el buffer (`flush`) y por último se para.
     */
    fun stop() {
        if (released || track.playState == AudioTrack.PLAYSTATE_STOPPED) return
        pause()
        track.flush()
        track.stop()
    }

    /** Libera el `AudioTrack`. Idempotente. */
    fun release() {
        if (released) return
        track.release()
        released = true
    }

    override fun close() = release()

    private companion object {
        /**
         * Multiplicador del buffer mínimo. Es deliberadamente generoso: el
         * `AudioTrack` del sistema se queda corto entre frases y provoca
         * underruns; 4× el mínimo absorbe las pausas de la síntesis.
         */
        const val BUFFER_SIZE_MULTIPLIER = 4
        const val CHANNEL_MASK = AudioFormat.CHANNEL_OUT_MONO
        const val ENCODING = AudioFormat.ENCODING_PCM_16BIT

        fun toPcm16(sample: Float): Short =
            (sample.coerceIn(-1f, 1f) * Short.MAX_VALUE).roundToInt().toShort()

        fun createTrack(sampleRate: Int): AudioTrack {
            val attributes = AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_MEDIA)
                .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                .build()
            val format = AudioFormat.Builder()
                .setEncoding(ENCODING)
                .setSampleRate(sampleRate)
                .setChannelMask(CHANNEL_MASK)
                .build()
            val minBufferBytes = AudioTrack.getMinBufferSize(sampleRate, CHANNEL_MASK, ENCODING)
            require(minBufferBytes > 0) {
                "getMinBufferSize falló (error=$minBufferBytes) para sampleRate=$sampleRate"
            }
            val player = AudioTrack.Builder()
                .setAudioAttributes(attributes)
                .setAudioFormat(format)
                .setBufferSizeInBytes(minBufferBytes * BUFFER_SIZE_MULTIPLIER)
                .setTransferMode(AudioTrack.MODE_STREAM)
                .build()
            val state = player.state
            if (state != AudioTrack.STATE_INITIALIZED) {
                player.release()
                error("AudioTrack no inicializado (state=$state, sampleRate=$sampleRate)")
            }
            return player
        }
    }
}
