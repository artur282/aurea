package com.artur282.audilibros.biblioteca

import android.app.UiAutomation
import android.content.Context
import android.os.SystemClock
import android.util.Log
import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.work.OneTimeWorkRequest
import androidx.work.WorkInfo
import com.artur282.audilibros.data.ConversionJobRepository
import com.artur282.audilibros.conversion.ConversionQueue
import com.artur282.audilibros.conversion.ConversionStorage
import com.artur282.audilibros.conversion.WorkScheduler
import com.artur282.audilibros.data.AudilibrosDatabase
import com.artur282.audilibros.data.BookFormat
import com.artur282.audilibros.data.BookRepository
import com.artur282.audilibros.data.BookSort
import com.artur282.audilibros.data.LibraryFilter
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Aceptación de la importación real: el corpus de 42 EPUB (Herejía de Horus)
 * se provisiona en `/data/local/tmp/epub-corpus/` y se importa con el
 * [BookImporter] real. Comprueba 42 libros con metadatos y portada, los
 * capítulos dados de alta y que la búsqueda de la biblioteca responde en menos
 * de 1 s.
 *
 * Los bytes se leen con [UiAutomation] (`sh -c cat`), el patrón de
 * `PdfBoxTextProviderTest`: en API 36 el `adb push` deja los ficheros con dueño
 * `shell` y la app no puede abrirlos directamente. El test no conoce ninguna
 * ruta del PC; solo la ruta de dispositivo [CORPUS_DIR], provisionada antes de
 * correr con:
 *
 * ```bash
 * export MSYS_NO_PATHCONV=1
 * adb push "<carpeta-del-corpus>/." /data/local/tmp/epub-corpus/
 * ```
 *
 * Sin corpus el test se salta con `Assume`, nunca falla por provisión.
 */
@RunWith(AndroidJUnit4::class)
class ImportacionCorpusTest {

    private val context: Context = InstrumentationRegistry.getInstrumentation().targetContext
    private val uiAutomation: UiAutomation =
        InstrumentationRegistry.getInstrumentation().uiAutomation

    private lateinit var database: AudilibrosDatabase
    private lateinit var storage: ConversionStorage
    private lateinit var importer: BookImporter
    private lateinit var books: BookRepository
    private lateinit var storageRoot: File

    @Before
    fun abrirBaseYAlmacen() {
        database = Room.inMemoryDatabaseBuilder(context, AudilibrosDatabase::class.java).build()
        books = BookRepository(database.bookDao())
        storageRoot = File(context.filesDir, STORAGE_DIR).apply { deleteRecursively() }
        storage = ConversionStorage(storageRoot)
        val queue = ConversionQueue(
            ConversionJobRepository(database.conversionJobDao()),
            NoopWorkScheduler,
            CoroutineScope(Dispatchers.Default),
        )
        importer = BookImporter(
            storage = storage,
            covers = CoverStore(storageRoot),
            books = books,
            queue = queue,
            pdfInspector = { error("El corpus de aceptación no tiene PDF") },
            openDocument = { error("Los bytes se leen del corpus provisionado, no de SAF") },
        )
    }

    @After
    fun limpiar() {
        database.close()
        storageRoot.deleteRecursively()
    }

    @Test
    fun importaCuarentaYDosEpubsConMetadatosPortadaYBusquedaBajoUnSegundo() {
        val paths = corpusPaths()
        val documents = paths.map { path ->
            ImportedDocument(name = path.substringAfterLast('/'), bytes = shell(path))
        }

        val inicioImport = SystemClock.elapsedRealtime()
        val report = runBlocking {
            importer.importDocuments(documents) { progreso ->
                Log.i(TAG, "Importando ${progreso.current}/${progreso.total}: ${progreso.title}")
            }
        }
        val msImport = SystemClock.elapsedRealtime() - inicioImport

        assertEquals("Falló algún EPUB: ${report.failed}", 0, report.failed.size)
        assertEquals("Duplicados inesperados: ${report.duplicates}", 0, report.duplicates.size)
        assertEquals(EXPECTED_BOOKS, report.imported.size)

        val filas = runBlocking {
            books.observeLibrary(BookSort.TITLE, LibraryFilter.TODOS, query = null).first()
        }
        assertEquals("La biblioteca no dio de alta todos los libros", EXPECTED_BOOKS, filas.size)
        filas.forEach { fila ->
            val libro = fila.book
            assertTrue("Libro sin título: $libro", libro.title.isNotBlank())
            assertTrue("Libro sin autor: $libro", !libro.author.isNullOrBlank())
            assertTrue("Libro sin serie: $libro", !libro.series.isNullOrBlank())
            assertEquals("Formato distinto de EPUB en $libro", BookFormat.EPUB, libro.format)
            assertTrue("Origen ausente de ${libro.id}", File(libro.sourcePath).isFile)
            val portada = libro.coverPath
            assertTrue("Libro sin portada: ${libro.title}", !portada.isNullOrBlank())
            assertTrue("Portada ausente de ${libro.title}: $portada", File(portada!!).isFile)
            assertTrue("Libro sin capítulos: ${libro.title}", fila.totalChapters > 0)
            assertFalse("Fichero .part de origen en ${libro.title}", File(libro.sourcePath + ".part").exists())
        }

        val inicioBusqueda = SystemClock.elapsedRealtime()
        val resultados = runBlocking {
            books.observeLibrary(BookSort.TITLE, LibraryFilter.TODOS, query = "Legion").first()
        }
        val msBusqueda = SystemClock.elapsedRealtime() - inicioBusqueda
        assertTrue(
            "La búsqueda «Legion» no encontró el libro esperado: " +
                resultados.map { it.book.title },
            resultados.any { it.book.title.contains("Legion", ignoreCase = true) },
        )
        assertTrue("La búsqueda tardó $msBusqueda ms (límite 1000 ms)", msBusqueda < SEARCH_BUDGET_MS)

        val linea = "TOTAL importados=${report.imported.size} import_ms=$msImport " +
            "busqueda_ms=$msBusqueda libros=${filas.size} " +
            "portadas=${filas.count { it.book.coverPath != null }}"
        Log.i(TAG, linea)
        File(context.filesDir, REPORT_NAME).writeText("$linea\n")
    }

    private fun corpusPaths(): List<String> {
        val paths = shellText("find $CORPUS_DIR -type f -name '*.epub'")
            .lines()
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .sorted()
        assumeTrue(
            "No hay ficheros .epub en $CORPUS_DIR. Provisiona el corpus con:\n" +
                "adb push \"<carpeta-del-corpus>/.\" $CORPUS_DIR/",
            paths.isNotEmpty(),
        )
        assertTrue(
            "Corpus EPUB incompleto: se esperaban $EXPECTED_BOOKS ficheros y hay " +
                "${paths.size} en $CORPUS_DIR",
            paths.size == EXPECTED_BOOKS,
        )
        return paths
    }

    private fun shellText(command: String): String = shellBytes(command).toString(Charsets.UTF_8)

    private fun shell(path: String): ByteArray = shellBytes("cat '$path'")

    private fun shellBytes(command: String): ByteArray {
        val pipes = uiAutomation.executeShellCommandRw(SHELL)
        pipes[1].use { stdin ->
            FileOutputStream(stdin.fileDescriptor).use { it.write(command.toByteArray()) }
        }
        return pipes[0].use { stdout ->
            FileInputStream(stdout.fileDescriptor).use { it.readBytes() }
        }
    }

    /** Scheduler de mentira: la importación da de alta la cola, no la ejecuta. */
    private object NoopWorkScheduler : WorkScheduler {

        override suspend fun enqueueUnique(name: String, request: OneTimeWorkRequest) = Unit

        override suspend fun cancelAllByTag(tag: String) = Unit

        override fun workInfosFlow(tags: List<String>): Flow<List<WorkInfo>> = flowOf(emptyList())
    }

    private companion object {
        const val TAG = "ImportacionCorpusTest"
        const val SHELL = "sh"
        const val CORPUS_DIR = "/data/local/tmp/epub-corpus"
        const val EXPECTED_BOOKS = 42
        const val SEARCH_BUDGET_MS = 1_000L
        const val STORAGE_DIR = "importacion-corpus-test"
        const val REPORT_NAME = "importacion-corpus-report.txt"
    }
}
