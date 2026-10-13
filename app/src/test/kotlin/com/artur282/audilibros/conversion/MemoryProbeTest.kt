package com.artur282.audilibros.conversion

import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Contrato de [MemoryProbe]: el resumen del arranque de capítulo publica heap y
 * memoria nativa en MB, y avisa cuando la lectura nativa no está disponible.
 */
class MemoryProbeTest {

    @Test
    fun `el resumen publica heap y nativo en MB`() {
        val resumen = MemoryProbe.describe(
            usedBytes = 64L * MB,
            maxBytes = 256L * MB,
            nativeBytes = 278L * MB,
        )

        assertTrue(resumen.contains("heap 64/256 MB"))
        assertTrue(resumen.contains("nativo 278 MB"))
    }

    @Test
    fun `sin lectura nativa el resumen lo dice`() {
        val resumen = MemoryProbe.describe(usedBytes = 0, maxBytes = 0, nativeBytes = MemoryProbe.UNKNOWN)

        assertTrue(resumen.contains("no disponible"))
    }

    private companion object {
        const val MB = 1024L * 1024L
    }
}
