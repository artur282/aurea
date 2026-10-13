package com.artur282.audilibros.playback

import com.artur282.audilibros.data.FakeListeningSessionDao
import com.artur282.audilibros.data.ListeningSessionEntity
import com.artur282.audilibros.data.ListeningSessionRepository
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Contrato de [ListeningSessionRecorder]: abre una fila al empezar a sonar,
 * sólo suma tiempo mientras suena (la pausa no cuenta) y la cierra con el
 * total escuchado al parar o al cambiar de libro.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class ListeningSessionRecorderTest {

    private var now = 1_000L

    @Test
    fun `abre la sesion al sonar y la cierra con lo escuchado`() = runTest {
        val dao = FakeListeningSessionDao()
        val recorder = recorder(dao)

        recorder.onPlaybackStarted(BOOK_ID)
        advanceUntilIdle()
        assertEquals(
            ListeningSessionEntity(id = 1, bookId = BOOK_ID, startedAt = 1_000),
            dao.sessions.single(),
        )

        now = 4_000
        recorder.onPlaybackPaused()
        now = 6_000
        recorder.onPlaybackStarted(BOOK_ID)
        now = 7_000
        recorder.onPlaybackStopped()
        advanceUntilIdle()

        assertEquals(ListeningSessionEntity(1, BOOK_ID, 1_000, 7_000, 4_000), dao.sessions.single())
    }

    @Test
    fun `la pausa no suma tiempo escuchado`() = runTest {
        val dao = FakeListeningSessionDao()
        val recorder = recorder(dao)

        recorder.onPlaybackStarted(BOOK_ID)
        now = 2_000
        recorder.onPlaybackPaused()
        now = 9_000
        recorder.onPlaybackStopped()
        advanceUntilIdle()

        val sesion = dao.sessions.single()
        assertEquals(1_000L, sesion.listenedMs)
        assertEquals(9_000L, sesion.endedAt)
    }

    @Test
    fun `cambiar de libro cierra la sesion anterior y abre la nueva`() = runTest {
        val dao = FakeListeningSessionDao()
        val recorder = recorder(dao)

        recorder.onPlaybackStarted("libro-a")
        now = 3_000
        recorder.onPlaybackStarted("libro-b")
        advanceUntilIdle()

        val anterior = dao.sessions.first { it.bookId == "libro-a" }
        assertEquals(3_000L, anterior.endedAt)
        assertEquals(2_000L, anterior.listenedMs)
        val nueva = dao.sessions.first { it.bookId == "libro-b" }
        assertNull(nueva.endedAt)
    }

    @Test
    fun `sin reproduccion no crea sesiones`() = runTest {
        val dao = FakeListeningSessionDao()
        val recorder = recorder(dao)

        recorder.onPlaybackPaused()
        recorder.onPlaybackStopped()
        advanceUntilIdle()

        assertTrue(dao.sessions.isEmpty())
    }

    @Test
    fun `stopNow cierra la sesion sin depender del scope`() = runTest {
        val dao = FakeListeningSessionDao()
        val recorder = recorder(dao)

        recorder.onPlaybackStarted(BOOK_ID)
        now = 5_000

        recorder.stopNow()

        assertEquals(4_000L, dao.sessions.single().listenedMs)
        assertEquals(5_000L, dao.sessions.single().endedAt)
    }

    @Test
    fun `stopNow antes de que aterrice el alta cierra la sesion sin id cero`() = runTest {
        val dao = FakeListeningSessionDao()
        val recorder = ListeningSessionRecorder(
            sessions = ListeningSessionRepository(dao) { now },
            scope = this,
            dispatcher = StandardTestDispatcher(testScheduler),
            clock = { now },
        )

        recorder.onPlaybackStarted(BOOK_ID)
        now = 5_000

        recorder.stopNow()
        advanceUntilIdle()

        val sesion = dao.sessions.single()
        assertEquals(1L, sesion.id)
        assertEquals(4_000L, sesion.listenedMs)
        assertEquals(5_000L, sesion.endedAt)
    }

    private fun TestScope.recorder(dao: FakeListeningSessionDao) = ListeningSessionRecorder(
        sessions = ListeningSessionRepository(dao) { now },
        scope = this,
        dispatcher = UnconfinedTestDispatcher(testScheduler),
        clock = { now },
    )

    private companion object {
        const val BOOK_ID = "libro-sesiones"
    }
}
