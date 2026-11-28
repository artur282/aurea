package com.artur282.audilibros.conversion

import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.work.OneTimeWorkRequest
import androidx.work.WorkInfo
import com.artur282.audilibros.data.AudilibrosDatabase
import com.artur282.audilibros.data.BookEntity
import com.artur282.audilibros.data.ChapterEntity
import com.artur282.audilibros.data.ConversionJobEntity
import com.artur282.audilibros.data.ConversionJobRepository
import com.artur282.audilibros.data.JobState
import com.artur282.audilibros.ui.theme.AudilibrosTheme
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Contrato de la cola global con Room en memoria: la cabecera «Cola activa (N)»
 * cuenta los trabajos, los títulos del `JOIN` se pintan con su estado y
 * «Vaciar completados» aparta de la lista un libro terminado.
 *
 * Escrito, no ejecutado en esta tarea (la oleada final corre los
 * instrumentados).
 */
@RunWith(AndroidJUnit4::class)
class ColaGlobalPantallaTest {

    @get:Rule
    val compose = createComposeRule()

    private lateinit var database: AudilibrosDatabase
    private lateinit var queue: ConversionQueue

    @Before
    fun montarLaCola() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        database = Room.inMemoryDatabaseBuilder(context, AudilibrosDatabase::class.java).build()
        val repository = ConversionJobRepository(database.conversionJobDao())
        queue = ConversionQueue(
            repository,
            SchedulerSinTrabajos,
            CoroutineScope(SupervisorJob() + Dispatchers.Default),
        )
        val viewModel = ColaGlobalViewModel(repository, queue)
        compose.setContent {
            AudilibrosTheme {
                PantallaColaGlobal(viewModel)
            }
        }
    }

    @After
    fun cerrarBaseDeDatos() {
        database.close()
    }

    @Test
    fun laColaActivaPintaTituloCapituloEstadoYAccion() {
        runBlocking {
            database.bookDao().insert(
                BookEntity(
                    id = "rayuela",
                    title = "Rayuela",
                    sourcePath = "sources/rayuela.epub",
                    addedAt = 0,
                ),
            )
            database.chapterDao().insertAll(listOf(ChapterEntity("rayuela", 0, "El tablero")))
            database.conversionJobDao().insertAll(
                listOf(
                    ConversionJobEntity(
                        bookId = "rayuela",
                        chapterIndex = 0,
                        state = JobState.RUNNING,
                        progress = 64,
                        updatedAt = 1,
                    ),
                ),
            )
        }

        compose.waitUntil(TIMEOUT) {
            compose.onAllNodesWithText("Cola activa (1)").fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithText("Cap. 1 — El tablero").assertIsDisplayed()
        compose.onNodeWithText("Convirtiendo 64 %").assertIsDisplayed()
        compose.onAllNodesWithText("Rayuela").assertCountEquals(2)
        compose.onNodeWithText("Pausar").assertIsDisplayed()
    }

    @Test
    fun vaciarCompletadosApartaElLibroTerminadoDeLaLista() {
        runBlocking {
            database.bookDao().insert(
                BookEntity(
                    id = "dune",
                    title = "Dune",
                    sourcePath = "sources/dune.epub",
                    addedAt = 0,
                ),
            )
            database.conversionJobDao().insertAll(
                listOf(
                    ConversionJobEntity(
                        bookId = "dune",
                        chapterIndex = 0,
                        state = JobState.DONE,
                        progress = 100,
                        audioPath = "/audio/dune-0.ogg",
                        sidecarPath = "/audio/dune-0.json",
                        updatedAt = 1,
                    ),
                ),
            )
        }

        compose.waitUntil(TIMEOUT) {
            compose.onAllNodesWithText("Vaciar completados").fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithText("No hay conversiones en curso. Encola libros desde la Biblioteca.")
            .assertIsDisplayed()

        compose.onNodeWithText("Vaciar completados").performClick()

        compose.waitUntil(TIMEOUT) {
            compose.onAllNodesWithText("Dune").fetchSemanticsNodes().isEmpty()
        }
    }

    /** Planificador mudo: la cola no debe programar trabajo real en el test. */
    private object SchedulerSinTrabajos : WorkScheduler {
        override suspend fun enqueueUnique(name: String, request: OneTimeWorkRequest) = Unit

        override suspend fun cancelAllByTag(tag: String) = Unit

        override fun workInfosFlow(tags: List<String>): Flow<List<WorkInfo>> =
            MutableStateFlow<List<WorkInfo>>(emptyList())
    }

    private companion object {
        const val TIMEOUT = 10_000L
    }
}
