package com.artur282.aurea.core.markdown

import kotlin.test.Test
import kotlin.test.assertEquals

/**
 * Contrato de [QuotesMarkdown]: documento determinista con el libro como
 * título, citas agrupadas por capítulo y, en cada una, tiempo `mm:ss`, frase
 * resuelta y nota. Sin frase resuelta conserva tiempo y nota; sin nota
 * conserva la cita.
 */
class QuotesMarkdownTest {

    @Test
    fun `arma el documento con libro capitulo tiempo cita y nota`() {
        val markdown = QuotesMarkdown.build(
            bookTitle = "Ficciones",
            entries = listOf(
                QuoteEntry(
                    chapterIndex = 0,
                    chapterTitle = "El Sur",
                    positionMs = 62_000,
                    quote = "Muerto, no faltarán manos piadosas.",
                    note = "Idea clave.",
                ),
            ),
        )

        assertEquals(
            buildString {
                appendLine("# Citas de Ficciones")
                appendLine()
                appendLine("## Capítulo 1 — El Sur")
                appendLine()
                appendLine("- **01:02** — «Muerto, no faltarán manos piadosas.»")
                appendLine("  _Nota: Idea clave._")
            },
            markdown,
        )
    }

    @Test
    fun `sin cita resuelta conserva tiempo y nota`() {
        val markdown = QuotesMarkdown.build(
            bookTitle = "Ficciones",
            entries = listOf(
                QuoteEntry(
                    chapterIndex = 3,
                    chapterTitle = null,
                    positionMs = 7_500,
                    quote = null,
                    note = "Retomar acá",
                ),
            ),
        )

        assertEquals(
            buildString {
                appendLine("# Citas de Ficciones")
                appendLine()
                appendLine("## Capítulo 4")
                appendLine()
                appendLine("- **00:07**")
                appendLine("  _Nota: Retomar acá_")
            },
            markdown,
        )
    }

    @Test
    fun `sin nota conserva la cita`() {
        val markdown = QuotesMarkdown.build(
            bookTitle = "Ficciones",
            entries = listOf(
                QuoteEntry(0, null, 0, quote = "Solo la cita.", note = null),
            ),
        )

        assertEquals(
            buildString {
                appendLine("# Citas de Ficciones")
                appendLine()
                appendLine("## Capítulo 1")
                appendLine()
                appendLine("- **00:00** — «Solo la cita.»")
            },
            markdown,
        )
    }

    @Test
    fun `agrupa por capitulo y ordena por tiempo`() {
        val markdown = QuotesMarkdown.build(
            bookTitle = "Ficciones",
            entries = listOf(
                QuoteEntry(1, "El Aleph", 10_000, "Segunda del capítulo dos.", null),
                QuoteEntry(0, "El Sur", 5_000, "Primera del capítulo uno.", null),
                QuoteEntry(1, "El Aleph", 2_000, "Primera del capítulo dos.", null),
            ),
        )

        assertEquals(
            buildString {
                appendLine("# Citas de Ficciones")
                appendLine()
                appendLine("## Capítulo 1 — El Sur")
                appendLine()
                appendLine("- **00:05** — «Primera del capítulo uno.»")
                appendLine()
                appendLine("## Capítulo 2 — El Aleph")
                appendLine()
                appendLine("- **00:02** — «Primera del capítulo dos.»")
                appendLine("- **00:10** — «Segunda del capítulo dos.»")
            },
            markdown,
        )
    }

    @Test
    fun `sin citas deja el titulo y un aviso`() {
        assertEquals(
            buildString {
                appendLine("# Citas de Ficciones")
                appendLine()
                appendLine("_No hay citas para exportar._")
            },
            QuotesMarkdown.build("Ficciones", emptyList()),
        )
    }

    @Test
    fun `normaliza espacios en titulo capitulo cita y nota`() {
        val markdown = QuotesMarkdown.build(
            bookTitle = "  Ficciones  ",
            entries = listOf(
                QuoteEntry(
                    chapterIndex = 0,
                    chapterTitle = "  El   Sur ",
                    positionMs = 1_000,
                    quote = "Uno\n   dos",
                    note = " a \n b ",
                ),
            ),
        )

        assertEquals(
            buildString {
                appendLine("# Citas de Ficciones")
                appendLine()
                appendLine("## Capítulo 1 — El Sur")
                appendLine()
                appendLine("- **00:01** — «Uno dos»")
                appendLine("  _Nota: a b_")
            },
            markdown,
        )
    }

    @Test
    fun `formatea el tiempo en mm ss y recorta lo negativo`() {
        val markdown = QuotesMarkdown.build(
            bookTitle = "Tiempos",
            entries = listOf(
                QuoteEntry(0, null, 3_599_999, "Casi una hora.", null),
                QuoteEntry(1, null, 60_000, "Un minuto.", null),
                QuoteEntry(2, null, -5_000, "Negativo.", null),
            ),
        )

        val lineas = markdown.lines()
        assertEquals("- **59:59** — «Casi una hora.»", lineas[4])
        assertEquals("- **01:00** — «Un minuto.»", lineas[8])
        assertEquals("- **00:00** — «Negativo.»", lineas[12])
    }

    @Test
    fun `un libro sin titulo usa el de reserva`() {
        assertEquals(
            buildString {
                appendLine("# Citas de Libro sin título")
                appendLine()
                appendLine("_No hay citas para exportar._")
            },
            QuotesMarkdown.build("   ", emptyList()),
        )
    }
}
