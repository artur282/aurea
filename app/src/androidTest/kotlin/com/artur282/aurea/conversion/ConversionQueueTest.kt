package com.artur282.aurea.conversion

import android.content.Context
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.work.ListenableWorker
import androidx.work.OneTimeWorkRequest
import androidx.work.WorkInfo
import com.artur282.aurea.data.AureaDatabase
import com.artur282.aurea.data.ConversionJobRepository
import com.artur282.aurea.data.JobState
import java.io.File
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Contrato de [ConversionQueue] con un doble de [WorkScheduler]: la reanudación
 * tras una muerte del proceso recupera el `RUNNING` interrumpido y encola sólo
 * ese capítulo (el `DONE` se salta), la cancelación de un libro pausa su cola y
 * el observador encadena el siguiente pendiente cuando el actual termina.
 */
@RunWith(AndroidJUnit4::class)
class ConversionQueueTest {

    private val context: Context = InstrumentationRegistry.getInstrumentation().targetContext
    private lateinit var database: AureaDatabase
    private lateinit var repository: ConversionJobRepository
    private lateinit var storage: ConversionStorage
    private lateinit var scheduler: FakeWorkScheduler
    private lateinit var scope: CoroutineScope
    private lateinit var queue: ConversionQueue

    @Before
    fun setUp() {
        val (openedDatabase, openedRepository) = ConversionTestSupport.openRepository(context)
        database = openedDatabase
        repository = openedRepository
        storage = ConversionTestSupport.storage(context, TEST_STORAGE)
        scheduler = FakeWorkScheduler()
        scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        queue = ConversionQueue(repository, scheduler, scope)
    }

    @After
    fun tearDown() {
        scope.cancel()
        database.close()
    }

    @Test
    fun resumeRecuperaElRunningYConvierteSoloElCapituloPendiente() = runBlocking {
        ConversionTestSupport.assumeVoiceProvisioned(context)
        val bookId = ConversionTestSupport.BOOK_ID
        repository.enqueue(bookId, 0)
        repository.markRunning(bookId, 0)
        repository.markDone(bookId, 0, "/audio/0.ogg", "/audio/0.json")
        repository.enqueue(bookId, 1)
        repository.markRunning(bookId, 1)

        val enqueued = queue.resume()

        assertEquals("book-$bookId-ch-1", enqueued)
        assertEquals(JobState.PENDING, repository.find(bookId, 1)!!.state)
        assertEquals(listOf("book-$bookId-ch-1"), scheduler.uniqueNames)

        val doneWorker = ConversionTestSupport.buildWorker(
            context,
            ConversionDependencies(
                jobs = repository,
                chapters = { _, _ -> error("No debe leerse un capítulo ya terminado") },
                storage = storage,
            ),
            bookId = bookId,
            chapterIndex = 0,
        )
        assertEquals(ListenableWorker.Result.success(), doneWorker.doWork())
        val stillDone = repository.find(bookId, 0)!!
        assertEquals(JobState.DONE, stillDone.state)
        assertEquals("/audio/0.ogg", stillDone.audioPath)

        val worker = ConversionTestSupport.buildWorker(
            context,
            ConversionDependencies(
                jobs = repository,
                chapters = { _, _ -> ConversionTestSupport.threeUtterances(chapterIndex = 1) },
                storage = storage,
            ),
            bookId = bookId,
            chapterIndex = 1,
        )
        assertEquals(ListenableWorker.Result.success(), worker.doWork())

        val converted = repository.find(bookId, 1)!!
        assertEquals(JobState.DONE, converted.state)
        assertTrue(File(converted.audioPath!!).isFile)
        assertTrue(File(converted.sidecarPath!!).isFile)
    }

    @Test
    fun cancelarElLibroPausaLaColaYCancelaSuTrabajo() = runBlocking {
        val bookId = ConversionTestSupport.BOOK_ID
        repository.enqueueAll(bookId, listOf(0, 1))

        assertEquals("book-$bookId-ch-0", queue.enqueueBook(bookId, listOf(0, 1)))
        assertEquals(1, scheduler.enqueued.size)

        queue.cancelBook(bookId)

        assertEquals(listOf(ChapterWorker.bookTag(bookId)), scheduler.cancelledTags)
        assertNull("La cola no debe reencolar un libro pausado", queue.enqueueNext())
        assertEquals(1, scheduler.enqueued.size)

        assertEquals("book-$bookId-ch-0", queue.enqueueBook(bookId, listOf(0, 1)))
        assertEquals(
            "Al reabrir el libro, la cola debe reencolarlo",
            listOf("book-$bookId-ch-0", "book-$bookId-ch-0"),
            scheduler.uniqueNames,
        )
    }

    @Test
    fun reintentarUnLibroDevuelveSuCapituloFallidoALaColaYLoConvierte() = runBlocking {
        ConversionTestSupport.assumeVoiceProvisioned(context)
        val bookId = ConversionTestSupport.BOOK_ID
        val chapterIndex = ConversionTestSupport.CHAPTER_INDEX
        repository.enqueue(bookId, chapterIndex)
        repository.markRunning(bookId, chapterIndex)
        repository.markFailed(bookId, chapterIndex, "el motor se quedó sin memoria")
        assertNull(
            "Reencolar un libro no revive un capítulo FAILED",
            queue.enqueueBook(bookId, listOf(chapterIndex)),
        )
        assertEquals(0, scheduler.enqueued.size)

        val enqueued = queue.retryBook(bookId)

        assertEquals("book-$bookId-ch-$chapterIndex", enqueued)
        val retried = repository.find(bookId, chapterIndex)!!
        assertEquals(JobState.PENDING, retried.state)
        assertNull(retried.error)

        val worker = ConversionTestSupport.buildWorker(
            context,
            ConversionDependencies(
                jobs = repository,
                chapters = { _, _ -> ConversionTestSupport.threeUtterances() },
                storage = storage,
            ),
        )
        assertEquals(ListenableWorker.Result.success(), worker.doWork())

        val converted = repository.find(bookId, chapterIndex)!!
        assertEquals(JobState.DONE, converted.state)
        assertEquals("El reintento suma un segundo intento", 2, converted.attempts)
    }

    @Test
    fun elObservadorEncolaElSiguienteCuandoElActualTermina() = runBlocking {
        val bookId = ConversionTestSupport.BOOK_ID
        repository.enqueueAll(bookId, listOf(0, 1))
        queue.start()

        waitUntil { scheduler.uniqueNames.contains("book-$bookId-ch-0") }

        repository.markRunning(bookId, 0)
        scheduler.markAllWorkFinished()

        waitUntil { scheduler.uniqueNames.contains("book-$bookId-ch-1") }
    }

    @Test
    fun unRunningHuerfanoSeRecuperaYSeEncolaSinIntervencion() = runBlocking {
        val bookId = ConversionTestSupport.BOOK_ID
        repository.enqueue(bookId, 0)
        repository.markRunning(bookId, 0)

        val enqueued = queue.enqueueNext()

        assertEquals(
            "Sin trabajo activo, un RUNNING es huérfano y debe volver a la cola",
            "book-$bookId-ch-0",
            enqueued,
        )
        assertEquals(JobState.PENDING, repository.find(bookId, 0)!!.state)
        assertEquals(listOf("book-$bookId-ch-0"), scheduler.uniqueNames)
    }

    @Test
    fun laColaSeReanudaSolaSiElTrabajoTerminaAntesDeQueLaFilaVuelvaAPending() = runBlocking {
        val bookId = ConversionTestSupport.BOOK_ID
        val name = "book-$bookId-ch-0"
        repository.enqueue(bookId, 0)
        queue.start()
        waitUntil { scheduler.uniqueNames.contains(name) }
        repository.markRunning(bookId, 0)

        // Carrera real: WorkManager deja de reportar trabajo activo antes de
        // que el Worker alcance a escribir markPending. Antes de este fix la
        // cola veía "sin trabajo activo" pero la fila seguía RUNNING y no
        // volvía a encolar hasta que el usuario pulsaba Convertir.
        scheduler.markAllWorkFinished()

        waitUntil { scheduler.uniqueNames.count { it == name } >= 2 }
    }

    @Test
    fun conTrabajoActivoNoSeTocaUnaFilaRunning() = runBlocking {
        val bookId = ConversionTestSupport.BOOK_ID
        repository.enqueueAll(bookId, listOf(0, 1))
        queue.start()
        waitUntil { scheduler.uniqueNames.contains("book-$bookId-ch-0") }
        repository.markRunning(bookId, 0)

        assertNull("Con trabajo activo no se encola nada", queue.enqueueNext())
        assertEquals(
            "La fila del Worker vivo no puede recuperarse como huérfana",
            JobState.RUNNING,
            repository.find(bookId, 0)!!.state,
        )
    }

    private suspend fun waitUntil(condition: () -> Boolean) {
        withTimeout(TIMEOUT_MS) {
            while (!condition()) delay(POLL_MS)
        }
    }

    private companion object {
        const val TEST_STORAGE = "conversion-queue-test"
        const val TIMEOUT_MS = 10_000L
        const val POLL_MS = 20L
    }

    /** Doble de [WorkScheduler]: registra encolados y cancelaciones en memoria. */
    private class FakeWorkScheduler : WorkScheduler {
        data class Enqueued(val name: String, val request: OneTimeWorkRequest)

        val enqueued = mutableListOf<Enqueued>()
        val cancelledTags = mutableListOf<String>()
        val uniqueNames: List<String> get() = enqueued.map { it.name }

        private val infos = MutableStateFlow<List<WorkInfo>>(emptyList())

        override suspend fun enqueueUnique(name: String, request: OneTimeWorkRequest) {
            enqueued += Enqueued(name, request)
            infos.value = infos.value + WorkInfo(
                id = request.id,
                state = WorkInfo.State.ENQUEUED,
                tags = request.tags,
            )
        }

        override suspend fun cancelAllByTag(tag: String) {
            cancelledTags += tag
            infos.value = infos.value.map { info ->
                if (tag in info.tags) {
                    WorkInfo(info.id, WorkInfo.State.CANCELLED, info.tags)
                } else {
                    info
                }
            }
        }

        override fun workInfosFlow(tags: List<String>): Flow<List<WorkInfo>> = infos

        fun markAllWorkFinished() {
            infos.value = emptyList()
        }
    }
}
