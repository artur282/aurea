package com.artur282.audilibros.tts

import android.os.SystemClock
import android.util.Log
import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlin.math.PI
import kotlin.math.sin
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Prueba de hardware de [AudioPlayer]: reproduce un tono de 2 s en streaming y
 * comprueba que el `AudioTrack` no pierde frames ni se queda sin datos.
 *
 * El tono va seguido de [TAIL_FRAMES] de silencio, como en el uso real (el
 * pipeline encola la frase siguiente sin dejar el buffer seco): sin esa cola,
 * el drenaje del último frame deja el dispositivo pidiendo audio y cuenta un
 * underrun de final de stream que no es responsabilidad del reproductor.
 *
 * El audio se escribe en trozos, no de una vez, porque el buffer interno es
 * pequeño frente a la duración total; trocear replica el patrón del pipeline.
 */
@RunWith(AndroidJUnit4::class)
class AudioPlayerTest {

    @Test
    fun reproduceElTonoCompletoYSinUnderruns() {
        val player = AudioPlayer(SAMPLE_RATE)
        try {
            val stream = sineTone(TOTAL_FRAMES, TONE_HZ) + FloatArray(TAIL_FRAMES)
            val primed = primeBeforePlay(player, stream)
            player.play()
            val framesWritten = streamAll(player, stream, primed)
            val completed = awaitPlaybackEnd(player)
            val head = player.playbackHeadFrames
            val underruns = player.underrunCount
            Log.i(
                TAG,
                "sampleRate=$SAMPLE_RATE cebado=$primed framesEscritos=$framesWritten head=$head " +
                    "underruns=$underruns completado=$completed",
            )
            assertEquals(
                "Frames escritos distintos de los esperados",
                STREAM_FRAMES,
                framesWritten,
            )
            assertTrue(
                "La reproducción no terminó a tiempo: head=$head de $TOTAL_FRAMES frames",
                completed,
            )
            assertEquals("El AudioTrack sufrió underruns", 0, underruns)
        } finally {
            player.release()
        }
    }

    @Test
    fun pauseEsIdempotente() {
        val player = AudioPlayer(SAMPLE_RATE)
        try {
            player.play()
            player.pause()
            player.pause()
            assertFalse("Tras pause no debe indicar reproducción", player.isPlaying)
        } finally {
            player.release()
        }
    }

    @Test
    fun stopEsIdempotenteYElReleasePosteriorEsSeguro() {
        val player = AudioPlayer(SAMPLE_RATE)
        player.stop()
        player.play()
        player.stop()
        player.stop()
        assertFalse("Tras stop no debe indicar reproducción", player.isPlaying)
        player.release()
        player.release()
        player.stop()
        assertFalse("Tras release no debe indicar reproducción", player.isPlaying)
    }

    @Test
    fun releaseEsIdempotenteYcortaLaEscritura() {
        val player = AudioPlayer(SAMPLE_RATE)
        player.play()
        player.release()
        player.release()
        assertFalse("Tras release no debe indicar reproducción", player.isPlaying)
        assertEquals(
            "Escribir tras release no debe aceptar muestras",
            0,
            player.write(floatArrayOf(0f, 0.5f, -0.5f)),
        )
    }

    /** Encola todo lo que quepa antes de que el `AudioTrack` esté sonando. */
    private fun primeBeforePlay(player: AudioPlayer, samples: FloatArray): Int {
        var written = 0
        while (written < samples.size) {
            val end = minOf(written + CHUNK_FRAMES, samples.size)
            val frames = player.write(samples.copyOfRange(written, end))
            if (frames == 0) break
            written += frames
        }
        return written
    }

    private fun streamAll(player: AudioPlayer, samples: FloatArray, from: Int): Int {
        var written = from
        while (written < samples.size) {
            val end = minOf(written + CHUNK_FRAMES, samples.size)
            val frames = player.write(samples.copyOfRange(written, end))
            assertTrue("write no avanzó: written=$written de ${samples.size}", frames > 0)
            written += frames
        }
        return written
    }

    private fun awaitPlaybackEnd(player: AudioPlayer): Boolean {
        val deadline = SystemClock.elapsedRealtime() + PLAYBACK_TIMEOUT_MS
        while (player.playbackHeadFrames < TOTAL_FRAMES && SystemClock.elapsedRealtime() < deadline) {
            SystemClock.sleep(POLL_INTERVAL_MS)
        }
        return player.playbackHeadFrames >= TOTAL_FRAMES
    }

    private fun sineTone(frames: Int, frequencyHz: Double): FloatArray =
        FloatArray(frames) { index ->
            (AMPLITUDE * sin(2.0 * PI * frequencyHz * index / SAMPLE_RATE)).toFloat()
        }

    private companion object {
        const val TAG = "AudioPlayerTest"
        const val SAMPLE_RATE = 22050
        const val DURATION_SECONDS = 2
        const val TOTAL_FRAMES = SAMPLE_RATE * DURATION_SECONDS
        const val TAIL_FRAMES = SAMPLE_RATE
        const val STREAM_FRAMES = TOTAL_FRAMES + TAIL_FRAMES
        const val TONE_HZ = 440.0
        const val AMPLITUDE = 0.5
        const val CHUNK_FRAMES = 1024
        const val PLAYBACK_TIMEOUT_MS = 15_000L
        const val POLL_INTERVAL_MS = 10L
    }
}
