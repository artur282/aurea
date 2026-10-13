package com.artur282.audilibros.biblioteca

import android.net.UriDePrueba
import androidx.work.OneTimeWorkRequest
import androidx.work.WorkInfo
import com.artur282.audilibros.conversion.ConversionQueue
import com.artur282.audilibros.conversion.ConversionStorage
import com.artur282.audilibros.conversion.TestEpub
import com.artur282.audilibros.conversion.WorkScheduler
import com.artur282.audilibros.core.model.ExtractedBook
import com.artur282.audilibros.core.model.ExtractedChapter
import com.artur282.audilibros.core.pdf.PdfExtractionResult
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
import java.io.File
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

/**
 * Contrato de [BookImporter]: identifica el fichero por SHA-256, extrae
 * metadatos y portada, copia el origen y mapea libros/capítulos a Room.
 *
 * Son tests JVM: el DAO, la cola y el inspector de PDF son dobles porque el
 * SQL, WorkManager y pdfbox-android ya tienen sus propios tests. La variante
 * que abre `Uri` de SAF no se ejercita aquí.
 */
class BookImporterTest {

    @get:Rule
    val temporaryFolder = TemporaryFolder()

    private lateinit var bookDao: FakeBookDao
    private lateinit var jobDao: FakeConversionJobDao
    private lateinit var scheduler: RecordingScheduler
    private lateinit var storage: ConversionStorage
    private lateinit var covers: CoverStore
    private lateinit var books: BookRepository
    private lateinit var queue: ConversionQueue

    @Before
    fun setUp() {
        bookDao = FakeBookDao()
        jobDao = FakeConversionJobDao()
        scheduler = RecordingScheduler()
        val root = temporaryFolder.newFolder("files")
        storage = ConversionStorage(root)
        covers = CoverStore(root)
        books = BookRepository(bookDao) { INSTANT }
        queue = ConversionQueue(
            ConversionJobRepository(jobDao) { INSTANT },
            scheduler,
            CoroutineScope(Dispatchers.Unconfined),
        )
    }

    @Test
    fun `importa un EPUB con metadatos, serie, portada y capitulos encolados`() = runBlocking {
        val epub = TestEpub.build(
            title = "Rayuela",
            author = "Julio Cortázar",
            series = "Sudamericana",
            seriesIndex = 2,
            cover = JPEG,
            chapters = listOf(listOf("Primer párrafo."), listOf("Segundo capítulo.")),
        )

        val report = importer().importDocuments(
            listOf(ImportedDocument("rayuela.epub", epub)),
            DuplicatePolicy.CONSERVAR,
        )

        assertEquals(listOf("Rayuela"), report.imported)
        assertTrue(report.duplicates.isEmpty())
        assertTrue(report.failed.isEmpty())

        val book = bookDao.stored.values.single()
        assertTrue(book.id.matches(Regex("[0-9a-f]{64}")))
        assertEquals("Rayuela", book.title)
        assertEquals("Julio Cortázar", book.author)
        assertEquals("Sudamericana", book.series)
        assertEquals(2, book.seriesIndex)
        assertEquals("es", book.language)
        assertEquals(BookFormat.EPUB, book.format)
        assertEquals(BookStatus.IMPORTED, book.status)
        assertEquals(storage.sourceFile(book.id, "epub").absolutePath, book.sourcePath)
        assertArrayEquals(epub, File(book.sourcePath).readBytes())

        assertNotNull(book.coverPath)
        assertArrayEquals(JPEG, File(book.coverPath!!).readBytes())
        assertEquals(File(book.coverPath!!), covers.coverOf(book.id))

        assertEquals(listOf(0, 1), bookDao.chaptersOf(book.id).map { it.index })
        assertEquals(
            listOf("Primer párrafo.".length, "Segundo capítulo.".length),
            bookDao.chaptersOf(book.id).map { it.charCount },
        )
        assertEquals(listOf(0, 1), jobDao.jobs.map { it.chapterIndex })
        assertTrue(jobDao.jobs.all { it.bookId == book.id })
        assertEquals(1, scheduler.enqueuedNames.size)
    }

    @Test
    fun `conservar un duplicado no toca el origen ni la base de datos`() = runBlocking {
        val epub = TestEpub.build(chapters = listOf(listOf("Texto.")))
        val first = importer().importDocuments(
            listOf(ImportedDocument("uno.epub", epub)),
            DuplicatePolicy.CONSERVAR,
        )
        val book = bookDao.stored.getValue(shaOf(first.imported.single(), bookDao))
        val source = File(book.sourcePath)
        source.delete()

        val second = importer().importDocuments(
            listOf(ImportedDocument("otro-nombre.epub", epub)),
            DuplicatePolicy.CONSERVAR,
        )

        assertEquals(listOf("Libro de prueba"), second.duplicates)
        assertTrue(second.imported.isEmpty())
        assertTrue(second.failed.isEmpty())
        assertEquals(1, bookDao.stored.size)
        assertEquals(1, jobDao.jobs.size)
        assertEquals(1, scheduler.enqueuedNames.size)
        assertTrue("CONSERVAR no debe recrear el origen", !source.exists())
    }

    @Test
    fun `sobrescribir actualiza metadatos y conserva preferencias, cola y progreso`() = runBlocking {
        val epub = TestEpub.build(
            title = "Original",
            cover = JPEG,
            chapters = listOf(listOf("Texto.")),
        )
        importer().importDocuments(
            listOf(ImportedDocument("original.epub", epub)),
            DuplicatePolicy.CONSERVAR,
        )
        val bookId = bookDao.stored.keys.single()
        bookDao.stored[bookId] = bookDao.stored.getValue(bookId).copy(
            title = "Editado a mano",
            favorite = true,
            pinned = true,
        )
        File(bookDao.stored.getValue(bookId).sourcePath).writeBytes(byteArrayOf(1, 2, 3))

        val report = importer().importDocuments(
            listOf(ImportedDocument("reescrito.epub", epub)),
            DuplicatePolicy.SOBRESCRIBIR,
        )

        assertEquals(listOf("Original"), report.imported)
        assertTrue(report.duplicates.isEmpty())
        val updated = bookDao.stored.getValue(bookId)
        assertEquals("Original", updated.title)
        assertTrue("La preferencia debe sobrevivir", updated.favorite)
        assertTrue(updated.pinned)
        assertArrayEquals("El origen truncado debe repararse", epub, File(updated.sourcePath).readBytes())
        assertArrayEquals(JPEG, File(updated.coverPath!!).readBytes())
        assertEquals(1, jobDao.jobs.size)
        assertEquals(1, scheduler.enqueuedNames.size)
    }

    @Test
    fun `un PDF con capa de texto se importa con titulo del fichero y sin cola`() = runBlocking {
        val pdf = "bytes de pdf".toByteArray()
        val extracted = PdfExtractionResult.Extracted(
            ExtractedBook(
                title = "",
                author = null,
                language = null,
                chapters = listOf(
                    ExtractedChapter(index = 0, title = "Capítulo", paragraphs = listOf("Texto.")),
                ),
            ),
        )

        val report = importer(PdfInspector { PdfInspection("Ada Lovelace", extracted) })
            .importDocuments(listOf(ImportedDocument("Manual de prueba.pdf", pdf)), DuplicatePolicy.CONSERVAR)

        assertEquals(listOf("Manual de prueba"), report.imported)
        val book = bookDao.stored.values.single()
        assertEquals("Manual de prueba", book.title)
        assertEquals("Ada Lovelace", book.author)
        assertEquals(BookFormat.PDF, book.format)
        assertEquals(BookStatus.IMPORTED, book.status)
        assertNull("El PDF no lleva portada en esta fase", book.coverPath)
        assertEquals(storage.sourceFile(book.id, "pdf").absolutePath, book.sourcePath)
        assertArrayEquals(pdf, File(book.sourcePath).readBytes())
        assertEquals(1, bookDao.chaptersOf(book.id).size)
        assertTrue("La conversión de PDF se difiere: sin cola", jobDao.jobs.isEmpty())
        assertTrue(scheduler.enqueuedNames.isEmpty())
    }

    @Test
    fun `un PDF sin capa de texto queda como NEEDS_OCR y sin cola`() = runBlocking {
        val report = importer(PdfInspector { PdfInspection(null, PdfExtractionResult.NeedsOcr) })
            .importDocuments(
                listOf(ImportedDocument("escaneado.pdf", "pdf sin texto".toByteArray())),
                DuplicatePolicy.CONSERVAR,
            )

        assertEquals(listOf("escaneado"), report.imported)
        val book = bookDao.stored.values.single()
        assertEquals(BookStatus.NEEDS_OCR, book.status)
        assertTrue(bookDao.chaptersOf(book.id).isEmpty())
        assertTrue(jobDao.jobs.isEmpty())
        assertTrue(scheduler.enqueuedNames.isEmpty())
    }

    @Test
    fun `un formato no soportado va a fallidos sin dar de alta nada`() = runBlocking {
        val report = importer().importDocuments(
            listOf(ImportedDocument("notas.txt", "hola".toByteArray())),
            DuplicatePolicy.CONSERVAR,
        )

        assertTrue(report.imported.isEmpty())
        assertTrue(report.duplicates.isEmpty())
        assertEquals(1, report.failed.size)
        assertEquals("notas.txt", report.failed.single().title)
        assertTrue(report.failed.single().reason.contains("EPUB o PDF"))
        assertTrue(bookDao.stored.isEmpty())
    }

    @Test
    fun `un EPUB sin capitulos falla y no deja fila`() = runBlocking {
        val epub = TestEpub.build(chapters = emptyList())

        val report = importer().importDocuments(
            listOf(ImportedDocument("roto.epub", epub)),
            DuplicatePolicy.CONSERVAR,
        )

        assertEquals(1, report.failed.size)
        assertTrue(report.failed.single().reason.contains("capítulo"))
        assertTrue(bookDao.stored.isEmpty())
        assertTrue(jobDao.jobs.isEmpty())
    }

    @Test
    fun `cancelar la importacion no la convierte en un fallo`() = runBlocking {
        val importer = BookImporter(
            storage = storage,
            covers = covers,
            books = books,
            queue = queue,
            pdfInspector = PdfInspector { error("Este test no importa PDF") },
            openDocument = { throw CancellationException("cancelada") },
        )

        val error = runCatching {
            importer.import(listOf(UriDePrueba("content://prueba/libro.epub")))
        }.exceptionOrNull()

        assertTrue(error is CancellationException)
        assertTrue(bookDao.stored.isEmpty())
        assertTrue(jobDao.jobs.isEmpty())
    }

    @Test
    fun `informa del progreso con el nombre de cada documento`() = runBlocking {
        val progress = mutableListOf<ImportProgress>()

        importer().importDocuments(
            listOf(
                ImportedDocument("uno.epub", TestEpub.build(chapters = listOf(listOf("A.")))),
                ImportedDocument("dos.txt", "x".toByteArray()),
            ),
            DuplicatePolicy.CONSERVAR,
            onProgress = { progress += it },
        )

        assertEquals(listOf(1, 2), progress.map { it.current })
        assertTrue(progress.all { it.total == 2 })
        assertEquals(listOf("uno", "dos"), progress.map { it.title })
    }

    private fun importer(
        pdfInspector: PdfInspector = PdfInspector { error("Este test no importa PDF") },
    ) = BookImporter(
        storage = storage,
        covers = covers,
        books = books,
        queue = queue,
        pdfInspector = pdfInspector,
        openDocument = { error("SAF no disponible en tests JVM") },
    )

    private fun shaOf(title: String, dao: FakeBookDao): String =
        dao.stored.values.first { it.title == title }.id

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
        val JPEG = byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0xFF.toByte(), 0x01, 0x02)
    }
}
