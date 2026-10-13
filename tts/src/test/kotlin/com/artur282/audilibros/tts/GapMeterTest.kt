package com.artur282.audilibros.tts

import kotlin.test.Test
import kotlin.test.assertEquals

/**
 * Tests JVM de [GapMeter]: la contabilidad del silencio audible antes de una
 * frase. Es lo que evita que el hueco quede topado por la ventana de `poll`:
 * cada ventana agotada se suma y el audio que ya cubría la espera se descuenta
 * una sola vez.
 */
class GapMeterTest {

    @Test
    fun `una síntesis de 800 ms con el buffer vacío deja un hueco de 800 ms`() {
        val meter = GapMeter()

        meter.beginWait(bufferedAtStartMs = 0)
        repeat(16) { meter.addWaitWindow(POLL_WINDOW_MS) }

        assertEquals(800, meter.endWait())
    }

    @Test
    fun `el audio ya encolado cubre la espera y no hay hueco`() {
        val meter = GapMeter()

        meter.beginWait(bufferedAtStartMs = 1_000)
        meter.addWaitWindow(300)

        assertEquals(0, meter.endWait())
    }

    @Test
    fun `el audio encolado cubre sólo parte de la espera`() {
        val meter = GapMeter()

        meter.beginWait(bufferedAtStartMs = 200)
        meter.addWaitWindow(300)

        assertEquals(100, meter.endWait())
    }

    @Test
    fun `cada espera se contabiliza desde cero`() {
        val meter = GapMeter()

        meter.beginWait(bufferedAtStartMs = 0)
        meter.addWaitWindow(500)
        assertEquals(500, meter.endWait())

        meter.beginWait(bufferedAtStartMs = 400)
        meter.addWaitWindow(450)
        assertEquals(50, meter.endWait())
    }

    private companion object {
        const val POLL_WINDOW_MS = 50L
    }
}
