package com.artur282.aurea.conversion

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * Contrato de [MemoryPeaks]: conserva el máximo de cada medida durante la
 * conversión y no borra un pico nativo conocido con una lectura posterior
 * desconocida.
 */
class MemoryPeaksTest {

    @Test
    fun `conserva el maximo de heap y nativo`() {
        val peaks = MemoryPeaks()
            .track(MemoryProbe.Reading(heapUsedBytes = 100, nativeBytes = 200))
            .track(MemoryProbe.Reading(heapUsedBytes = 80, nativeBytes = 300))
            .track(MemoryProbe.Reading(heapUsedBytes = 150, nativeBytes = 150))

        assertEquals(150L, peaks.heapPeakBytes)
        assertEquals(300L, peaks.nativePeakBytes)
    }

    @Test
    fun `una lectura nativa desconocida no borra el pico conocido`() {
        val peaks = MemoryPeaks()
            .track(MemoryProbe.Reading(heapUsedBytes = 10, nativeBytes = 500))
            .track(MemoryProbe.Reading(heapUsedBytes = 20, nativeBytes = MemoryProbe.UNKNOWN))

        assertEquals(20L, peaks.heapPeakBytes)
        assertEquals(500L, peaks.nativePeakBytes)
    }

    @Test
    fun `sin lectura nativa el pico queda desconocido`() {
        val peaks = MemoryPeaks()
            .track(MemoryProbe.Reading(heapUsedBytes = 10, nativeBytes = MemoryProbe.UNKNOWN))

        assertEquals(10L, peaks.heapPeakBytes)
        assertEquals(MemoryProbe.UNKNOWN, peaks.nativePeakBytes)
    }
}
