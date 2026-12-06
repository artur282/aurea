package com.artur282.aurea.conversion

import com.artur282.aurea.data.ConversionJobEntity
import com.artur282.aurea.data.ConversionJobRepository
import com.artur282.aurea.data.FakeConversionJobDao
import com.artur282.aurea.data.JobState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * Contrato de [ConversionQueue.retryEvicted]: un capítulo liberado por la caché
 * vuelve a `PENDING` y se encola; un `DONE` conserva su audio, un `PENDING` no
 * se duplica y un libro con sólo `EVICTED` no se reencola por accidente.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class ConversionQueueEvictedTest {

    private val dao = FakeConversionJobDao()
    private val repository = ConversionJobRepository(dao) { INSTANT }
    private val scheduler = RecordingScheduler()
    private val queue = ConversionQueue(repository, scheduler, CoroutineScope(Job()))

    @Test
    fun `retryEvicted devuelve los liberados a pendiente y los encola`() = runTest {
        dao.seed(listOf(evictado("libro", 0)))

        val encolado = queue.retryEvicted("libro")

        assertEquals("book-libro-ch-0", encolado)
        val job = dao.find("libro", 0)!!
        assertEquals(JobState.PENDING, job.state)
        assertEquals(0, job.progress)
        assertNull(job.audioPath)
        assertEquals(listOf("book-libro-ch-0"), scheduler.enqueuedNames)
    }

    @Test
    fun `retryEvicted no toca los capitulos que no estan liberados`() = runTest {
        dao.seed(
            listOf(
                ConversionJobEntity(
                    bookId = "libro",
                    chapterIndex = 0,
                    state = JobState.DONE,
                    progress = 100,
                    audioPath = "/audio/0.ogg",
                    sidecarPath = "/audio/0.json",
                    attempts = 1,
                    updatedAt = 1,
                ),
                ConversionJobEntity(
                    bookId = "libro",
                    chapterIndex = 1,
                    state = JobState.PENDING,
                    updatedAt = 1,
                ),
                evictado("libro", 2),
            ),
        )

        queue.retryEvicted("libro")

        assertEquals(JobState.DONE, dao.find("libro", 0)!!.state)
        assertEquals("/audio/0.ogg", dao.find("libro", 0)!!.audioPath)
        assertEquals(JobState.PENDING, dao.find("libro", 1)!!.state)
        assertEquals(1L, dao.find("libro", 1)!!.updatedAt)
        assertEquals(JobState.PENDING, dao.find("libro", 2)!!.state)
    }

    @Test
    fun `un libro con todo liberado no se reencola por abrir el detalle`() = runTest {
        dao.seed(listOf(evictado("libro", 0)))

        val encolado = queue.enqueueBook("libro", listOf(0))

        assertNull(encolado)
        assertEquals(JobState.EVICTED, dao.find("libro", 0)!!.state)
        assertEquals(emptyList<String>(), scheduler.enqueuedNames)
    }

    @Test
    fun `sin voz no da de alta ni encola capitulos`() = runTest {
        val sinVoz = ConversionQueue(
            repository,
            scheduler,
            CoroutineScope(Job()),
            vozDisponible = { false },
        )

        val encolado = sinVoz.enqueueBook("libro", listOf(0))

        assertNull(encolado)
        assertNull(dao.find("libro", 0))
        assertEquals(emptyList<String>(), scheduler.enqueuedNames)
    }

    private fun evictado(bookId: String, chapterIndex: Int) = ConversionJobEntity(
        bookId = bookId,
        chapterIndex = chapterIndex,
        state = JobState.EVICTED,
        progress = 0,
        attempts = 1,
        updatedAt = 1,
    )

    private companion object {
        const val INSTANT = 1_700_000_000_000L
    }
}
