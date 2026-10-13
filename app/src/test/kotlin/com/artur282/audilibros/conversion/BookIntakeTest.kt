package com.artur282.audilibros.conversion

import androidx.work.OneTimeWorkRequest
import androidx.work.WorkInfo
import com.artur282.audilibros.data.BookFormat
import com.artur282.audilibros.data.BookQueueSummary
import com.artur282.audilibros.data.BookRepository
import com.artur282.audilibros.data.BookStatus
import com.artur282.audilibros.data.ConversionJobDao
import com.artur282.audilibros.data.ConversionJobEntity
import com.artur282.audilibros.data.ConversionJobRepository
import com.artur282.audilibros.data.FakeBookDao
import com.artur282.audilibros.data.JobState
import com.artur282.audilibros.data.QueueRow
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

/**
 * Contrato de [BookIntake]: identifica el EPUB por su contenido, lo copia a
 * `sources/<bookId>.epub` y da de alta en la cola un trabajo por capítulo.
 * El DAO y el planificador son dobles porque el SQL y WorkManager ya tienen
 * sus propios tests instrumentados.
 */
class BookIntakeTest {

    @get:Rule
    val temporaryFolder = TemporaryFolder()

    private lateinit var dao: FakeConversionJobDao
    private lateinit var bookDao: FakeBookDao
    private lateinit var scheduler: RecordingScheduler
    private lateinit var storage: ConversionStorage
    private lateinit var intake: BookIntake

    @Before
    fun setUp() {
        dao = FakeConversionJobDao()
        bookDao = FakeBookDao()
        scheduler = RecordingScheduler()
        storage = ConversionStorage(temporaryFolder.newFolder("files"))
        val repository = ConversionJobRepository(dao) { INSTANT }
        val queue = ConversionQueue(
            repository,
            scheduler,
            CoroutineScope(Dispatchers.Unconfined),
        )
        intake = BookIntake(storage, BookRepository(bookDao) { INSTANT }, queue)
    }

    @Test
    fun `registra el libro y sus capitulos antes de encolar`() = runBlocking {
        val epub = TestEpub.build(chapters = List(2) { listOf("Texto del capítulo ${it + 1}.") })

        val imported = intake.import(epub)

        val book = bookDao.stored.getValue(imported.bookId)
        assertEquals(imported.title, book.title)
        assertEquals("Autora de prueba", book.author)
        assertEquals(BookFormat.EPUB, book.format)
        assertEquals(BookStatus.IMPORTED, book.status)
        assertEquals(storage.sourceFile(imported.bookId).absolutePath, book.sourcePath)
        assertEquals(listOf(0, 1), bookDao.chaptersOf(book.id).map { it.index })
        assertEquals(
            listOf("Capítulo 1", "Capítulo 2"),
            bookDao.chaptersOf(book.id).map { it.title },
        )
    }

    @Test
    fun unEpubDeTresCapitulosDaDeAltaUnTrabajoPorCapituloYEncolaElPrimero() = runBlocking {
        val epub = TestEpub.build(chapters = List(3) { listOf("Texto del capítulo ${it + 1}.") })

        val imported = intake.import(epub)

        assertEquals("Libro de prueba", imported.title)
        assertEquals("Autora de prueba", imported.author)
        assertEquals(listOf(0, 1, 2), imported.chapterIndices)
        assertEquals(
            listOf("Capítulo 1", "Capítulo 2", "Capítulo 3"),
            imported.chapterTitles,
        )
        assertTrue(
            "El id debe ser el SHA-256 del contenido: ${imported.bookId}",
            imported.bookId.matches(Regex("[0-9a-f]{64}")),
        )
        assertEquals(listOf(0, 1, 2), dao.jobs.map { it.chapterIndex })
        assertTrue(dao.jobs.all { it.bookId == imported.bookId })
        assertTrue(dao.jobs.all { it.state == JobState.PENDING })
        assertTrue(dao.jobs.all { it.audioPath == null && it.sidecarPath == null })
        assertEquals(
            listOf("book-${imported.bookId}-ch-0"),
            scheduler.enqueuedNames,
        )

        val source = storage.sourceFile(imported.bookId)
        assertTrue("El EPUB no se copió a ${source.absolutePath}", source.isFile)
        assertArrayEquals(epub, source.readBytes())
    }

    @Test
    fun reimportarElMismoEpubNoDuplicaTrabajosNiFicheros() = runBlocking {
        val epub = TestEpub.build(chapters = List(3) { listOf("Texto del capítulo ${it + 1}.") })

        val first = intake.import(epub)
        val second = intake.import(epub)

        assertEquals(first.bookId, second.bookId)
        assertEquals(3, dao.jobs.size)
        assertEquals(1, scheduler.enqueuedNames.size)
        assertEquals(1, storage.sourcesRoot.listFiles()?.size)
    }

    @Test
    fun reimportarReparaElEpubTruncadoPorUnaEscrituraInterrumpida() = runBlocking {
        val epub = TestEpub.build(chapters = List(2) { listOf("Texto del capítulo ${it + 1}.") })
        val imported = intake.import(epub)
        val source = storage.sourceFile(imported.bookId)
        source.writeBytes(epub.copyOf(epub.size / 2))

        val reimported = intake.import(epub)

        assertEquals(imported.bookId, reimported.bookId)
        assertArrayEquals(
            "El EPUB truncado debe repararse al reimportar: ${source.absolutePath}",
            epub,
            source.readBytes(),
        )
    }

    @Test
    fun dosEpubsDistintosSeIdentificanPorSuContenido() = runBlocking {
        val first = intake.import(
            TestEpub.build(title = "Primero", chapters = listOf(listOf("Uno."))),
        )
        val second = intake.import(
            TestEpub.build(title = "Segundo", chapters = listOf(listOf("Dos."))),
        )

        assertNotEquals(first.bookId, second.bookId)
        assertEquals(2, dao.jobs.size)
        assertEquals(setOf(first.bookId, second.bookId), dao.jobs.map { it.bookId }.toSet())
        assertEquals(2, storage.sourcesRoot.listFiles()?.size)
    }

    @Test
    fun unEpubSinCapitulosNoDaDeAltaNada() {
        val epub = TestEpub.build(chapters = emptyList())

        val error = assertThrows(IllegalArgumentException::class.java) {
            runBlocking { intake.import(epub) }
        }

        assertTrue(
            "El error debe explicar que no hay capítulos: ${error.message}",
            error.message!!.contains("capítulo"),
        )
        assertTrue(dao.jobs.isEmpty())
        assertTrue(storage.sourcesRoot.listFiles().isNullOrEmpty())
    }

    private class FakeConversionJobDao : ConversionJobDao {
        private val stored = LinkedHashMap<Pair<String, Int>, ConversionJobEntity>()
        val jobs: List<ConversionJobEntity> get() = stored.values.toList()

        override fun observeJobsForBook(bookId: String): Flow<List<ConversionJobEntity>> =
            flowOf(stored.values.filter { it.bookId == bookId })

        override fun observeQueue(): Flow<List<QueueRow>> = flowOf(emptyList())

        override fun observeSummaries(): Flow<List<BookQueueSummary>> = flowOf(emptyList())

        override suspend fun find(bookId: String, chapterIndex: Int): ConversionJobEntity? =
            stored[bookId to chapterIndex]

        override suspend fun findFirstByState(state: JobState): ConversionJobEntity? =
            findAllByState(state).firstOrNull()

        override suspend fun findAllByState(state: JobState): List<ConversionJobEntity> =
            stored.values
                .filter { it.state == state }
                .sortedWith(compareBy({ it.updatedAt }, { it.bookId }, { it.chapterIndex }))

        override suspend fun insertAll(jobs: List<ConversionJobEntity>) {
            jobs.forEach { stored.putIfAbsent(it.bookId to it.chapterIndex, it) }
        }

        override suspend fun markRunning(bookId: String, chapterIndex: Int, now: Long): Int = 0

        override suspend fun updateProgress(
            bookId: String,
            chapterIndex: Int,
            progress: Int,
            now: Long,
        ): Int = 0

        override suspend fun markDone(
            bookId: String,
            chapterIndex: Int,
            audioPath: String,
            sidecarPath: String,
            now: Long,
        ): Int = 0

        override suspend fun markFailed(
            bookId: String,
            chapterIndex: Int,
            error: String,
            now: Long,
        ): Int = 0

        override suspend fun resetToPending(bookId: String, chapterIndex: Int, now: Long): Int = 0

        override suspend fun retryFailed(bookId: String, now: Long): Int = 0

        override suspend fun resetState(from: JobState, to: JobState, now: Long): Int = 0

        override suspend fun evictionCandidates(): List<ConversionJobEntity> = emptyList()

        override suspend fun markEvicted(bookId: String, chapterIndex: Int, now: Long): Int = 0

        override suspend fun requeueEvicted(bookId: String, now: Long): Int = 0
    }

    /** Doble de [WorkScheduler] que recuerda los nombres encolados con KEEP. */
    private class RecordingScheduler : WorkScheduler {
        val enqueuedNames = mutableListOf<String>()

        override suspend fun enqueueUnique(name: String, request: OneTimeWorkRequest) {
            if (name !in enqueuedNames) enqueuedNames += name
        }

        override suspend fun cancelAllByTag(tag: String) = Unit

        override fun workInfosFlow(tags: List<String>): Flow<List<WorkInfo>> =
            MutableStateFlow<List<WorkInfo>>(emptyList())
    }

    private companion object {
        const val INSTANT = 1_700_000_000_000L
    }
}
