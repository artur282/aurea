package com.artur282.aurea.player

import com.artur282.aurea.core.model.SidecarUtterance
import com.artur282.aurea.core.readalong.ReadAlongParagraph
import com.artur282.aurea.data.BookmarkEntity
import com.artur282.aurea.data.JobState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * Contrato de la exportación de citas: cada marcador sale con su capítulo, su
 * tiempo y su nota; la frase se resuelve con el índice del capítulo activo por
 * `sentenceIndex` o, si no está, por posición, y los capítulos sin sidecar
 * cargado viajan sin cita en vez de inventarla.
 */
class CitasExportTest {

    @Test
    fun `resuelve la cita por sentenceIndex en el capitulo activo`() {
        val citas = citasParaExportar(
            marcadores = listOf(marcador(sentenceIndex = 1, positionMs = 1_000)),
            chapters = chapters(),
            activeChapterIndex = ACTIVE,
            paragraphs = paragraphs(),
        )

        assertEquals("Segunda frase", citas.single().quote)
        assertEquals("El Sur", citas.single().chapterTitle)
        assertEquals(ACTIVE, citas.single().chapterIndex)
        assertEquals(1_000L, citas.single().positionMs)
        assertEquals("Nota del marcador", citas.single().note)
    }

    @Test
    fun `cae a la posicion cuando el sentenceIndex no esta en el indice`() {
        val citas = citasParaExportar(
            marcadores = listOf(marcador(sentenceIndex = 99, positionMs = 3_500)),
            chapters = chapters(),
            activeChapterIndex = ACTIVE,
            paragraphs = paragraphs(),
        )

        assertEquals("Segunda frase", citas.single().quote)
    }

    @Test
    fun `no inventa citas de otros capitulos`() {
        val citas = citasParaExportar(
            marcadores = listOf(
                marcador(chapterIndex = ACTIVE + 1, sentenceIndex = 0, positionMs = 0),
            ),
            chapters = chapters(),
            activeChapterIndex = ACTIVE,
            paragraphs = paragraphs(),
        )

        assertNull(citas.single().quote)
        assertEquals("Nota del marcador", citas.single().note)
        assertEquals(0L, citas.single().positionMs)
    }

    @Test
    fun `un capitulo sin titulo propio no repite el rotulo por defecto`() {
        val chapters = listOf(
            ChapterItem(ACTIVE, "Capítulo ${ACTIVE + 1}", JobState.DONE, 100, 60_000),
        )

        val citas = citasParaExportar(
            marcadores = listOf(marcador(sentenceIndex = 0, positionMs = 0)),
            chapters = chapters,
            activeChapterIndex = ACTIVE,
            paragraphs = paragraphs(),
        )

        assertNull(citas.single().chapterTitle)
    }

    @Test
    fun `propone un nombre de archivo sin caracteres invalidos`() {
        assertEquals("Citas - Ficciones.md", nombreArchivoDeCitas("Ficciones"))
        assertEquals("Citas - libro.md", nombreArchivoDeCitas(null))
        assertEquals("Citas - libro.md", nombreArchivoDeCitas("   "))
        assertEquals("Citas - a-b-c.md", nombreArchivoDeCitas(" a/b:c "))
    }

    private fun marcador(
        chapterIndex: Int = ACTIVE,
        sentenceIndex: Int,
        positionMs: Long,
    ) = BookmarkEntity(
        id = 1,
        bookId = BOOK_ID,
        chapterIndex = chapterIndex,
        sentenceIndex = sentenceIndex,
        positionMs = positionMs,
        note = "Nota del marcador",
        createdAt = 0,
    )

    private fun chapters() = listOf(
        ChapterItem(ACTIVE, "El Sur", JobState.DONE, 100, 60_000),
    )

    private fun paragraphs() = listOf(
        ReadAlongParagraph(
            index = 0,
            utterances = listOf(
                frase(0, startMs = 0, endMs = 2_000, texto = "Primera frase"),
                frase(1, startMs = 3_000, endMs = 5_000, texto = "Segunda frase"),
            ),
        ),
    )

    private fun frase(index: Int, startMs: Long, endMs: Long, texto: String) =
        SidecarUtterance(
            index = index,
            paragraphIndex = 0,
            startMs = startMs,
            endMs = endMs,
            text = texto,
            charStart = 0,
            charEnd = texto.length,
        )

    private companion object {
        const val ACTIVE = 3
        const val BOOK_ID = "libro-citas-test"
    }
}
