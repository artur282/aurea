package com.artur282.aurea.core.pdf

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * Tests del armado de libros PDF cuando el proveedor informa la geometría de
 * cada línea: bandas de cabecera y pie, folios sueltos, títulos repetidos,
 * palabras cortadas por guion y párrafos separados por huecos verticales.
 *
 * Las páginas son sintéticas: alto 800, líneas de alto 10 y coordenadas
 * `y` medidas desde el borde superior (como `TextPosition.yDirAdj`).
 */
class PdfBookBuilderLayoutTest {

    @Test
    fun `descarta la cabecera repetida de la banda superior aunque no sea la primera línea`() {
        val pages = listOf(
            page(
                0,
                line(ROMA, y = 100f),
                line("Historia de Roma — capítulo 1", y = 20f),
                line(COMERCIO, y = 116f),
            ),
            page(
                1,
                line(LEGIONES, y = 100f),
                line("Historia de Roma — capítulo 2", y = 20f),
                line(MERCADERES, y = 116f),
            ),
            page(
                2,
                line(PRINCIPADO, y = 100f),
                line("Historia de Roma — capítulo 3", y = 20f),
                line(DERECHO, y = 116f),
            ),
        )

        val paragraphs = libroDe(documento(pages)).chapters.single().paragraphs

        assertEquals(
            listOf("$ROMA $COMERCIO $LEGIONES $MERCADERES $PRINCIPADO $DERECHO"),
            paragraphs,
        )
    }

    @Test
    fun `descarta un número de página suelto en la banda inferior`() {
        val pages = listOf(
            page(0, line(ROMA, y = 100f), line(COMERCIO, y = 116f), line("- 7 -", y = 780f)),
            page(1, line(LEGIONES, y = 100f), line(MERCADERES, y = 116f), line("- 8 -", y = 780f)),
        )

        val paragraphs = libroDe(documento(pages)).chapters.single().paragraphs

        assertEquals(listOf("$ROMA $COMERCIO $LEGIONES $MERCADERES"), paragraphs)
    }

    @Test
    fun `descarta un título repetido en la banda superior`() {
        val pages = listOf(
            page(
                0,
                line("1", y = 10f),
                line("Historia de Roma", y = 30f),
                line(ROMA, y = 100f),
                line(COMERCIO, y = 116f),
            ),
            page(
                1,
                line("2", y = 10f),
                line("Historia de Roma", y = 30f),
                line(LEGIONES, y = 100f),
                line(MERCADERES, y = 116f),
            ),
            page(
                2,
                line("3", y = 10f),
                line("Historia de Roma", y = 30f),
                line(PRINCIPADO, y = 100f),
                line(DERECHO, y = 116f),
            ),
        )

        val paragraphs = libroDe(documento(pages)).chapters.single().paragraphs

        assertEquals(
            listOf("$ROMA $COMERCIO $LEGIONES $MERCADERES $PRINCIPADO $DERECHO"),
            paragraphs,
        )
    }

    @Test
    fun `une la palabra cortada por guion entre dos páginas`() {
        val pages = listOf(
            page(0, line("El caballo galo-", y = 700f)),
            page(
                1,
                line(
                    "paba por el prado mientras el jinete cantaba una canción antigua y hermosa.",
                    y = 100f,
                ),
                line(
                    "Después volvió a casa con una historia que nadie creyó jamás en la aldea.",
                    y = 116f,
                ),
            ),
        )

        val paragraphs = libroDe(documento(pages)).chapters.single().paragraphs

        assertEquals(
            listOf(
                "El caballo galopaba por el prado mientras el jinete cantaba una canción " +
                    "antigua y hermosa. Después volvió a casa con una historia que nadie creyó " +
                    "jamás en la aldea.",
            ),
            paragraphs,
        )
    }

    @Test
    fun `abre un párrafo nuevo cuando el hueco vertical supera el umbral`() {
        val pages = listOf(
            page(
                0,
                line(ROMA, y = 100f),
                line(COMERCIO, y = 112f),
                line(LEGIONES, y = 150f),
                line(MERCADERES, y = 162f),
            ),
        )

        val paragraphs = libroDe(documento(pages)).chapters.single().paragraphs

        assertEquals(listOf("$ROMA $COMERCIO", "$LEGIONES $MERCADERES"), paragraphs)
    }

    @Test
    fun `mantiene el párrafo cuando el interlineado es normal`() {
        val pages = listOf(
            page(
                0,
                line(ROMA, y = 100f),
                line(COMERCIO, y = 112f),
                line(LEGIONES, y = 124f),
                line(MERCADERES, y = 136f),
            ),
        )

        val paragraphs = libroDe(documento(pages)).chapters.single().paragraphs

        assertEquals(listOf("$ROMA $COMERCIO $LEGIONES $MERCADERES"), paragraphs)
    }

    @Test
    fun `sin posiciones conserva la heurística de texto para la cabecera repetida`() {
        val pages = listOf(
            PdfPage(
                index = 0,
                content = listOf(
                    PdfLine("Historia de Roma — capítulo 1"),
                    PdfLine(ROMA),
                ),
                height = PAGE_HEIGHT,
            ),
            PdfPage(
                index = 1,
                content = listOf(
                    PdfLine("Historia de Roma — capítulo 2"),
                    PdfLine(LEGIONES),
                ),
                height = PAGE_HEIGHT,
            ),
            PdfPage(
                index = 2,
                content = listOf(
                    PdfLine("Historia de Roma — capítulo 3"),
                    PdfLine(PRINCIPADO),
                ),
                height = PAGE_HEIGHT,
            ),
        )

        val paragraphs = libroDe(documento(pages)).chapters.single().paragraphs

        assertEquals(listOf("$ROMA $LEGIONES $PRINCIPADO"), paragraphs)
    }

    @Test
    fun `usa el interlineado de la página cuando la línea no informa su alto`() {
        val pages = listOf(
            PdfPage(
                index = 0,
                content = listOf(
                    PdfLine(ROMA, y = 100f),
                    PdfLine(COMERCIO, y = 112f),
                    PdfLine(LEGIONES, y = 124f),
                    PdfLine(MERCADERES, y = 160f),
                ),
                height = PAGE_HEIGHT,
            ),
        )

        val paragraphs = libroDe(documento(pages)).chapters.single().paragraphs

        assertEquals(listOf("$ROMA $COMERCIO $LEGIONES", "$MERCADERES"), paragraphs)
    }

    @Test
    fun `el constructor desde textos conserva la compatibilidad sin geometría`() {
        val legacy = PdfPage(index = 0, lines = listOf("Uno", "Dos"))

        assertEquals(listOf("Uno", "Dos"), legacy.lines)
        assertEquals(listOf("Uno", "Dos"), legacy.content.map { it.text })
        assertTrue(legacy.content.all { line -> line.y == null && line.height == null })
        assertNull(legacy.height)

        val positioned = PdfPage(
            index = 1,
            content = listOf(PdfLine(text = "Tres", y = 20f, height = 10f)),
            height = PAGE_HEIGHT,
        )

        assertEquals(listOf("Tres"), positioned.lines)
        assertEquals(20f, positioned.content.single().y)
        assertEquals(10f, positioned.content.single().height)
        assertEquals(PAGE_HEIGHT, positioned.height)
    }

    private fun documento(
        paginas: List<PdfPage>,
        outline: List<PdfOutlineEntry> = emptyList(),
    ) = PdfTextDocument(pages = paginas, outline = outline)

    private fun page(index: Int, vararg lines: PdfLine) =
        PdfPage(index = index, content = lines.toList(), height = PAGE_HEIGHT)

    private fun line(text: String, y: Float) = PdfLine(text = text, y = y, height = LINE_HEIGHT)

    private fun libroDe(documento: PdfTextDocument) = assertIs<PdfExtractionResult.Extracted>(
        PdfBookBuilder.build(documento),
    ).book

    private companion object {
        const val PAGE_HEIGHT = 800f
        const val LINE_HEIGHT = 10f

        const val ROMA = "Roma dominó el Mediterráneo durante siglos y transformó todas sus provincias."
        const val COMERCIO = "El comercio creció sin precedentes y las calzadas unieron el imperio entero."
        const val LEGIONES = "Las legiones cruzaron los ríos del norte con una disciplina admirable y temida."
        const val MERCADERES = "Los mercaderes trajeron especias, sedas y noticias de tierras lejanas."
        const val PRINCIPADO = "La república cayó tras las guerras civiles y Augusto instauró el principado."
        const val DERECHO = "El derecho romano se estudia todavía en las facultades de medio mundo."
    }
}
