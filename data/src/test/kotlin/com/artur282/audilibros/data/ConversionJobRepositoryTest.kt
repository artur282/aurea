package com.artur282.audilibros.data

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Lógica propia de [ConversionJobRepository]: construcción de los trabajos al
 * encolar, reloj inyectado y validación del progreso. El SQL vive en el DAO y
 * se cubre con el test instrumentado.
 */
class ConversionJobRepositoryTest {

    @Test
    fun enqueueAllCreaUnTrabajoPendientePorCapituloConElRelojInyectado() = runBlocking {
        val dao = FakeConversionJobDao()
        val repository = ConversionJobRepository(dao) { INSTANT }

        repository.enqueueAll("libro", listOf(3, 1, 2))

        val inserted = dao.inserted.single()
        assertEquals(listOf(3, 1, 2), inserted.map { it.chapterIndex })
        assertTrue(inserted.all { it.bookId == "libro" })
        assertTrue(inserted.all { it.state == JobState.PENDING })
        assertTrue(inserted.all { it.updatedAt == INSTANT })
        assertTrue(inserted.all { it.audioPath == null && it.sidecarPath == null })
    }

    @Test
    fun enqueueDelegaEnElDaoConElMismoTrabajo() = runBlocking {
        val dao = FakeConversionJobDao()
        val repository = ConversionJobRepository(dao) { INSTANT }

        repository.enqueue("libro", 4)

        assertEquals(4, dao.inserted.single().single().chapterIndex)
    }

    @Test
    fun markProgressRechazaUnPorcentajeFueraDeCeroACien() {
        val repository = ConversionJobRepository(FakeConversionJobDao()) { INSTANT }

        assertThrows(IllegalArgumentException::class.java) {
            runBlocking { repository.markProgress("libro", 0, -1) }
        }
        assertThrows(IllegalArgumentException::class.java) {
            runBlocking { repository.markProgress("libro", 0, 101) }
        }
    }

    @Test
    fun pendingJobsDevuelveLosPendientesDelDao() = runBlocking {
        val dao = FakeConversionJobDao()
        dao.pendingList = listOf(
            ConversionJobEntity("libro", 0, updatedAt = 1),
            ConversionJobEntity("libro", 1, updatedAt = 2),
        )
        val repository = ConversionJobRepository(dao) { INSTANT }

        assertEquals(listOf(0, 1), repository.pendingJobs().map { it.chapterIndex })
        assertEquals(Call("findAllByState", "", 0, 0L, state = JobState.PENDING), dao.calls[0])
    }

    @Test
    fun retryFailedDelegaEnElDaoConElRelojInyectado() = runBlocking {
        val dao = FakeConversionJobDao()
        val repository = ConversionJobRepository(dao) { INSTANT }

        assertEquals(1, repository.retryFailed("libro"))

        assertEquals(Call("retryFailed", "libro", 0, INSTANT), dao.calls.single())
    }

    @Test
    fun evictionCandidatesDelegaEnElDao() = runBlocking {
        val dao = FakeConversionJobDao()
        dao.candidates = listOf(ConversionJobEntity("libro", 3, updatedAt = 1))
        val repository = ConversionJobRepository(dao) { INSTANT }

        assertEquals(listOf(3), repository.evictionCandidates().map { it.chapterIndex })
        assertEquals(Call("evictionCandidates", "", 0, 0L), dao.calls.single())
    }

    @Test
    fun markEvictedUsaElRelojInyectado() = runBlocking {
        val dao = FakeConversionJobDao()
        val repository = ConversionJobRepository(dao) { INSTANT }

        assertEquals(1, repository.markEvicted("libro", 2))

        assertEquals(Call("markEvicted", "libro", 2, INSTANT), dao.calls.single())
    }

    @Test
    fun requeueEvictedUsaElRelojInyectado() = runBlocking {
        val dao = FakeConversionJobDao()
        val repository = ConversionJobRepository(dao) { INSTANT }

        assertEquals(1, repository.requeueEvicted("libro"))

        assertEquals(Call("requeueEvicted", "libro", 0, INSTANT), dao.calls.single())
    }

    @Test
    fun observeQueueDelegaEnElDao() = runBlocking {
        val dao = FakeConversionJobDao()
        dao.queue = listOf(
            QueueRow("libro", "Libro", 0, "Uno", JobState.RUNNING, progress = 42),
        )
        val repository = ConversionJobRepository(dao) { INSTANT }

        val fila = repository.observeQueue().first().single()

        assertEquals("Libro", fila.bookTitle)
        assertEquals("Uno", fila.chapterTitle)
        assertEquals(JobState.RUNNING, fila.state)
        assertEquals(42, fila.progress)
        assertEquals(Call("observeQueue", "", 0, 0L), dao.calls.single())
    }

    @Test
    fun observeSummariesDelegaEnElDao() = runBlocking {
        val dao = FakeConversionJobDao()
        dao.summaries = listOf(
            BookQueueSummary("libro", "Libro", pending = 2, running = 1, done = 3, failed = 1, evicted = 1),
        )
        val repository = ConversionJobRepository(dao) { INSTANT }

        val resumen = repository.observeSummaries().first().single()

        assertEquals(8, resumen.total)
        assertEquals(3, resumen.activos)
        assertEquals(37, resumen.porcentaje)
        assertEquals(Call("observeSummaries", "", 0, 0L), dao.calls.single())
    }

    @Test
    fun nextPendingYLasTransicionesUsanElDaoYElReloj() = runBlocking {
        val dao = FakeConversionJobDao()
        dao.pending = ConversionJobEntity("libro", 7, updatedAt = 1)
        val repository = ConversionJobRepository(dao) { INSTANT }

        assertEquals(7, repository.nextPending()!!.chapterIndex)

        repository.markRunning("libro", 7)
        repository.markProgress("libro", 7, 60)
        repository.markPending("libro", 7)
        repository.markDone("libro", 7, "/audio/7.ogg", "/audio/7.json")
        repository.markFailed("libro", 8, "sin voz")
        repository.recoverInterruptedJobs()

        assertEquals(Call("markRunning", "libro", 7, INSTANT), dao.calls[0])
        assertEquals(Call("updateProgress", "libro", 7, INSTANT, value = 60), dao.calls[1])
        assertEquals(Call("resetToPending", "libro", 7, INSTANT), dao.calls[2])
        assertEquals(Call("markDone", "libro", 7, INSTANT), dao.calls[3])
        assertEquals(Call("markFailed", "libro", 8, INSTANT), dao.calls[4])
        assertEquals(Call("resetState", "", 0, INSTANT), dao.calls[5])
    }

    private class FakeConversionJobDao : ConversionJobDao {
        var inserted = mutableListOf<List<ConversionJobEntity>>()
        var pending: ConversionJobEntity? = null
        var pendingList: List<ConversionJobEntity> = emptyList()
        var candidates: List<ConversionJobEntity> = emptyList()
        var queue: List<QueueRow> = emptyList()
        var summaries: List<BookQueueSummary> = emptyList()
        val calls = mutableListOf<Call>()

        override fun observeJobsForBook(bookId: String): Flow<List<ConversionJobEntity>> =
            flowOf(emptyList())

        override fun observeQueue(): Flow<List<QueueRow>> {
            calls += Call("observeQueue", "", 0, 0L)
            return flowOf(queue)
        }

        override fun observeSummaries(): Flow<List<BookQueueSummary>> {
            calls += Call("observeSummaries", "", 0, 0L)
            return flowOf(summaries)
        }

        override suspend fun find(bookId: String, chapterIndex: Int): ConversionJobEntity? = null

        override suspend fun findFirstByState(state: JobState): ConversionJobEntity? =
            pending.takeIf { state == JobState.PENDING }

        override suspend fun findAllByState(state: JobState): List<ConversionJobEntity> {
            calls += Call("findAllByState", "", 0, 0L, state = state)
            return pendingList
        }

        override suspend fun insertAll(jobs: List<ConversionJobEntity>) {
            inserted += jobs
        }

        override suspend fun markRunning(bookId: String, chapterIndex: Int, now: Long): Int {
            calls += Call("markRunning", bookId, chapterIndex, now)
            return 1
        }

        override suspend fun updateProgress(
            bookId: String,
            chapterIndex: Int,
            progress: Int,
            now: Long,
        ): Int {
            calls += Call("updateProgress", bookId, chapterIndex, now, progress)
            return 1
        }

        override suspend fun markDone(
            bookId: String,
            chapterIndex: Int,
            audioPath: String,
            sidecarPath: String,
            now: Long,
        ): Int {
            calls += Call("markDone", bookId, chapterIndex, now)
            return 1
        }

        override suspend fun markFailed(
            bookId: String,
            chapterIndex: Int,
            error: String,
            now: Long,
        ): Int {
            calls += Call("markFailed", bookId, chapterIndex, now)
            return 1
        }

        override suspend fun resetToPending(bookId: String, chapterIndex: Int, now: Long): Int {
            calls += Call("resetToPending", bookId, chapterIndex, now)
            return 1
        }

        override suspend fun resetState(from: JobState, to: JobState, now: Long): Int {
            calls += Call("resetState", "", 0, now)
            return 0
        }

        override suspend fun retryFailed(bookId: String, now: Long): Int {
            calls += Call("retryFailed", bookId, 0, now)
            return 1
        }

        override suspend fun evictionCandidates(): List<ConversionJobEntity> {
            calls += Call("evictionCandidates", "", 0, 0L)
            return candidates
        }

        override suspend fun markEvicted(bookId: String, chapterIndex: Int, now: Long): Int {
            calls += Call("markEvicted", bookId, chapterIndex, now)
            return 1
        }

        override suspend fun requeueEvicted(bookId: String, now: Long): Int {
            calls += Call("requeueEvicted", bookId, 0, now)
            return 1
        }
    }

    private data class Call(
        val method: String,
        val bookId: String,
        val chapterIndex: Int,
        val now: Long,
        val value: Int = 0,
        val state: JobState? = null,
    )

    private companion object {
        const val INSTANT = 1_700_000_000_000L
    }
}
