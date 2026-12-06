package com.artur282.aurea.player

import com.artur282.aurea.core.model.SidecarUtterance
import com.artur282.aurea.core.readalong.ReadAlongParagraph
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * Contrato de [finDeFraseActiva]: el final que programa la opción «Fin de
 * frase» es el `endMs` de la frase que el read-along resalta, y `null` sin
 * frase activa, sin sidecar o sin tiempos conocidos (la hoja la deshabilita).
 */
class SuenoPorFraseTest {

    @Test
    fun `devuelve el fin de la frase activa`() {
        val paragraphs = listOf(
            paragraph(
                utterance(0, startMs = 0, endMs = 1_500),
                utterance(1, startMs = 1_500, endMs = 4_000),
            ),
            paragraph(
                utterance(2, startMs = 4_500, endMs = 9_000),
                utterance(3, startMs = 9_000, endMs = 12_500),
            ),
        )

        assertEquals(12_500L, finDeFraseActiva(paragraphs, activeIndex = 3))
        assertEquals(4_000L, finDeFraseActiva(paragraphs, activeIndex = 1))
    }

    @Test
    fun `sin frase activa no hay fin`() {
        val paragraphs = listOf(
            paragraph(utterance(0, startMs = 0, endMs = 1_500)),
        )

        assertNull(finDeFraseActiva(paragraphs, activeIndex = null))
    }

    @Test
    fun `sin sidecar no hay fin`() {
        assertNull(finDeFraseActiva(emptyList(), activeIndex = 0))
    }

    @Test
    fun `un indice que no esta en el sidecar no tiene fin`() {
        val paragraphs = listOf(
            paragraph(utterance(0, startMs = 0, endMs = 1_500)),
        )

        assertNull(finDeFraseActiva(paragraphs, activeIndex = 7))
    }

    @Test
    fun `un sidecar sin tiempos conocidos no tiene fin`() {
        val paragraphs = listOf(
            paragraph(utterance(0, startMs = 0, endMs = 0)),
        )

        assertNull(finDeFraseActiva(paragraphs, activeIndex = 0))
    }

    private fun paragraph(vararg utterances: SidecarUtterance) = ReadAlongParagraph(
        index = utterances.first().paragraphIndex,
        utterances = utterances.toList(),
    )

    private fun utterance(index: Int, startMs: Long, endMs: Long) = SidecarUtterance(
        index = index,
        paragraphIndex = index / 2,
        startMs = startMs,
        endMs = endMs,
        text = "Frase $index",
        charStart = 0,
        charEnd = 10,
    )
}
