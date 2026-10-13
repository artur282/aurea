package com.artur282.audilibros.core.readalong

import com.artur282.audilibros.core.model.ChapterSidecar
import com.artur282.audilibros.core.model.SidecarUtterance
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * Tests del índice de read-along: búsqueda binaria por `startMs`, bordes y
 * agrupación en párrafos. Los datos de entrada vienen validados por
 * [ReadAlongIndex.of], que rechaza los sidecar desordenados.
 */
class ReadAlongIndexTest {

    @Test
    fun `lista vacia no permite buscar y no tiene parrafos`() {
        val index = indexOf()

        assertEquals(0, index.size)
        assertNull(index.activeIndexAt(0))
        assertTrue(index.paragraphs().isEmpty())
        assertFailsWith<NoSuchElementException> { index.utteranceAt(0) }
    }

    @Test
    fun `posicion antes de la primera frase se limita a la primera`() {
        val index = indexOf(
            utterance(0, 0, 1000, 2000),
            utterance(1, 0, 2000, 3000),
        )

        assertEquals(0, index.utteranceAt(0))
        assertEquals(0, index.utteranceAt(999))
        assertNull(index.activeIndexAt(0))
        assertNull(index.activeIndexAt(999))
    }

    @Test
    fun `posicion exactamente en startMs devuelve esa frase`() {
        val index = indexOf(
            utterance(0, 0, 0, 1000),
            utterance(1, 0, 1500, 2500),
        )

        assertEquals(0, index.utteranceAt(0))
        assertEquals(1, index.utteranceAt(1500))
        assertEquals(1, index.activeIndexAt(1500))
    }

    @Test
    fun `posicion en un hueco resuelve a la frase anterior`() {
        val index = indexOf(
            utterance(0, 0, 0, 2000),
            utterance(1, 0, 5000, 6000),
        )

        assertEquals(0, index.utteranceAt(2000))
        assertEquals(0, index.utteranceAt(4999))
        assertEquals(0, index.activeIndexAt(2500))
    }

    @Test
    fun `posicion final o posterior devuelve la ultima frase`() {
        val index = indexOf(
            utterance(0, 0, 0, 2000),
            utterance(1, 1, 3000, 4000),
        )

        assertEquals(1, index.utteranceAt(4000))
        assertEquals(1, index.utteranceAt(99999))
        assertEquals(1, index.activeIndexAt(4000))
        assertEquals(1, index.activeIndexAt(99999))
    }

    @Test
    fun `startOf y endOf devuelven los milisegundos de la frase`() {
        val index = indexOf(
            utterance(0, 0, 10, 20),
            utterance(1, 0, 30, 40),
        )

        assertEquals(10, index.startOf(0))
        assertEquals(20, index.endOf(0))
        assertEquals(30, index.startOf(1))
        assertEquals(40, index.endOf(1))
    }

    @Test
    fun `startOf y endOf fuera de rango fallan`() {
        val index = indexOf(utterance(0, 0, 0, 1))

        assertFailsWith<IndexOutOfBoundsException> { index.startOf(1) }
        assertFailsWith<IndexOutOfBoundsException> { index.endOf(-1) }
    }

    @Test
    fun `agrupa en parrafos las rachas consecutivas de para`() {
        val index = indexOf(
            utterance(0, 0, 0, 10),
            utterance(1, 0, 10, 20),
            utterance(2, 1, 20, 30),
            utterance(3, 2, 30, 40),
            utterance(4, 2, 40, 50),
        )

        val parrafos = index.paragraphs()

        assertEquals(listOf(0, 1, 2), parrafos.map { it.index })
        assertEquals(listOf(2, 1, 2), parrafos.map { it.utterances.size })
        assertEquals(listOf(0, 1, 2, 3, 4), parrafos.flatMap { it.utterances }.map { it.index })
    }

    @Test
    fun `para repetido no consecutivo forma parrafos separados`() {
        val index = indexOf(
            utterance(0, 0, 0, 10),
            utterance(1, 1, 10, 20),
            utterance(2, 0, 20, 30),
        )

        assertEquals(listOf(0, 1, 0), index.paragraphs().map { it.index })
    }

    @Test
    fun `rechaza startMs que retrocede`() {
        val error = assertFailsWith<IllegalArgumentException> {
            indexOf(
                utterance(0, 0, 1000, 2000),
                utterance(1, 0, 500, 900),
            )
        }

        assertTrue(error.message.orEmpty().contains("startMs"), "mensaje: ${error.message}")
    }

    @Test
    fun `rechaza indice i que no cuadra con su posicion`() {
        assertFailsWith<IllegalArgumentException> {
            indexOf(utterance(4, 0, 0, 10))
        }
    }

    @Test
    fun `rechaza endMs anterior a startMs`() {
        assertFailsWith<IllegalArgumentException> {
            indexOf(utterance(0, 0, 1000, 900))
        }
    }

    @Test
    fun `busca por biseccion en listas grandes`() {
        val utterances = (0 until 1000).map {
            utterance(it, it / 10, it * 250L, it * 250L + 200)
        }
        val index = indexOf(*utterances.toTypedArray())

        listOf(0L, 249L, 250L, 124_999L, 249_750L, 750_000L, 999_999L).forEach { position ->
            val esperado = minOf(999L, position / 250L).toInt()
            assertEquals(esperado, index.utteranceAt(position), "posición $position")
        }
    }

    private fun utterance(
        index: Int,
        para: Int,
        startMs: Long,
        endMs: Long,
        text: String = "frase $index",
    ) = SidecarUtterance(index, para, startMs, endMs, text, charStart = index * 10, charEnd = index * 10 + 5)

    private fun indexOf(vararg utterances: SidecarUtterance): ReadAlongIndex {
        val list = utterances.toList()
        return ReadAlongIndex.of(
            ChapterSidecar(
                chapter = 0,
                durationMs = list.lastOrNull()?.endMs ?: 0,
                voice = "voz",
                utterances = list,
            ),
        )
    }
}
