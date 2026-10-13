package com.artur282.audilibros.playback

import com.artur282.audilibros.core.model.ChapterSidecar
import com.artur282.audilibros.core.model.SidecarUtterance
import com.artur282.audilibros.data.FakeProgressDao
import com.artur282.audilibros.data.ProgressEntity
import com.artur282.audilibros.data.ProgressRepository
import java.io.File
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

/**
 * Contrato de [PlaybackProgressWriter]: traduce la posición del reproductor a
 * la fila de `progress` (capítulo, frase del sidecar, milisegundos) y respeta
 * el intervalo de [ProgressTracker.SAVE_INTERVAL_MS] salvo en los guardados
 * forzados de pausa/cambio de capítulo.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class PlaybackProgressWriterTest {

    @get:Rule
    val temporaryFolder = TemporaryFolder()

    private var now = 1_000L

    @Test
    fun `saveNow guarda la posicion y la frase que resuelve el sidecar`() = runTest {
        val dao = FakeProgressDao()
        val writer = escritor(ProgressRepository(dao) { now })
        val sidecar = sidecarEnDisco()

        writer.saveNow(BOOK_ID, chapterIndex = 2, sidecarPath = sidecar.absolutePath, positionMs = 1_200)

        assertEquals(
            ProgressEntity(BOOK_ID, chapterIndex = 2, sentenceIndex = 1, positionMs = 1_200, updatedAt = now),
            dao.find(BOOK_ID),
        )
    }

    @Test
    fun `saveNow sin sidecar guarda la primera frase`() = runTest {
        val dao = FakeProgressDao()
        val writer = escritor(ProgressRepository(dao) { now })

        writer.saveNow(BOOK_ID, chapterIndex = 0, sidecarPath = null, positionMs = 800)

        assertEquals(
            ProgressEntity(BOOK_ID, chapterIndex = 0, sentenceIndex = 0, positionMs = 800, updatedAt = now),
            dao.find(BOOK_ID),
        )
    }

    @Test
    fun `saveNow con un sidecar corrupto guarda la primera frase`() = runTest {
        val dao = FakeProgressDao()
        val writer = escritor(ProgressRepository(dao) { now })
        val corrupto = temporaryFolder.newFile("roto.json").apply { writeText("{no json") }

        writer.saveNow(BOOK_ID, chapterIndex = 0, sidecarPath = corrupto.absolutePath, positionMs = 800)

        assertEquals(0, dao.find(BOOK_ID)?.sentenceIndex)
    }

    @Test
    fun `record guarda como mucho una vez cada cinco segundos`() = runTest {
        val dao = FakeProgressDao()
        val writer = escritor(ProgressRepository(dao) { now })

        now = 1_000
        writer.record(BOOK_ID, chapterIndex = 0, sidecarPath = null, positionMs = 100)
        advanceUntilIdle()
        assertEquals(100L, dao.find(BOOK_ID)?.positionMs)

        now = 4_000
        writer.record(BOOK_ID, chapterIndex = 0, sidecarPath = null, positionMs = 200)
        advanceUntilIdle()
        assertEquals(100L, dao.find(BOOK_ID)?.positionMs)

        now = 6_000
        writer.record(BOOK_ID, chapterIndex = 0, sidecarPath = null, positionMs = 300)
        advanceUntilIdle()
        assertEquals(300L, dao.find(BOOK_ID)?.positionMs)
    }

    @Test
    fun `record actualiza la frase cuando pasa el intervalo`() = runTest {
        val dao = FakeProgressDao()
        val writer = escritor(ProgressRepository(dao) { now })
        val sidecar = sidecarEnDisco()

        now = 1_000
        writer.record(BOOK_ID, chapterIndex = 0, sidecarPath = sidecar.absolutePath, positionMs = 100)
        advanceUntilIdle()
        assertEquals(0, dao.find(BOOK_ID)?.sentenceIndex)

        now = 6_500
        writer.record(BOOK_ID, chapterIndex = 0, sidecarPath = sidecar.absolutePath, positionMs = 1_200)
        advanceUntilIdle()
        assertEquals(1, dao.find(BOOK_ID)?.sentenceIndex)
        assertEquals(1_200L, dao.find(BOOK_ID)?.positionMs)
    }

    @Test
    fun `saveNow con completed marca el libro terminado`() = runTest {
        val dao = FakeProgressDao()
        val writer = escritor(ProgressRepository(dao) { now })

        writer.saveNow(
            BOOK_ID,
            chapterIndex = 2,
            sidecarPath = null,
            positionMs = 4_500,
            completed = true,
        )

        assertEquals(true, dao.find(BOOK_ID)?.completed)
    }

    @Test
    fun `un record encolado no pisa el saveNow posterior`() = runTest {
        val dao = FakeProgressDao()
        val writer = escritor(ProgressRepository(dao) { now }, StandardTestDispatcher(testScheduler))

        now = 1_000
        writer.record(BOOK_ID, chapterIndex = 0, sidecarPath = null, positionMs = 100)
        writer.saveNow(BOOK_ID, chapterIndex = 0, sidecarPath = null, positionMs = 300)
        advanceUntilIdle()

        assertEquals(300L, dao.find(BOOK_ID)?.positionMs)
    }

    private fun TestScope.escritor(
        progress: ProgressRepository,
        dispatcher: CoroutineDispatcher = UnconfinedTestDispatcher(testScheduler),
    ) = PlaybackProgressWriter(
        progress = progress,
        scope = this,
        dispatcher = dispatcher,
        clock = { now },
    )

    private fun sidecarEnDisco(): File =
        temporaryFolder.newFile("capitulo.json").apply { writeText(sidecar().toJson()) }

    private fun sidecar() = ChapterSidecar(
        chapter = 0,
        durationMs = 5_000,
        voice = "voz",
        utterances = listOf(
            frase(0, 0, 500),
            frase(1, 1_000, 1_500),
        ),
    )

    private fun frase(index: Int, startMs: Long, endMs: Long) = SidecarUtterance(
        index = index,
        paragraphIndex = 0,
        startMs = startMs,
        endMs = endMs,
        text = "frase $index",
        charStart = index * 10,
        charEnd = index * 10 + 9,
    )

    private companion object {
        const val BOOK_ID = "libro"
    }
}
