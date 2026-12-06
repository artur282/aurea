package com.artur282.aurea.core.metrics

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Contrato del formato JSONL de [ConversionMetricsJson]: una línea por métrica,
 * round-trip exacto, escapes correctos y lectura tolerante que descarta sólo
 * las líneas corruptas.
 */
class ConversionMetricsJsonTest {

    @Test
    fun `codifica una sola linea con el esquema esperado`() {
        val linea = ConversionMetricsJson.encode(metrica())

        val esperada = "{\"bookId\":\"libro-1\",\"chapterIndex\":3,\"timestampMs\":1767225600000," +
            "\"wallMs\":5000,\"audioMs\":10000,\"rtf\":0.5,\"heapPeakBytes\":${123L * MB}," +
            "\"nativePeakBytes\":${278L * MB},\"voice\":\"ef_dora\"}"
        assertEquals(esperada, linea)
        assertFalse(linea.contains('\n'))
    }

    @Test
    fun `round trip exacto de todos los campos`() {
        val original = metrica(rtf = 1.0 / 3.0, nativePeakBytes = ConversionMetric.NATIVE_UNKNOWN)

        assertEquals(original, ConversionMetricsJson.decode(ConversionMetricsJson.encode(original)))
    }

    @Test
    fun `escapa comillas barras y controles en los textos`() {
        val original = metrica(
            bookId = "li\"bro\\1",
            voice = "Voz \"es\"\nsegunda línea",
        )

        assertEquals(original, ConversionMetricsJson.decode(ConversionMetricsJson.encode(original)))
    }

    @Test
    fun `tolera lineas vacias y corruptas entre lineas validas`() {
        val primera = metrica(chapterIndex = 0)
        val segunda = metrica(chapterIndex = 1)
        val texto = listOf(
            ConversionMetricsJson.encode(primera),
            "",
            "esto no es json",
            """{"bookId":"rota"}""",
            "[1,2,3]",
            "\uFEFF",
            ConversionMetricsJson.encode(segunda),
        ).joinToString("\n")

        assertEquals(listOf(primera, segunda), ConversionMetricsJson.decodeLines(texto))
    }

    @Test
    fun `ignora campos desconocidos para permitir crecer el formato`() {
        val linea = ConversionMetricsJson.encode(metrica()).dropLast(1) + ""","extra":"futuro"}"""

        assertEquals(metrica(), ConversionMetricsJson.decode(linea))
    }

    @Test
    fun `una linea sin campos obligatorios no es una metrica`() {
        assertNull(ConversionMetricsJson.decode("""{"bookId":"x","chapterIndex":0}"""))
        assertNull(ConversionMetricsJson.decode("""{"bookId":"","chapterIndex":0,"timestampMs":1,"wallMs":1,"audioMs":1,"rtf":1.0,"heapPeakBytes":1,"nativePeakBytes":-1,"voice":"v"}"""))
        assertNull(ConversionMetricsJson.decode("""{"bookId":"x","chapterIndex":-1,"timestampMs":1,"wallMs":1,"audioMs":1,"rtf":1.0,"heapPeakBytes":1,"nativePeakBytes":-1,"voice":"v"}"""))
        assertNull(ConversionMetricsJson.decode("""{"bookId":"x","chapterIndex":0,"timestampMs":1,"wallMs":1,"audioMs":0,"rtf":1.0,"heapPeakBytes":1,"nativePeakBytes":-1,"voice":"v"}"""))
        assertNull(ConversionMetricsJson.decode("""{"bookId":"x","chapterIndex":0,"timestampMs":1,"wallMs":1,"audioMs":1,"rtf":"1.0","heapPeakBytes":1,"nativePeakBytes":-1,"voice":"v"}"""))
        assertNull(ConversionMetricsJson.decode("""{"bookId":"x","chapterIndex":0,"timestampMs":1,"wallMs":1,"audioMs":1,"rtf":1.0,"heapPeakBytes":1,"nativePeakBytes":-2,"voice":"v"}"""))
        assertNull(ConversionMetricsJson.decode("""{"bookId":"x","chapterIndex":0,"timestampMs":1,"wallMs":1,"audioMs":1,"rtf":1.0,"heapPeakBytes":1,"voice":"v"}"""))
    }

    @Test
    fun `conserva la metrica nativa desconocida`() {
        val original = metrica(nativePeakBytes = ConversionMetric.NATIVE_UNKNOWN)

        val decodificada = ConversionMetricsJson.decode(ConversionMetricsJson.encode(original))!!

        assertEquals(ConversionMetric.NATIVE_UNKNOWN, decodificada.nativePeakBytes)
    }

    @Test
    fun `decodifica un texto con BOM inicial`() {
        val original = metrica()
        val texto = "\uFEFF" + ConversionMetricsJson.encode(original)

        assertEquals(listOf(original), ConversionMetricsJson.decodeLines(texto))
    }

    @Test
    fun `el rtf no finito se escribe como cero para no romper el json`() {
        val linea = ConversionMetricsJson.encode(metrica(rtf = Double.NaN))

        assertTrue(linea.contains("\"rtf\":0.0"))
        assertEquals(0.0, ConversionMetricsJson.decode(linea)!!.rtf, 0.0)
    }

    private fun metrica(
        bookId: String = "libro-1",
        chapterIndex: Int = 3,
        rtf: Double = 0.5,
        nativePeakBytes: Long = 278L * MB,
        voice: String = "ef_dora",
    ): ConversionMetric = ConversionMetric(
        bookId = bookId,
        chapterIndex = chapterIndex,
        timestampMs = 1_767_225_600_000,
        wallMs = 5_000,
        audioMs = 10_000,
        rtf = rtf,
        heapPeakBytes = 123L * MB,
        nativePeakBytes = nativePeakBytes,
        voice = voice,
    )

    private companion object {
        const val MB = 1024L * 1024L
    }
}
