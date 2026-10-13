package com.artur282.audilibros.core.model

import kotlin.test.Test
import kotlin.test.assertEquals

/**
 * Tests del modelo extraído. Todavía no hay EPUB/PDF reales (tareas 4-10); aquí
 * se fija el contrato que consumirán el segmentador y los lectores.
 */
class ExtractedBookTest {

    @Test
    fun `text une los parrafos con linea en blanco`() {
        val capitulo = ExtractedChapter(index = 0, title = null, paragraphs = listOf("Uno.", "Dos."))

        assertEquals("Uno.\n\nDos.", capitulo.text)
    }

    @Test
    fun `los offsets de la utterance cuadran con el text del capitulo`() {
        val capitulo = ExtractedChapter(
            index = 2,
            title = "Capítulo",
            paragraphs = listOf("Hola.", "Adiós."),
        )
        val texto = "Adiós."
        val utterance = Utterance(
            text = texto,
            chapterIndex = 2,
            paragraphIndex = 1,
            charStart = capitulo.text.indexOf(texto),
            charEnd = capitulo.text.indexOf(texto) + texto.length,
        )

        assertEquals(1, utterance.paragraphIndex)
        assertEquals("Hola.\n\n".length, utterance.charStart)
        assertEquals(texto, capitulo.text.substring(utterance.charStart, utterance.charEnd))
    }

    @Test
    fun `capitulo sin parrafos tiene text vacio`() {
        val capitulo = ExtractedChapter(index = 0, title = "Vacío", paragraphs = emptyList())

        assertEquals("", capitulo.text)
    }

    @Test
    fun `libro guarda los metadatos y sus capitulos`() {
        val capitulos = listOf(
            ExtractedChapter(index = 0, title = "Uno", paragraphs = listOf("A.")),
            ExtractedChapter(index = 1, title = null, paragraphs = listOf("B.")),
        )

        val libro = ExtractedBook(
            title = "El libro",
            author = "Autora",
            language = "es",
            chapters = capitulos,
        )

        assertEquals("El libro", libro.title)
        assertEquals("Autora", libro.author)
        assertEquals("es", libro.language)
        assertEquals(2, libro.chapters.size)
        assertEquals(1, libro.chapters[1].index)
    }
}
