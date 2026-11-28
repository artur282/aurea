package com.artur282.audilibros.biblioteca

import android.net.Uri
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.work.OneTimeWorkRequest
import androidx.work.WorkInfo
import com.artur282.audilibros.conversion.ConversionQueue
import com.artur282.audilibros.conversion.WorkScheduler
import com.artur282.audilibros.data.AudilibrosDatabase
import com.artur282.audilibros.data.BookRepository
import com.artur282.audilibros.data.BookSort
import com.artur282.audilibros.data.ChapterEntity
import com.artur282.audilibros.data.ChapterRepository
import com.artur282.audilibros.data.ConversionJobRepository
import com.artur282.audilibros.data.ListeningSessionRepository
import com.artur282.audilibros.data.NewBook
import com.artur282.audilibros.data.NewChapter
import com.artur282.audilibros.data.ProgressEntity
import com.artur282.audilibros.ui.theme.AudilibrosTheme
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Contrato de la pantalla con Room en memoria: la rejilla lista las filas (42),
 * la búsqueda responde por SQL en menos de un segundo y cambiar de orden no
 * recrea la pantalla. Escrito, no ejecutado en esta tarea (la oleada final corre
 * los instrumentados).
 */
@RunWith(AndroidJUnit4::class)
class BibliotecaPantallaTest {

    @get:Rule
    val compose = createComposeRule()

    private lateinit var database: AudilibrosDatabase
    private lateinit var books: BookRepository
    private lateinit var queue: ConversionQueue
    private lateinit var viewModel: BibliotecaViewModel

    private var reproducido: String? = null

    @Before
    fun montarLaBiblioteca() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        database = Room.inMemoryDatabaseBuilder(context, AudilibrosDatabase::class.java).build()
        books = BookRepository(database.bookDao())
        queue = ConversionQueue(
            ConversionJobRepository(database.conversionJobDao()),
            SchedulerSinTrabajos,
            CoroutineScope(SupervisorJob() + Dispatchers.Default),
        )
        viewModel = BibliotecaViewModel(
            books = books,
            importador = ImportadorSinEfecto,
            queue = queue,
            chapters = ChapterRepository(database.chapterDao()),
            sesiones = ListeningSessionRepository(database.listeningSessionDao()),
        )
        compose.setContent {
            AudilibrosTheme {
                PantallaBiblioteca(
                    viewModel = viewModel,
                    onAbrirDetalle = {},
                    onReproducir = { reproducido = it },
                    buscadorVisible = true,
                )
            }
        }
    }

    @After
    fun cerrarBaseDeDatos() {
        database.close()
    }

    @Test
    fun lasCuarentaYDosFilasSeListanYLaBusquedaTardaMenosDeUnSegundo() {
        runBlocking { insertar(42) }
        esperarFilas(42)

        compose.onNodeWithTag(TAG_REJILLA).performScrollToNode(hasText("Libro 42"))
        compose.onNodeWithText("Libro 42").assertIsDisplayed()

        compose.onNodeWithTag(TAG_CAMPO_BUSQUEDA).performTextInput("Libro 42")
        val inicio = System.currentTimeMillis()
        esperarFilas(1)
        val milisegundos = System.currentTimeMillis() - inicio

        assertTrue("La búsqueda tardó $milisegundos ms", milisegundos < 1_000)
        assertEquals("Libro 42", viewModel.uiState.value.books.single().book.title)
    }

    @Test
    fun cambiarDeOrdenNoRecreaLaPantalla() {
        runBlocking { insertar(3) }
        esperarFilas(3)

        compose.onNodeWithTag(TAG_CAMPO_BUSQUEDA).performTextInput("Libro")
        compose.onNodeWithContentDescription("Orden").performClick()
        compose.onNodeWithText("Título").performClick()
        compose.waitUntil(TIMEOUT) { viewModel.uiState.value.sort == BookSort.TITLE }

        compose.onNodeWithTag(TAG_CAMPO_BUSQUEDA).assertTextContains("Libro")
        assertEquals("Libro 01", viewModel.uiState.value.books.first().book.title)
        assertEquals(3, viewModel.uiState.value.books.size)
    }

    @Test
    fun laBibliotecaVaciaOfreceImportarYNoBuscarOnline() {
        compose.waitUntil(TIMEOUT) { !viewModel.uiState.value.loading }

        compose.onNodeWithText("Importar primer libro").assertIsDisplayed()
        compose.onNodeWithTag(TAG_CAMPO_BUSQUEDA).assertIsDisplayed()
        compose.onNodeWithText("Buscar en Gutenberg").assertDoesNotExist()
    }

    @Test
    fun elFabAbreLaHojaConLasDosOpcionesLocalesDeImportacion() {
        compose.waitUntil(TIMEOUT) { !viewModel.uiState.value.loading }

        compose.onNodeWithText("Importar").performClick()

        compose.onNodeWithText("Elegir archivos").assertIsDisplayed()
        compose.onNodeWithText("Escanear carpeta").assertIsDisplayed()
        compose.onNodeWithText("Buscar en Gutenberg").assertDoesNotExist()
    }

    @Test
    fun unaBusquedaSinResultadosLoDiceYMantieneElCampoParaCorregirla() {
        runBlocking { insertar(1) }
        esperarFilas(1)

        compose.onNodeWithTag(TAG_CAMPO_BUSQUEDA).performTextInput("zzz")
        compose.waitUntil(TIMEOUT) { viewModel.uiState.value.sinResultados }

        compose.onNodeWithText("Sin resultados").assertIsDisplayed()
        compose.onNodeWithTag(TAG_CAMPO_BUSQUEDA).assertIsDisplayed()
        compose.onNodeWithText("Limpiar búsqueda").performClick()
        compose.waitUntil(TIMEOUT) { viewModel.uiState.value.query.isEmpty() }
    }

    @Test
    fun elCarruselUsaElProgresoRealYAbraElReproductor() {
        runBlocking {
            insertar(1)
            database.chapterDao().insertAll(
                listOf(ChapterEntity("libro-01", 1, "Dos", charCount = 100, durationMs = 500_000)),
            )
            database.progressDao().upsert(
                ProgressEntity(
                    bookId = "libro-01",
                    chapterIndex = 1,
                    sentenceIndex = 3,
                    positionMs = 65_000,
                    updatedAt = 9L,
                ),
            )
        }
        compose.waitUntil(TIMEOUT) { viewModel.uiState.value.continuarEscuchando.isNotEmpty() }

        compose.onNodeWithText("Cap. 2 · 13 %").assertIsDisplayed()
        compose.onNodeWithText("Cap. 2 · 13 %").performClick()

        compose.waitUntil(TIMEOUT) { reproducido == "libro-01" }
    }

    @Test
    fun laPulsacionLargaEntraEnSeleccionYConvertirEncolaLosElegidos() {
        runBlocking { insertar(2) }
        esperarFilas(2)

        compose.onNodeWithText("Libro 01").performTouchInput { longClick() }
        compose.onNodeWithTag(TAG_BARRA_SELECCION).assertIsDisplayed()
        compose.onNodeWithText("1 seleccionado").assertIsDisplayed()

        compose.onNodeWithText("Libro 02").performClick()
        compose.onNodeWithText("2 seleccionados").assertIsDisplayed()

        compose.onNodeWithText("Convertir").performClick()
        compose.waitUntil(TIMEOUT) { viewModel.uiState.value.seleccion.isEmpty() }

        val resumenes = runBlocking { database.conversionJobDao().observeSummaries().first() }
        assertEquals(setOf("libro-01", "libro-02"), resumenes.map { it.bookId }.toSet())
        assertTrue("Cada libro encola su único capítulo", resumenes.all { it.pending == 1 })
    }

    private fun esperarFilas(cantidad: Int) {
        compose.waitUntil(TIMEOUT) { viewModel.uiState.value.books.size == cantidad }
    }

    private suspend fun insertar(cantidad: Int) {
        repeat(cantidad) { indice ->
            val numero = indice + 1
            books.insertImported(
                NewBook(
                    id = "libro-%02d".format(numero),
                    title = "Libro %02d".format(numero),
                    author = "Autor %02d".format(numero),
                    sourcePath = "sources/libro-%02d.epub".format(numero),
                    chapters = listOf(
                        NewChapter(index = 0, title = "Capítulo", charCount = 100),
                    ),
                ),
            )
        }
    }

    private object ImportadorSinEfecto : ImportadorBiblioteca {
        override suspend fun importar(
            uris: List<Uri>,
            onProgress: (ImportProgress) -> Unit,
        ): ImportReport = ImportReport(emptyList(), emptyList(), emptyList())

        override suspend fun importarCarpeta(
            treeUri: Uri,
            onProgress: (ImportProgress) -> Unit,
        ): ImportReport = ImportReport(emptyList(), emptyList(), emptyList())
    }

    /** Planificador mudo: la pantalla no programa trabajo real en este test. */
    private object SchedulerSinTrabajos : WorkScheduler {
        override suspend fun enqueueUnique(name: String, request: OneTimeWorkRequest) = Unit

        override suspend fun cancelAllByTag(tag: String) = Unit

        override fun workInfosFlow(tags: List<String>): Flow<List<WorkInfo>> =
            MutableStateFlow(emptyList())
    }

    private companion object {
        const val TIMEOUT = 10_000L
    }
}
