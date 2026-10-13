package com.artur282.audilibros.core.text

import com.artur282.audilibros.core.model.ExtractedBook
import com.artur282.audilibros.core.model.ExtractedChapter
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * Tests del segmentador de libros: capítulos y párrafos a frases con su hueco
 * exacto en el texto del capítulo. El contrato clave es que
 * `chapter.text.substring(charStart, charEnd) == utterance.text`, porque el
 * lector reconstruye el párrafo a partir de esos offsets.
 */
class BookSegmenterTest {

    @Test
    fun `un libro de dos capitulos produce utterances en orden`() {
        val libro = ExtractedBook(
            title = "Libro",
            author = null,
            language = "es",
            chapters = listOf(
                ExtractedChapter(index = 0, title = "Uno", paragraphs = listOf("Hola. Adiós.", "Tercera.")),
                ExtractedChapter(index = 1, title = "Dos", paragraphs = listOf("Cuarta. Quinta.", "Sexta.")),
            ),
        )

        val utterances = BookSegmenter.segment(libro)

        assertEquals(listOf(0, 0, 0, 1, 1, 1), utterances.map { it.chapterIndex })
        assertEquals(listOf(0, 0, 1, 0, 0, 1), utterances.map { it.paragraphIndex })
        assertEquals(
            listOf("Hola.", "Adiós.", "Tercera.", "Cuarta.", "Quinta.", "Sexta."),
            utterances.map { it.text },
        )
    }

    @Test
    fun `los offsets apuntan al texto del capitulo`() {
        val capitulo = ExtractedChapter(index = 3, title = null, paragraphs = listOf("Hola.", "Adiós."))

        val utterances = BookSegmenter.segment(capitulo)

        assertEquals(2, utterances.size)
        assertEquals(3, utterances[0].chapterIndex)
        utterances.forEach { assertEquals(it.text, capitulo.text.substring(it.charStart, it.charEnd)) }
        assertEquals("Hola.".length + "\n\n".length, utterances[1].charStart)
        assertEquals(capitulo.text.length, utterances[1].charEnd)
    }

    @Test
    fun `parrafos sin alfanumericos no producen frases`() {
        val capitulo = ExtractedChapter(index = 0, title = null, paragraphs = listOf("***", "", "   ", "...", "!"))

        assertTrue(BookSegmenter.segment(capitulo).isEmpty())
    }

    @Test
    fun `nunca produce utterances vacias`() {
        val capitulo = ExtractedChapter(index = 0, title = null, paragraphs = listOf("Uno.", "   ", "!", "Dos. Tres."))

        val utterances = BookSegmenter.segment(capitulo)

        assertEquals(listOf("Uno.", "Dos.", "Tres."), utterances.map { it.text })
        assertTrue(utterances.all { it.text.isNotBlank() })
    }

    @Test
    fun `los offsets cuentan los separadores de los parrafos omitidos`() {
        val capitulo = ExtractedChapter(index = 0, title = null, paragraphs = listOf("Uno.", "***", "Dos."))

        val utterances = BookSegmenter.segment(capitulo)

        assertEquals(2, utterances.size)
        assertEquals(listOf(0, 2), utterances.map { it.paragraphIndex })
        assertEquals("Uno.\n\n***\n\n".length, utterances[1].charStart)
        assertEquals("Dos.", utterances[1].text)
        assertEquals(utterances[1].text, capitulo.text.substring(utterances[1].charStart, utterances[1].charEnd))
    }

    @Test
    fun `un capitulo sin parrafos no produce frases`() {
        assertTrue(BookSegmenter.segment(ExtractedChapter(index = 0, title = null, paragraphs = emptyList())).isEmpty())
    }
}
