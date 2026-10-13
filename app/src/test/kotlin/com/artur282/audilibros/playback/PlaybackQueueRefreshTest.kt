package com.artur282.audilibros.playback

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Decisiones puras del refresco de la cola mientras el reproductor está
 * abierto: qué cambio de trabajos invalida la cola y dónde seguir sonando
 * cuando llega un capítulo recién convertido.
 */
class PlaybackQueueRefreshTest {

    private val initial = queueOf(
        chapter(0, "audio/0.ogg"),
        chapter(1, "audio/1.ogg"),
    )

    private val withNewChapter = queueOf(
        chapter(0, "audio/0.ogg"),
        chapter(1, "audio/1.ogg"),
        chapter(2, "audio/2.ogg"),
    )

    @Test
    fun `la misma cola no se refresca`() {
        val rebuilt = queueOf(
            chapter(0, "audio/0.ogg"),
            chapter(1, "audio/1.ogg"),
        )

        assertTrue(initial.hasSameChaptersAs(rebuilt))
    }

    @Test
    fun `un capitulo done nuevo invalida la cola`() {
        assertFalse(initial.hasSameChaptersAs(withNewChapter))
    }

    @Test
    fun `refrescar conserva el capitulo y la posicion actuales`() {
        val plan = PlaybackQueueRefresh.plan(
            updated = withNewChapter,
            currentChapterIndex = 1,
            currentPositionMs = 42_000,
            wasPlaying = true,
            hadMedia = true,
        )

        assertEquals(1, plan.startIndex)
        assertEquals(42_000L, plan.startPositionMs)
        assertTrue("Estaba sonando y debe seguir sonando", plan.playWhenReady)
    }

    @Test
    fun `si el capitulo actual desaparece arranca donde diga la cola nueva`() {
        val plan = PlaybackQueueRefresh.plan(
            updated = queueOf(chapter(3, "audio/3.ogg")),
            currentChapterIndex = 1,
            currentPositionMs = 42_000,
            wasPlaying = false,
            hadMedia = true,
        )

        assertEquals(0, plan.startIndex)
        assertEquals(0L, plan.startPositionMs)
        assertFalse("Estaba en pausa y el refresco no debe arrancar solo", plan.playWhenReady)
    }

    @Test
    fun `un libro sin media que estrena cola arranca la reproduccion`() {
        val plan = PlaybackQueueRefresh.plan(
            updated = initial,
            currentChapterIndex = null,
            currentPositionMs = 0,
            wasPlaying = false,
            hadMedia = false,
        )

        assertEquals(0, plan.startIndex)
        assertTrue("El usuario abrió el reproductor y ya hay capítulos", plan.playWhenReady)
    }

    private fun queueOf(vararg chapters: QueuedChapter) = PlaybackQueue(
        bookId = BOOK_ID,
        chapters = chapters.toList(),
        startIndex = 0,
        startPositionMs = 0,
    )

    private fun chapter(index: Int, audioPath: String) = QueuedChapter(
        bookId = BOOK_ID,
        chapterIndex = index,
        title = "Capítulo ${index + 1}",
        audioPath = audioPath,
        sidecarPath = audioPath.replace(".ogg", ".json"),
    )

    private companion object {
        const val BOOK_ID = "libro"
    }
}
