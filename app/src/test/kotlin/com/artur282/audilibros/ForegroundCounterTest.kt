package com.artur282.audilibros

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Contrato de [ForegroundCounter]: la app está en primer plano mientras haya
 * al menos una actividad arrancada y el contador nunca baja de cero.
 */
class ForegroundCounterTest {

    @Test
    fun `sin actividades arrancadas no está en primer plano`() {
        assertFalse(ForegroundCounter().isInForeground)
    }

    @Test
    fun `con una actividad arrancada está en primer plano`() {
        val counter = ForegroundCounter()

        counter.onStarted()

        assertTrue(counter.isInForeground)
    }

    @Test
    fun `al parar la última actividad vuelve a segundo plano`() {
        val counter = ForegroundCounter()
        counter.onStarted()

        counter.onStopped()

        assertFalse(counter.isInForeground)
    }

    @Test
    fun `el relevo de dos actividades no deja el contador en negativo`() {
        val counter = ForegroundCounter()
        counter.onStarted()
        counter.onStarted()

        counter.onStopped()

        assertTrue(counter.isInForeground)
        counter.onStopped()
        counter.onStopped()
        assertFalse(counter.isInForeground)
    }
}
