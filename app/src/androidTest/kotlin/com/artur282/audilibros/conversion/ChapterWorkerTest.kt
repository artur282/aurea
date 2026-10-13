package com.artur282.audilibros.conversion

import android.content.Context
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.work.ListenableWorker
import com.artur282.audilibros.core.model.Utterance
import com.artur282.audilibros.data.AudilibrosDatabase
import com.artur282.audilibros.data.ChapterEntity
import com.artur282.audilibros.data.ConversionJobRepository
import com.artur282.audilibros.data.JobState
import java.io.File
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Conversión real de un capítulo mínimo (3 frases) con la voz provisionada:
 * el Worker publica audio + sidecar, deja la fila en `DONE` con las rutas y
 * salta un capítulo ya terminado sin leer siquiera su fuente.
 */
@RunWith(AndroidJUnit4::class)
class ChapterWorkerTest {

    private val context: Context = InstrumentationRegistry.getInstrumentation().targetContext
    private lateinit var database: AudilibrosDatabase
    private lateinit var repository: ConversionJobRepository
    private lateinit var storage: ConversionStorage

    @Before
    fun setUp() {
        val (openedDatabase, openedRepository) = ConversionTestSupport.openRepository(context)
        database = openedDatabase
        repository = openedRepository
        storage = ConversionTestSupport.storage(context, TEST_STORAGE)
    }

    @After
    fun tearDown() {
        database.close()
    }

    @Test
    fun convierteElCapituloDeTresFrasesYLoDejaDoneConSusFicheros() = runBlocking {
        ConversionTestSupport.assumeVoiceProvisioned(context)
        val utterances = ConversionTestSupport.threeUtterances()
        assertEquals(3, utterances.size)
        database.chapterDao().insertAll(
            listOf(
                ChapterEntity(
                    bookId = ConversionTestSupport.BOOK_ID,
                    index = ConversionTestSupport.CHAPTER_INDEX,
                    title = "Uno",
                    charCount = 100,
                ),
            ),
        )
        repository.enqueue(ConversionTestSupport.BOOK_ID, ConversionTestSupport.CHAPTER_INDEX)
        val worker = ConversionTestSupport.buildWorker(context, dependenciesWith(utterances))

        assertEquals(ListenableWorker.Result.success(), worker.doWork())

        val stored = repository.find(
            ConversionTestSupport.BOOK_ID,
            ConversionTestSupport.CHAPTER_INDEX,
        )!!
        assertEquals(JobState.DONE, stored.state)
        assertEquals(100, stored.progress)
        assertEquals(1, stored.attempts)
        val audio = File(stored.audioPath!!)
        val sidecar = File(stored.sidecarPath!!)
        assertTrue("No se publicó el audio en ${audio.absolutePath}", audio.isFile)
        assertTrue("El audio quedó vacío", audio.length() > 0)
        assertTrue("No se publicó el sidecar en ${sidecar.absolutePath}", sidecar.isFile)
        assertEquals(3, JSONObject(sidecar.readText()).getJSONArray("utterances").length())
        assertFalse("Quedó un .part tras publicar", File("${audio.path}.part").exists())
        assertEquals(
            JSONObject(sidecar.readText()).getLong("durationMs"),
            database.chapterDao().forBook(ConversionTestSupport.BOOK_ID).single().durationMs,
        )
    }

    @Test
    fun unCapituloYaTerminadoSeSaltaSinLeerLaFuenteNiTocarLaFila() = runBlocking {
        val bookId = ConversionTestSupport.BOOK_ID
        val chapterIndex = ConversionTestSupport.CHAPTER_INDEX
        repository.enqueue(bookId, chapterIndex)
        repository.markRunning(bookId, chapterIndex)
        repository.markDone(bookId, chapterIndex, "/audio/previo.ogg", "/audio/previo.json")
        val before = repository.find(bookId, chapterIndex)!!
        val worker = ConversionTestSupport.buildWorker(
            context,
            ConversionDependencies(
                jobs = repository,
                chapters = { _, _ -> error("No debe leerse la fuente de un capítulo ya terminado") },
                storage = storage,
            ),
        )

        assertEquals(ListenableWorker.Result.success(), worker.doWork())

        assertEquals(before, repository.find(bookId, chapterIndex))
    }

    @Test
    fun cancelarDuranteLaConversionDevuelveElCapituloAPendienteYSinPart() = runBlocking {
        ConversionTestSupport.assumeVoiceProvisioned(context)
        val bookId = ConversionTestSupport.BOOK_ID
        val chapterIndex = ConversionTestSupport.CHAPTER_INDEX
        repository.enqueue(bookId, chapterIndex)
        val worker = ConversionTestSupport.buildWorker(
            context,
            ConversionDependencies(
                jobs = repository,
                chapters = { _, _ -> ConversionTestSupport.threeUtterances() },
                storage = storage,
            ),
        )

        val conversion = launch { worker.doWork() }
        waitForPart(bookId)
        conversion.cancel()
        conversion.join()

        val stored = repository.find(bookId, chapterIndex)!!
        assertEquals(JobState.PENDING, stored.state)
        assertEquals(0, stored.progress)
        assertFalse("Quedó un .part tras cancelar", anyPart(bookId))
    }

    @Test
    fun unCapituloSinFrasesNoSePublicaYQuedaFailedConSinTexto() = runBlocking {
        val bookId = ConversionTestSupport.BOOK_ID
        val chapterIndex = ConversionTestSupport.CHAPTER_INDEX
        File(storage.audioRoot, bookId).deleteRecursively()
        repository.enqueue(bookId, chapterIndex)
        val worker = ConversionTestSupport.buildWorker(
            context,
            ConversionDependencies(
                jobs = repository,
                chapters = { _, _ -> emptyList() },
                storage = storage,
            ),
        )

        assertEquals(ListenableWorker.Result.failure(), worker.doWork())

        val stored = repository.find(bookId, chapterIndex)!!
        assertEquals(JobState.FAILED, stored.state)
        assertTrue(
            "El motivo del fallo debe dejar claro que no hay texto: ${stored.error}",
            stored.error!!.contains("sin texto"),
        )
        assertFalse("Quedó audio de un capítulo sin texto", anyOutput(bookId))
        assertFalse(
            "Quedó un .part de un capítulo sin texto",
            File(storage.audioRoot, bookId).listFiles().orEmpty().any { it.name.endsWith(PART_SUFFIX) },
        )
    }

    @Test
    fun unaFuenteQueFallaDejaLaFilaFailedConElError() = runBlocking {
        val bookId = ConversionTestSupport.BOOK_ID
        val chapterIndex = ConversionTestSupport.CHAPTER_INDEX
        repository.enqueue(bookId, chapterIndex)
        val worker = ConversionTestSupport.buildWorker(
            context,
            ConversionDependencies(
                jobs = repository,
                chapters = { _, _ -> error("la fuente del capítulo está corrupta") },
                storage = storage,
            ),
        )

        assertEquals(ListenableWorker.Result.failure(), worker.doWork())

        val stored = repository.find(bookId, chapterIndex)!!
        assertEquals(JobState.FAILED, stored.state)
        assertTrue(
            "El error del fallo no quedó guardado en la fila: ${stored.error}",
            stored.error!!.contains("la fuente del capítulo está corrupta"),
        )
    }

    private suspend fun waitForPart(bookId: String) {
        withTimeout(PART_TIMEOUT_MS) {
            while (!anyPart(bookId)) delay(POLL_MS)
        }
    }

    private fun anyPart(bookId: String): Boolean =
        File(storage.audioRoot, bookId).listFiles()
            .orEmpty()
            .any { it.name.endsWith(PART_SUFFIX) }

    private fun anyOutput(bookId: String): Boolean =
        File(storage.audioRoot, bookId).listFiles()
            .orEmpty()
            .any { !it.name.endsWith(PART_SUFFIX) }

    private fun dependenciesWith(utterances: List<Utterance>): ConversionDependencies =
        ConversionDependencies(
            jobs = repository,
            chapters = { _, _ -> utterances },
            storage = storage,
            recordDuration = { bookId, chapterIndex, durationMs ->
                database.chapterDao().setDuration(bookId, chapterIndex, durationMs)
            },
        )

    private companion object {
        const val TEST_STORAGE = "conversion-worker-test"
        const val PART_SUFFIX = ".part"
        const val PART_TIMEOUT_MS = 120_000L
        const val POLL_MS = 50L
    }
}
