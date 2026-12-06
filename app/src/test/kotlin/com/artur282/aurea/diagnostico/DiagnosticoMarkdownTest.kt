package com.artur282.aurea.diagnostico

import com.artur282.aurea.core.metrics.ConversionMetric
import java.time.Instant
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Contrato de [DiagnosticoMarkdown] y del formato compartido: agregados
 * correctos, una fila por capítulo, celdas escapadas y documento vacío
 * explicado.
 */
class DiagnosticoMarkdownTest {

    private val zona: ZoneId = ZoneId.of("UTC")
    private val generadoEn: Long = Instant.parse("2026-12-05T14:33:00Z").toEpochMilli()

    @Test
    fun `incluye agregados y una fila por capitulo`() {
        val markdown = DiagnosticoMarkdown.render(
            metricas = listOf(
                metrica(chapterIndex = 0, wallMs = 5_000, audioMs = 10_000, rtf = 0.5),
                metrica(chapterIndex = 1, wallMs = 9_000, audioMs = 30_000, rtf = 0.3),
            ),
            generadoEnMs = generadoEn,
            zona = zona,
        )

        assertTrue(markdown.startsWith("# Diagnóstico de conversión"))
        assertTrue(markdown.contains("Generado el 05/12/2026 14:33 · 2 capítulo(s) medido(s)"))
        assertTrue(markdown.contains("| RTF medio | 0.400 |"))
        assertTrue(markdown.contains("| Mejor RTF | 0.300 |"))
        assertTrue(markdown.contains("| Peor RTF | 0.500 |"))
        assertTrue(markdown.contains("| Audio total | 40.0 s |"))
        assertTrue(markdown.contains("| Pared total | 14.0 s |"))
        assertTrue(markdown.contains("| Heap pico | 123 MB |"))
        assertTrue(markdown.contains("| Nativo pico | 278 MB |"))
        assertTrue(markdown.contains("| Capítulos medidos | 2 |"))
        assertTrue(markdown.contains("## Por capítulo"))
        assertTrue(
            markdown.contains(
                "| libro-a | 1 | ef_dora | 0.500 | 5.0 s | 10.0 s | 123 MB | 278 MB | 05/12/2026 10:00 |",
            ),
        )
        assertTrue(
            markdown.contains(
                "| libro-a | 2 | ef_dora | 0.300 | 9.0 s | 30.0 s | 123 MB | 278 MB | 05/12/2026 10:00 |",
            ),
        )
    }

    @Test
    fun `sin metricas explica que no hay datos`() {
        val markdown = DiagnosticoMarkdown.render(emptyList(), generadoEnMs = generadoEn, zona = zona)

        assertTrue(markdown.contains("Sin métricas de conversión todavía."))
        assertTrue(markdown.contains("| Capítulos medidos | 0 |"))
        assertTrue(markdown.contains("| RTF medio | — |"))
        assertFalse(markdown.contains("## Por capítulo"))
    }

    @Test
    fun `escapa pipes y saltos de linea en las celdas`() {
        val markdown = DiagnosticoMarkdown.render(
            metricas = listOf(
                metrica(
                    bookId = "li|bro\nsegundo",
                    voice = "voz|rara",
                    nativePeakBytes = ConversionMetric.NATIVE_UNKNOWN,
                ),
            ),
            generadoEnMs = generadoEn,
            zona = zona,
        )

        assertTrue(markdown.contains("| li\\|bro segundo | 1 | voz\\|rara |"))
        assertTrue(markdown.contains("| — | 05/12/2026 10:00 |"))
    }

    @Test
    fun `formatea duraciones rtf y memoria para diagnostico`() {
        assertEquals("850 ms", duracionDeConversion(850))
        assertEquals("12.3 s", duracionDeConversion(12_300))
        assertEquals("1 min 15 s", duracionDeConversion(75_000))
        assertEquals("1 h 05 min", duracionDeConversion(3_900_000))
        assertEquals(SIN_DATO, duracionDeConversion(-1))
        assertEquals("0.333", rtfLegible(1.0 / 3.0))
        assertEquals(SIN_DATO, rtfLegible(Double.NaN))
        assertEquals("12 MB", memoriaDeBytes(12L * 1024 * 1024))
        assertEquals(SIN_DATO, memoriaDeBytes(ConversionMetric.NATIVE_UNKNOWN))
    }

    private fun metrica(
        bookId: String = "libro-a",
        chapterIndex: Int = 0,
        wallMs: Long = 5_000,
        audioMs: Long = 10_000,
        rtf: Double = 0.5,
        nativePeakBytes: Long = 278L * MB,
        voice: String = "ef_dora",
    ): ConversionMetric = ConversionMetric(
        bookId = bookId,
        chapterIndex = chapterIndex,
        timestampMs = Instant.parse("2026-12-05T10:00:00Z").toEpochMilli(),
        wallMs = wallMs,
        audioMs = audioMs,
        rtf = rtf,
        heapPeakBytes = 123L * MB,
        nativePeakBytes = nativePeakBytes,
        voice = voice,
    )

    private companion object {
        const val MB = 1024L * 1024L
    }
}
