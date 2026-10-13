package com.artur282.audilibros.conversion

import android.content.Context
import android.os.Build
import androidx.concurrent.futures.CallbackToFutureAdapter
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.work.ForegroundInfo
import androidx.work.ForegroundUpdater
import androidx.work.ListenableWorker
import androidx.work.testing.TestListenableWorkerBuilder
import androidx.work.workDataOf
import com.artur282.audilibros.core.model.Utterance
import com.artur282.audilibros.data.AudilibrosDatabase
import com.artur282.audilibros.data.ConversionJobRepository
import com.artur282.audilibros.data.JobState
import com.google.common.util.concurrent.ListenableFuture
import java.util.UUID
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Contrato del primer plano de [ChapterWorker] sin el servicio real: se
 * sustituye el `ForegroundUpdater` de WorkManager por uno que apunta los
 * avisos y puede fallar a voluntad.
 *
 * - el capítulo entra en primer plano **antes** de leer la fuente, para no
 *   abrir ventanas sin FGS;
 * - si el sistema bloquea el arranque (Android 12+, app en segundo plano), el
 *   capítulo queda `FAILED` con un motivo accionable y la fuente no se toca.
 */
@RunWith(AndroidJUnit4::class)
class ChapterWorkerForegroundTest {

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
    fun entraEnPrimerPlanoAntesDeLeerLaFuenteYFallaLimpioSinTexto() = runBlocking {
        val events = mutableListOf<String>()
        repository.enqueue(ConversionTestSupport.BOOK_ID, ConversionTestSupport.CHAPTER_INDEX)
        val worker = worker(
            updater = RecordingForegroundUpdater(events),
            chapters = { _, _ ->
                events += EVENT_SOURCE
                emptyList()
            },
        )

        assertEquals(ListenableWorker.Result.failure(), worker.doWork())

        assertEquals(listOf(EVENT_FOREGROUND, EVENT_SOURCE), events)
        val stored = repository.find(ConversionTestSupport.BOOK_ID, ConversionTestSupport.CHAPTER_INDEX)!!
        assertEquals(JobState.FAILED, stored.state)
        assertTrue(
            "El motivo debe seguir hablando de texto: ${stored.error}",
            stored.error!!.contains("sin texto"),
        )
    }

    @Test
    fun siElSistemaBloqueaElPrimerPlanoFallaConMotivoSinTocarLaFuente() = runBlocking {
        val events = mutableListOf<String>()
        val blocked: Throwable = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            android.app.ForegroundServiceStartNotAllowedException("background start not allowed")
        } else {
            IllegalStateException("background start not allowed")
        }
        repository.enqueue(ConversionTestSupport.BOOK_ID, ConversionTestSupport.CHAPTER_INDEX)
        val worker = worker(
            updater = RecordingForegroundUpdater(events, failure = blocked),
            chapters = { _, _ ->
                events += EVENT_SOURCE
                error("No debe leerse la fuente si no hay primer plano")
            },
        )

        assertEquals(ListenableWorker.Result.failure(), worker.doWork())

        assertEquals(listOf(EVENT_FOREGROUND), events)
        val stored = repository.find(ConversionTestSupport.BOOK_ID, ConversionTestSupport.CHAPTER_INDEX)!!
        assertEquals(JobState.FAILED, stored.state)
        assertTrue("El motivo debe hablar del primer plano: ${stored.error}", stored.error!!.contains("primer plano"))
        assertTrue("El motivo debe invitar a reintentar: ${stored.error}", stored.error!!.contains("reintent"))
        assertTrue(
            "El motivo debe conservar el error del sistema: ${stored.error}",
            stored.error!!.contains("background start not allowed"),
        )
    }

    private fun worker(
        updater: RecordingForegroundUpdater,
        chapters: suspend (String, Int) -> List<Utterance>,
    ): ChapterWorker =
        TestListenableWorkerBuilder<ChapterWorker>(context)
            .setInputData(
                workDataOf(
                    ChapterWorker.KEY_BOOK_ID to ConversionTestSupport.BOOK_ID,
                    ChapterWorker.KEY_CHAPTER_INDEX to ConversionTestSupport.CHAPTER_INDEX,
                ),
            )
            .setWorkerFactory(
                ChapterWorkerFactory(
                    ConversionDependencies(
                        jobs = repository,
                        chapters = chapters,
                        storage = storage,
                        engineFactory = { _ -> error("El motor no debe crearse en estos escenarios") },
                    ),
                ),
            )
            .setForegroundUpdater(updater)
            .build()

    /** Doble del actualizador de primer plano: apunta avisos y puede fallar. */
    private class RecordingForegroundUpdater(
        private val events: MutableList<String>,
        private val failure: Throwable? = null,
    ) : ForegroundUpdater {

        override fun setForegroundAsync(
            context: Context,
            id: UUID,
            foregroundInfo: ForegroundInfo,
        ): ListenableFuture<Void> {
            events += EVENT_FOREGROUND
            return CallbackToFutureAdapter.getFuture { completer ->
                failure?.let(completer::setException) ?: completer.set(null)
                "foreground-de-prueba"
            }
        }
    }

    private companion object {
        const val TEST_STORAGE = "conversion-worker-foreground-test"
        const val EVENT_FOREGROUND = "foreground"
        const val EVENT_SOURCE = "source"
    }
}
