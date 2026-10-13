package com.artur282.audilibros.colecciones

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.artur282.audilibros.data.AudilibrosDatabase
import com.artur282.audilibros.data.BookRepository
import com.artur282.audilibros.data.CollectionRepository
import com.artur282.audilibros.data.NewBook
import com.artur282.audilibros.ui.theme.AudilibrosTheme
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Contrato de la pantalla Colecciones y Etiquetas (fase 8): crear una
 * colección la lista con su recuento, crear una etiqueta la lista en su pestaña
 * y la pestaña de series agrupa los libros con serie declarada.
 */
@RunWith(AndroidJUnit4::class)
class PantallaColeccionesTest {

    @get:Rule
    val compose = createComposeRule()

    private lateinit var database: AudilibrosDatabase
    private lateinit var viewModel: ColeccionesViewModel

    @Before
    fun montar() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        database = Room.inMemoryDatabaseBuilder(context, AudilibrosDatabase::class.java).build()
        viewModel = ColeccionesViewModel(
            collections = CollectionRepository(database.collectionDao()),
            books = BookRepository(database.bookDao()),
        )
        compose.setContent {
            AudilibrosTheme {
                PantallaColecciones(viewModel = viewModel)
            }
        }
    }

    @After
    fun cerrarBaseDeDatos() {
        database.close()
    }

    @Test
    fun crearColeccionLaListaConSuRecuento() {
        compose.onNodeWithText("Sin colecciones").assertIsDisplayed()

        compose.onNodeWithText("Nueva colección").performClick()
        compose.onNodeWithTag(TAG_CAMPO_NOMBRE).performTextInput("Clásicos")
        compose.onNodeWithText("Crear").performClick()

        compose.waitUntil(TIMEOUT) { viewModel.uiState.value.colecciones.isNotEmpty() }
        compose.onNodeWithText("Clásicos").assertIsDisplayed()
        compose.onNodeWithText("0 libros").assertIsDisplayed()
    }

    @Test
    fun crearEtiquetaLaListaEnSuPestana() {
        compose.onNodeWithText("Etiquetas").performClick()
        compose.onNodeWithText("Sin etiquetas").assertIsDisplayed()

        compose.onNodeWithText("Nueva etiqueta").performClick()
        compose.onNodeWithTag(TAG_CAMPO_NOMBRE).performTextInput("Favoritos")
        compose.onNodeWithText("Crear").performClick()

        compose.waitUntil(TIMEOUT) { viewModel.uiState.value.etiquetas.isNotEmpty() }
        compose.onNodeWithText("Favoritos").assertIsDisplayed()
    }

    @Test
    fun laPestanaDeSeriesAgrupaLosLibrosConSerie() {
        runBlocking {
            BookRepository(database.bookDao()).insertImported(
                NewBook(
                    id = "legion",
                    title = "Legion",
                    author = "Dan Abnett",
                    series = "Horus Heresy",
                    seriesIndex = 7,
                    sourcePath = "sources/legion.epub",
                ),
            )
        }

        compose.onNodeWithText("Series").performClick()
        compose.waitUntil(TIMEOUT) { viewModel.uiState.value.series.isNotEmpty() }
        compose.onNodeWithText("Horus Heresy").assertIsDisplayed()
        compose.onNodeWithText("1 libro").assertIsDisplayed()
        assertEquals("Horus Heresy", viewModel.uiState.value.series.single().nombre)
    }

    private companion object {
        const val TIMEOUT = 10_000L
    }
}
