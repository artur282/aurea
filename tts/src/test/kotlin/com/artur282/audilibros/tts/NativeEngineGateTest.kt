package com.artur282.audilibros.tts

import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlin.concurrent.thread
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

/**
 * Tests JVM de [NativeEngineGate]: el cerrojo que serializa síntesis y release
 * vive aquí, no en sherpa-onnx, así que se puede probar sin motor nativo. Un
 * fallo de esta clase equivale a un use-after-free del motor real.
 */
class NativeEngineGateTest {

    @Test
    fun `sintetizar despues de cerrar lanza IllegalStateException`() {
        val gate = NativeEngineGate {}

        gate.close()

        assertFailsWith<IllegalStateException> { gate.runWithEngine { "síntesis" } }
    }

    @Test
    fun `cerrar dos veces libera el nativo una sola vez`() {
        var releases = 0
        val gate = NativeEngineGate { releases++ }

        gate.close()
        gate.close()

        assertEquals(1, releases)
    }

    @Test
    fun `cerrar espera a que termine la sintesis en vuelo antes de liberar`() {
        val synthesisStarted = CountDownLatch(1)
        val finishSynthesis = CountDownLatch(1)
        var releases = 0
        val gate = NativeEngineGate { releases++ }
        val synthesizer = thread {
            gate.runWithEngine {
                synthesisStarted.countDown()
                assertTrue(finishSynthesis.await(WAIT_TIMEOUT_MS, TimeUnit.MILLISECONDS))
            }
        }
        assertTrue(synthesisStarted.await(WAIT_TIMEOUT_MS, TimeUnit.MILLISECONDS))

        val closer = thread { gate.close() }
        Thread.sleep(SETTLE_MS)

        assertEquals(
            expected = 0,
            actual = releases,
            message = "El nativo se liberó con una síntesis en vuelo",
        )
        assertTrue(
            actual = closer.isAlive,
            message = "close debía estar esperando a la síntesis",
        )

        finishSynthesis.countDown()
        synthesizer.join(WAIT_TIMEOUT_MS)
        closer.join(WAIT_TIMEOUT_MS)

        assertEquals(1, releases)
        assertFailsWith<IllegalStateException> { gate.runWithEngine { "tarde" } }
    }

    private companion object {
        const val WAIT_TIMEOUT_MS = 5_000L
        const val SETTLE_MS = 200L
    }
}
