package com.artur282.audilibros.conversion

import android.app.Application
import android.content.Context
import android.net.Uri
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.work.OneTimeWorkRequest
import androidx.work.WorkInfo
import com.artur282.audilibros.data.AudilibrosDatabase
import com.artur282.audilibros.data.BookRepository
import com.artur282.audilibros.data.ConversionJobRepository
import com.artur282.audilibros.data.JobState
import java.io.File
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Cableado real de la tarea 6, punta a punta: [BookIntake] parsea el EPUB de
 * [TestEpub], lo copia a `sources/` y da de alta los trabajos en Room real;
 * [ConversionViewModel] observa esa misma base de datos y publica los
 * capítulos; [EpubChapterSource] relee el fichero copiado y devuelve las
 * frases del capítulo pedido.
 *
 * El único doble es el [WorkScheduler] de la cola: la conversión de audio en sí
 * ya la cubre `ChapterWorkerTest` y aquí no se quiere arrancar un motor TTS
 * real ni tocar WorkManager.
 */
@RunWith(AndroidJUnit4::class)
class ConversionWiringTest {

    private val context: Context = InstrumentationRegistry.getInstrumentation().targetContext
    private lateinit var database: AudilibrosDatabase
    private lateinit var repository: ConversionJobRepository
    private lateinit var storage: ConversionStorage
    private lateinit var scope: CoroutineScope
    private lateinit var queue: ConversionQueue
    private lateinit var intake: BookIntake
    private lateinit var source: EpubChapterSource

    @Before
    fun setUp() {
        val (openedDatabase, openedRepository) = ConversionTestSupport.openRepository(context)
        database = openedDatabase
        repository = openedRepository
        File(context.filesDir, TEST_STORAGE).deleteRecursively()
        storage = ConversionTestSupport.storage(context, TEST_STORAGE)
        scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        queue = ConversionQueue(repository, NoOpWorkScheduler(), scope)
        intake = BookIntake(storage, BookRepository(database.bookDao()), queue)
        source = EpubChapterSource(storage)
    }

    @After
    fun tearDown() {
        scope.cancel()
        database.close()
        File(context.filesDir, TEST_STORAGE).deleteRecursively()
        inputFile().delete()
    }

    @Test
    fun elViewModelPublicaLosTrabajosRealesYLaFuenteDevuelveLasFrases() = runBlocking {
        val epub = TestEpub.build(chapters = CHAPTERS)
        val viewModel = ConversionViewModel(
            context.applicationContext as Application,
            repository,
            queue,
            intake,
        )

        viewModel.importar(Uri.fromFile(writeInput(epub)))

        val state = withTimeout(TIMEOUT_MS) {
            viewModel.state.first { it.title != null && it.chapters.size == CHAPTERS.size }
        }
        assertEquals("Libro de prueba", state.title)
        assertEquals(CHAPTERS.indices.toList(), state.chapters.map { it.index })
        assertTrue(
            "Los capítulos recién importados deben llegar PENDING: " +
                state.chapters.map { it.state },
            state.chapters.all { it.state == JobState.PENDING },
        )

        val storedSource = storage.sourcesRoot.listFiles()!!.single()
        assertArrayEquals(
            "El EPUB copiado no coincide con el elegido",
            epub,
            storedSource.readBytes(),
        )
        val bookId = storedSource.nameWithoutExtension
        assertEquals(
            CHAPTERS.indices.toList(),
            repository.pendingJobs().filter { it.bookId == bookId }.map { it.chapterIndex },
        )

        val utterances = source.utterancesOf(bookId, LAST_CHAPTER)
        assertTrue("La fuente real no devolvió frases", utterances.isNotEmpty())
        assertTrue(utterances.all { it.chapterIndex == LAST_CHAPTER })
        assertTrue(
            "La fuente no devolvió el capítulo pedido: ${utterances.map { it.text }}",
            utterances.any { it.text.contains("tres") },
        )
    }

    @Test
    fun laFuenteDelCableadoRealLeeCadaCapituloPorSuIndice() = runBlocking {
        val imported = intake.import(TestEpub.build(chapters = CHAPTERS))

        val first = source.utterancesOf(imported.bookId, FIRST_CHAPTER)
        val last = source.utterancesOf(imported.bookId, LAST_CHAPTER)

        assertTrue("El primer capítulo no produjo frases", first.isNotEmpty())
        assertTrue(
            "El primer capítulo no contenía su texto: ${first.map { it.text }}",
            first.any { it.text.contains("uno") },
        )
        assertTrue("El último capítulo no produjo frases", last.isNotEmpty())
        assertTrue(
            "El último capítulo no contenía su texto: ${last.map { it.text }}",
            last.any { it.text.contains("tres") },
        )
    }

    private fun writeInput(epub: ByteArray): File = inputFile().apply { writeBytes(epub) }

    private fun inputFile(): File = File(context.cacheDir, INPUT_NAME)

    /** Doble de [WorkScheduler] que no programa nada: aquí no se convierte audio. */
    private class NoOpWorkScheduler : WorkScheduler {
        override suspend fun enqueueUnique(name: String, request: OneTimeWorkRequest) = Unit

        override suspend fun cancelAllByTag(tag: String) = Unit

        override fun workInfosFlow(tags: List<String>): Flow<List<WorkInfo>> = flowOf(emptyList())
    }

    private companion object {
        const val TEST_STORAGE = "conversion-wiring-test"
        const val INPUT_NAME = "conversion-wiring-input.epub"
        const val FIRST_CHAPTER = 0
        const val LAST_CHAPTER = 2
        const val TIMEOUT_MS = 30_000L

        val CHAPTERS = listOf(
            listOf("Texto del capítulo 1."),
            listOf("Texto del capítulo 2."),
            listOf("Texto del capítulo 3."),
        )
    }
}
