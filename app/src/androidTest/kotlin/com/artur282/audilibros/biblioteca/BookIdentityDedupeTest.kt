package com.artur282.audilibros.biblioteca

import android.content.Context
import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.work.OneTimeWorkRequest
import androidx.work.WorkInfo
import com.artur282.audilibros.conversion.BookIntake
import com.artur282.audilibros.conversion.ConversionQueue
import com.artur282.audilibros.conversion.ConversionStorage
import com.artur282.audilibros.conversion.TestEpub
import com.artur282.audilibros.conversion.WorkScheduler
import com.artur282.audilibros.data.AudilibrosDatabase
import com.artur282.audilibros.data.BookRepository
import com.artur282.audilibros.data.ConversionJobRepository
import java.io.File
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Identidad canónica entre las dos puertas de importación: el mismo EPUB
 * importado por la pantalla de conversión ([BookIntake]) y por la Biblioteca
 * ([BookImporter]) deja **una sola fila** y no duplica los trabajos.
 */
@RunWith(AndroidJUnit4::class)
class BookIdentityDedupeTest {

    private val context: Context = InstrumentationRegistry.getInstrumentation().targetContext
    private lateinit var database: AudilibrosDatabase
    private lateinit var storage: ConversionStorage
    private lateinit var books: BookRepository
    private lateinit var queue: ConversionQueue
    private lateinit var scope: CoroutineScope

    @Before
    fun setUp() {
        database = Room.inMemoryDatabaseBuilder(context, AudilibrosDatabase::class.java).build()
        File(context.filesDir, TEST_DIR).deleteRecursively()
        storage = ConversionStorage(File(context.filesDir, TEST_DIR))
        books = BookRepository(database.bookDao())
        scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        queue = ConversionQueue(
            ConversionJobRepository(database.conversionJobDao()),
            NoOpScheduler,
            scope,
        )
    }

    @After
    fun tearDown() {
        scope.cancel()
        database.close()
        File(context.filesDir, TEST_DIR).deleteRecursively()
    }

    @Test
    fun importarElMismoEpubPorLasDosPuertasDejaUnaFilaYSusTrabajos() = runBlocking {
        val epub = TestEpub.build(
            chapters = listOf(
                listOf("Texto del capítulo uno."),
                listOf("Texto del capítulo dos."),
            ),
        )

        val intake = BookIntake(storage, books, queue)
        val imported = intake.import(epub)

        val importer = BookImporter(
            storage = storage,
            covers = CoverStore(File(context.filesDir, "$TEST_DIR-covers")),
            books = books,
            queue = queue,
            pdfInspector = { error("Este test no importa PDF") },
            openDocument = DocumentOpener { ImportedDocument("libro.epub", epub) },
        )
        val report = importer.importDocuments(listOf(ImportedDocument("libro.epub", epub)))

        assertEquals("La segunda puerta debe reportar duplicado", 1, report.duplicates.size)
        assertEquals("Una sola fila de libro", 1, books.all().size)
        assertEquals(imported.bookId, books.all().single().id)
        val jobs = database.conversionJobDao().observeJobsForBook(imported.bookId).first()
        assertEquals("Los trabajos del mismo contenido no se duplican", 2, jobs.size)
    }

    @Test
    fun importarDosVecesPorElImportadorTampocoDuplica() = runBlocking {
        val epub = TestEpub.build(chapters = listOf(listOf("Texto único.")))
        val importer = BookImporter(
            storage = storage,
            covers = CoverStore(File(context.filesDir, "$TEST_DIR-covers")),
            books = books,
            queue = queue,
            pdfInspector = { error("Este test no importa PDF") },
            openDocument = DocumentOpener { ImportedDocument("libro.epub", epub) },
        )

        val first = importer.importDocuments(listOf(ImportedDocument("libro.epub", epub)))
        val second = importer.importDocuments(listOf(ImportedDocument("libro.epub", epub)))

        assertEquals(1, first.imported.size)
        assertEquals(1, second.duplicates.size)
        assertEquals(1, books.all().size)
    }

    private object NoOpScheduler : WorkScheduler {
        override suspend fun enqueueUnique(name: String, request: OneTimeWorkRequest) = Unit

        override suspend fun cancelAllByTag(tag: String) = Unit

        override fun workInfosFlow(tags: List<String>): Flow<List<WorkInfo>> = flowOf(emptyList())
    }

    private companion object {
        const val TEST_DIR = "book-identity-dedupe-test"
    }
}
