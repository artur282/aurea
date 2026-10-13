package com.artur282.audilibros.playback

import com.artur282.audilibros.data.ChapterEntity
import com.artur282.audilibros.data.ConversionJobEntity
import com.artur282.audilibros.data.JobState
import com.artur282.audilibros.data.ProgressEntity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Contrato de [PlaybackQueue.of]: la cola la forman sólo los capítulos `DONE`
 * con audio y sidecar publicados, en orden de lectura, y el punto de arranque
 * sale del progreso guardado cuando su capítulo sigue en la cola.
 */
class PlaybackQueueTest {

    private val trabajos = listOf(
        trabajo(0, JobState.DONE, "audio/0.ogg", "audio/0.json"),
        trabajo(1, JobState.RUNNING, "audio/1.ogg", "audio/1.json"),
        trabajo(2, JobState.DONE, "audio/2.ogg", "audio/2.json"),
        trabajo(3, JobState.DONE),
        trabajo(4, JobState.PENDING),
        trabajo(5, JobState.FAILED),
    )

    private val capitulos = listOf(
        ChapterEntity(BOOK_ID, 0, "Uno", 100),
        ChapterEntity(BOOK_ID, 1, "Dos", 100),
        ChapterEntity(BOOK_ID, 2, null, 100),
    )

    @Test
    fun `solo entran los capitulos done con audio y sidecar en orden`() {
        val cola = PlaybackQueue.of(BOOK_ID, trabajos, capitulos, progress = null)

        assertEquals(
            listOf(
                QueuedChapter(BOOK_ID, 0, "Uno", "audio/0.ogg", "audio/0.json"),
                QueuedChapter(BOOK_ID, 2, "Capítulo 3", "audio/2.ogg", "audio/2.json"),
            ),
            cola.chapters,
        )
    }

    @Test
    fun `sin progreso arranca en el primer capitulo de la cola`() {
        val cola = PlaybackQueue.of(BOOK_ID, trabajos, capitulos, progress = null)

        assertEquals(0, cola.startIndex)
        assertEquals(0L, cola.startPositionMs)
    }

    @Test
    fun `el progreso elige el capitulo y la posicion de reanudacion`() {
        val cola = PlaybackQueue.of(
            BOOK_ID,
            trabajos,
            capitulos,
            progress = progreso(chapterIndex = 2, positionMs = 42_000),
        )

        assertEquals(1, cola.startIndex)
        assertEquals(42_000L, cola.startPositionMs)
    }

    @Test
    fun `un progreso en capitulo no encolado ignora su posicion`() {
        val cola = PlaybackQueue.of(
            BOOK_ID,
            trabajos,
            capitulos,
            progress = progreso(chapterIndex = 1, positionMs = 9_000),
        )

        assertEquals(0, cola.startIndex)
        assertEquals(0L, cola.startPositionMs)
    }

    @Test
    fun `una posicion negativa se recorta a cero`() {
        val cola = PlaybackQueue.of(
            BOOK_ID,
            trabajos,
            capitulos,
            progress = progreso(chapterIndex = 0, positionMs = -500),
        )

        assertEquals(0, cola.startIndex)
        assertEquals(0L, cola.startPositionMs)
    }

    @Test
    fun `un libro sin capitulos done da una cola vacia`() {
        val cola = PlaybackQueue.of(
            BOOK_ID,
            listOf(trabajo(0, JobState.PENDING), trabajo(1, JobState.RUNNING)),
            capitulos,
            progress = null,
        )

        assertTrue(cola.isEmpty)
        assertEquals(0, cola.startIndex)
        assertEquals(0L, cola.startPositionMs)
    }

    @Test
    fun `un capitulo sin titulo cae al numero de capitulo`() {
        val cola = PlaybackQueue.of(BOOK_ID, trabajos, emptyList(), progress = null)

        assertFalse(cola.isEmpty)
        assertEquals("Capítulo 1", cola.chapters[0].title)
        assertEquals("Capítulo 3", cola.chapters[1].title)
    }

    @Test
    fun `el builder y la cola construyen lo mismo`() {
        assertEquals(
            PlaybackQueue.of(BOOK_ID, trabajos, capitulos, progress = null),
            PlaybackQueueBuilder.of(BOOK_ID, trabajos, capitulos, progress = null),
        )
    }

    private fun trabajo(
        index: Int,
        state: JobState,
        audioPath: String? = null,
        sidecarPath: String? = null,
    ) = ConversionJobEntity(
        bookId = BOOK_ID,
        chapterIndex = index,
        state = state,
        audioPath = audioPath,
        sidecarPath = sidecarPath,
        updatedAt = index.toLong(),
    )

    private fun progreso(chapterIndex: Int, positionMs: Long) = ProgressEntity(
        bookId = BOOK_ID,
        chapterIndex = chapterIndex,
        sentenceIndex = 0,
        positionMs = positionMs,
        updatedAt = 1L,
    )

    private companion object {
        const val BOOK_ID = "libro"
    }
}
