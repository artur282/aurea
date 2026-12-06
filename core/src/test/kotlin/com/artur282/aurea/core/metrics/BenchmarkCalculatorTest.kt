package com.artur282.aurea.core.metrics

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * Contrato de [BenchmarkCalculator]: RTF por muestra y agregados de media,
 * mínimo, máximo y totales, con las muestras inválidas fuera del conjunto.
 */
class BenchmarkCalculatorTest {

    @Test
    fun `el rtf es el tiempo de pared entre el audio`() {
        assertEquals(0.5, BenchmarkCalculator.rtf(wallMs = 5_000, audioMs = 10_000)!!, 0.0)
        assertEquals(2.0, BenchmarkCalculator.rtf(wallMs = 2_000, audioMs = 1_000)!!, 0.0)
        assertEquals(0.0, BenchmarkCalculator.rtf(wallMs = 0, audioMs = 1_000)!!, 0.0)
    }

    @Test
    fun `sin audio o con tiempo negativo no hay rtf`() {
        assertNull(BenchmarkCalculator.rtf(wallMs = 1_000, audioMs = 0))
        assertNull(BenchmarkCalculator.rtf(wallMs = 1_000, audioMs = -5))
        assertNull(BenchmarkCalculator.rtf(wallMs = -1, audioMs = 1_000))
    }

    @Test
    fun `agrega media minimo maximo y totales`() {
        val resumen = BenchmarkCalculator.summarize(
            listOf(
                BenchmarkSample(wallMs = 1_000, audioMs = 10_000),
                BenchmarkSample(wallMs = 3_000, audioMs = 6_000),
                BenchmarkSample(wallMs = 9_000, audioMs = 10_000),
            ),
        )

        assertEquals(3, resumen.count)
        assertEquals(0.5, resumen.meanRtf, 1e-9)
        assertEquals(0.1, resumen.minRtf, 1e-9)
        assertEquals(0.9, resumen.maxRtf, 1e-9)
        assertEquals(13_000L, resumen.totalWallMs)
        assertEquals(26_000L, resumen.totalAudioMs)
    }

    @Test
    fun `las muestras invalidas quedan fuera de agregados y totales`() {
        val resumen = BenchmarkCalculator.summarize(
            listOf(
                BenchmarkSample(wallMs = 500, audioMs = 10_000),
                BenchmarkSample(wallMs = 1_000, audioMs = 0),
                BenchmarkSample(wallMs = -1, audioMs = 2_000),
            ),
        )

        assertEquals(1, resumen.count)
        assertEquals(0.05, resumen.meanRtf, 1e-9)
        assertEquals(0.05, resumen.minRtf, 1e-9)
        assertEquals(0.05, resumen.maxRtf, 1e-9)
        assertEquals(500L, resumen.totalWallMs)
        assertEquals(10_000L, resumen.totalAudioMs)
    }

    @Test
    fun `sin muestras el resumen queda en cero`() {
        assertEquals(BenchmarkSummary(), BenchmarkCalculator.summarize(emptyList()))
    }

    @Test
    fun `una sola muestra deja media minimo y maximo iguales`() {
        val resumen = BenchmarkCalculator.summarize(
            listOf(BenchmarkSample(wallMs = 7_500, audioMs = 15_000)),
        )

        assertEquals(1, resumen.count)
        assertEquals(0.5, resumen.meanRtf, 1e-9)
        assertEquals(0.5, resumen.minRtf, 1e-9)
        assertEquals(0.5, resumen.maxRtf, 1e-9)
    }
}
