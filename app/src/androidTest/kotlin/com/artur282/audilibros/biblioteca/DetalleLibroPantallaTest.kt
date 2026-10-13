package com.artur282.audilibros.biblioteca

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.work.OneTimeWorkRequest
import androidx.work.WorkInfo
import com.artur282.audilibros.AudilibrosApp
import com.artur282.audilibros.conversion.ConversionQueue
import com.artur282.audilibros.conversion.WorkScheduler
import com.artur282.audilibros.data.BookmarkEntity
import com.artur282.audilibros.data.NewBook
import com.artur282.audilibros.data.NewChapter
import com.artur282.audilibros.data.settings.ThemeMode
import com.artur282.audilibros.ui.theme.AudilibrosTheme
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Contrato visual de [PantallaDetalleLibro] con la base de datos real de la
 * app: metadatos, lista de capítulos con su estado, la hoja de edición, el
 * botón de continuar por el progreso real y la hoja de marcadores. La
 * reproducción no se ejerce; el «Más» sólo confirma el borrado.
 *
 * Usa un [WorkScheduler] de juguete para no inicializar WorkManager: la cola
 * real ya tiene sus tests de cableado. Ejecutado en el S23 (ola final, fase 7).
 */
@RunWith(AndroidJUnit4::class)
class DetalleLibroPantallaTest {

    @get:Rule
    val compose = createComposeRule()

    private val app = ApplicationProvider.getApplicationContext<AudilibrosApp>()

    private var reproduciendo = false
    private var leido = false

    @Before
    fun sembrar() {
        runBlocking {
            app.books.insertImported(
                NewBook(
                    id = BOOK_ID,
                    title = TITULO,
                    author = "Jorge Luis Borges",
                    series = "Clásicos",
                    seriesIndex = 2,
                    language = "es",
                    sourcePath = "sources/$BOOK_ID.epub",
                    chapters = listOf(
                        NewChapter(index = 0, title = "El Sur", charCount = 100),
                        NewChapter(index = 1, title = "El Aleph", charCount = 200),
                    ),
                ),
            )
            app.conversionJobs.enqueueAll(BOOK_ID, listOf(0))
            app.conversionJobs.markRunning(BOOK_ID, 0)
            app.conversionJobs.markDone(
                BOOK_ID,
                0,
                audioPath = "audio/$BOOK_ID/0.ogg",
                sidecarPath = "audio/$BOOK_ID/0.json",
            )
            app.progress.save(
                bookId = BOOK_ID,
                chapterIndex = 0,
                sentenceIndex = 2,
                positionMs = 65_000,
            )
        }
        val queue = ConversionQueue(app.conversionJobs, SchedulerNoOp, CoroutineScope(Dispatchers.Default))
        val detalle = DetalleLibroViewModel(
            bookId = BOOK_ID,
            books = app.books,
            chapters = app.chapters,
            jobs = app.conversionJobs,
            progress = app.progress,
            queue = queue,
            voices = app.voices,
            cleaner = app.bookDataCleaner,
        )
        val editar = EditarMetadatosViewModel(BOOK_ID, app.books, app.collections)

        compose.setContent {
            AudilibrosTheme(themeMode = ThemeMode.OSCURO) {
                PantallaDetalleLibro(
                    viewModel = detalle,
                    editar = editar,
                    marcadores = listOf(marcadorDeEjemplo()),
                    onBorrarMarcador = {},
                    onActualizarNota = { _, _ -> },
                    onVolver = {},
                    onReproducir = { reproduciendo = true },
                    onLeer = { leido = true },
                    onAbrirMarcador = {},
                )
            }
        }
        compose.waitUntil(TIMEOUT) {
            compose.onAllNodesWithText("Anclar").fetchSemanticsNodes().isNotEmpty()
        }
    }

    @Test
    fun muestraMetadatosYListaDeCapitulosConSuEstado() {
        compose.onNodeWithText(TITULO).assertIsDisplayed()
        compose.onNodeWithText("Jorge Luis Borges").assertIsDisplayed()
        compose.onNodeWithText("Clásicos · Vol. 2").assertIsDisplayed()

        compose.waitUntil(TIMEOUT) {
            compose.onAllNodesWithText(TEXTO_CAPITULOS_LISTOS).fetchSemanticsNodes().isNotEmpty()
        }
        val lista = compose.onNodeWithTag(TAG_DETALLE_LIBRO)
        lista.performScrollToNode(hasText(TEXTO_CAPITULOS_LISTOS))
        compose.onNodeWithText(TEXTO_CAPITULOS_LISTOS).assertIsDisplayed()

        lista.performScrollToNode(hasText("1. El Sur"))
        compose.onNodeWithText("1. El Sur").assertIsDisplayed()
        lista.performScrollToNode(hasText("2. El Aleph"))
        compose.onNodeWithText("2. El Aleph").assertIsDisplayed()
    }

    @Test
    fun elBotonPrincipalContinuaPorDondeIba() {
        compose.onNodeWithText("Continuar en capítulo 1 · 1:05").assertIsDisplayed()

        compose.onNodeWithText("Continuar en capítulo 1 · 1:05").performClick()

        assertTrue(reproduciendo)
    }

    @Test
    fun abrirMarcadoresMuestraLaListaDelLibro() {
        compose.onNodeWithContentDescription("Marcadores").performClick()

        compose.onNodeWithText("Marcadores del libro").assertIsDisplayed()
        compose.onNodeWithText("Capítulo 1 · 0:30").assertIsDisplayed()
    }

    @Test
    fun abrirEditarMuestraElFormularioConLaNotaDeImportacion() {
        compose.onNodeWithContentDescription("Editar").performClick()

        compose.onNodeWithText("Título de la obra").assertIsDisplayed()
        compose.onNodeWithText("Autor / Creador principal").assertIsDisplayed()
        compose.onNodeWithText("Etiquetas").assertIsDisplayed()
        compose.onNodeWithText("Colecciones").assertIsDisplayed()
    }

    @Test
    fun elBotonLeerAbreElModoLectorYSePuedeGuardarCopiaDelOrigen() {
        compose.onNodeWithText("Leer").assertIsDisplayed()
        compose.onNodeWithText("Guardar copia en…").assertIsDisplayed()

        compose.onNodeWithText("Leer").performClick()

        assertTrue(leido)
    }

    @Test
    fun borrarDatosSeConfirmaAntesDeEjecutar() {
        compose.onNodeWithContentDescription("Más").performClick()
        compose.onNodeWithText("Borrar datos del libro").performClick()

        compose.onNodeWithText("Se borrarán", substring = true).assertIsDisplayed()
        compose.onNodeWithText("Cancelar").performClick()
        compose.onNodeWithText(TITULO).assertIsDisplayed()
    }

    private fun marcadorDeEjemplo() = BookmarkEntity(
        id = 1L,
        bookId = BOOK_ID,
        chapterIndex = 0,
        sentenceIndex = 2,
        positionMs = 30_000,
        note = "Volver aquí",
        createdAt = 1L,
    )

    private object SchedulerNoOp : WorkScheduler {
        override suspend fun enqueueUnique(name: String, request: OneTimeWorkRequest) = Unit

        override suspend fun cancelAllByTag(tag: String) = Unit

        override fun workInfosFlow(tags: List<String>): Flow<List<WorkInfo>> =
            MutableStateFlow(emptyList())
    }

    private companion object {
        const val BOOK_ID = "libro-detalle-ui"
        const val TITULO = "Ficciones"
        const val TEXTO_CAPITULOS_LISTOS = "1 de 2 capítulos listos"
        const val TIMEOUT = 10_000L
    }
}
