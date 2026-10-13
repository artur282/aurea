package com.artur282.audilibros.tts.audio

import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * Tests JVM de [LinearResampler]: la interpolación lineal que adapta los
 * 22050 Hz del motor VITS a los 48000 Hz que exige Opus.
 *
 * El remuestreador es deliberadamente simple (interpolación lineal, sin filtro
 * antialias); estos tests fijan lo que **sí** garantiza: conserva la duración,
 * la componente continua queda intacta y la señal no se amplifica ni se corta.
 */
class LinearResamplerTest {

    @Test
    fun `la misma frecuencia de entrada y salida devuelve la señal intacta`() {
        val samples = floatArrayOf(0.25f, -0.5f, 1.0f)

        val out = LinearResampler.resample(samples, 22050, 22050)

        assertContentEquals(samples, out)
    }

    @Test
    fun `de 22050 a 48000 conserva la duración con error menor de un frame`() {
        val entrada = FloatArray(22_050) { 0f }

        val salida = LinearResampler.resample(entrada, 22050, 48000)

        assertEquals(1_000L, salida.size * 1000L / 48000L)
        assertEquals(48_000, salida.size)
    }

    @Test
    fun `una señal continua sale sin cambios`() {
        val entrada = FloatArray(441) { 0.5f }

        val salida = LinearResampler.resample(entrada, 22050, 48000)

        assertTrue(salida.all { abs(it - 0.5f) < 1e-6f })
    }

    @Test
    fun `interpola linealmente entre muestras vecinas`() {
        val rampa = floatArrayOf(0f, 1f, 2f, 3f)

        val salida = LinearResampler.resample(rampa, 2, 4)

        assertContentEquals(
            floatArrayOf(0f, 0.5f, 1f, 1.5f, 2f, 2.5f, 3f, 3f),
            salida,
        )
    }

    @Test
    fun `una entrada vacía sale vacía sin tocar las muestras`() {
        val salida = LinearResampler.resample(FloatArray(0), 22050, 48000)

        assertEquals(0, salida.size)
    }

    @Test
    fun `rechaza frecuencias no positivas`() {
        val error = runCatching { LinearResampler.resample(floatArrayOf(1f), 0, 48000) }
            .exceptionOrNull()

        assertTrue(error is IllegalArgumentException, "esperaba IllegalArgumentException, hubo $error")
    }
}
