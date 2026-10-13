package com.artur282.audilibros.ui

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.artur282.audilibros.AudilibrosApp
import com.artur282.audilibros.data.NewBook
import com.artur282.audilibros.data.settings.ThemeMode
import com.artur282.audilibros.gutendex.TAG_BUSQUEDA_GUTENBERG
import com.artur282.audilibros.ui.theme.AudilibrosTheme
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Contrato de navegación del shell: Biblioteca → Detalle (ruta `libro/{bookId}`)
 * y menú ⋮ → Voces/Ajustes, sin pestañas. Monta el shell aislado (sin
 * MainActivity) para no arrancar la cola de conversión. La Biblioteca es la
 * pantalla real (T4), así que el test sienta un libro en la base de datos de la
 * app antes de pulsar su tarjeta; el Detalle abre la edición de metadatos como
 * hoja (T5). Escrito, no ejecutado en esta tarea (la oleada final corre los
 * instrumentados).
 */
@RunWith(AndroidJUnit4::class)
class AudilibrosAppShellTest {

    @get:Rule
    val compose = createComposeRule()

    private val app = ApplicationProvider.getApplicationContext<AudilibrosApp>()

    private var temaElegido: ThemeMode? = null

    @Before
    fun montarElShell() {
        runBlocking {
            app.books.insertImported(libroDelShell())
            detenerReproduccionPrevia()
        }
        compose.setContent {
            AudilibrosTheme(themeMode = ThemeMode.OSCURO) {
                AudilibrosAppShell(
                    themeMode = ThemeMode.OSCURO,
                    onThemeModeChange = { temaElegido = it },
                )
            }
        }
    }

    /**
     * El proceso de test es el de la app: si otra clase dejó sonando el libro
     * de un test anterior, el mini-player aparecería y este contrato revisa
     * justo lo contrario. Se detiene y se vacía la cola antes de montar.
     */
    private suspend fun detenerReproduccionPrevia() {
        val conexion = app.playbackConnectionIfStarted ?: return
        val sonando = conexion.state.value.bookId ?: return
        conexion.stopIfCurrent(sonando)
    }

    @Test
    fun bibliotecaNavegaADetalleYDeAhiAEditarMetadatos() {
        compose.waitUntil(TIMEOUT) {
            compose.onAllNodesWithText(TITULO).fetchSemanticsNodes().isNotEmpty()
        }

        compose.onNodeWithText(TITULO).performClick()
        compose.onNodeWithText("Anclar").assertIsDisplayed()

        compose.onNodeWithContentDescription("Editar").performClick()
        compose.onNodeWithText("Título de la obra").assertIsDisplayed()
    }

    @Test
    fun sinNadaSonandoElMiniPlayerNoSePinta() {
        compose.waitUntil(TIMEOUT) {
            compose.onAllNodesWithText(TITULO).fetchSemanticsNodes().isNotEmpty()
        }

        compose.onNodeWithTag(TAG_MINI_PLAYER).assertDoesNotExist()
    }

    @Test
    fun elMenuDeMasOpcionesAbreVocesYAjustes() {
        compose.onNodeWithContentDescription("Más opciones").performClick()
        compose.onNodeWithText("Voces").performClick()
        compose.onNodeWithText("Importar voz").assertIsDisplayed()

        compose.onNodeWithContentDescription("Volver").performClick()
        compose.onNodeWithContentDescription("Más opciones").performClick()
        compose.onNodeWithText("Ajustes").performClick()
        compose.onNodeWithText("Versión", substring = true).performScrollTo().assertIsDisplayed()
    }

    @Test
    fun elMenuAbreGutenbergYSuBuscador() {
        compose.onNodeWithContentDescription("Más opciones").performClick()
        compose.onNodeWithText("Gutenberg").performClick()

        compose.onNodeWithTag(TAG_BUSQUEDA_GUTENBERG).assertIsDisplayed()
        compose.onNodeWithText("Busca un libro de dominio público").assertIsDisplayed()
    }

    @Test
    fun ajustesOfreceLosTresTemasYElModoAvanzado() {
        compose.onNodeWithContentDescription("Más opciones").performClick()
        compose.onNodeWithText("Ajustes").performClick()

        compose.onNodeWithText("Oscuro").assertIsDisplayed()
        compose.onNodeWithText("Claro").assertIsDisplayed()
        compose.onNodeWithText("Sistema").performClick()
        assertEquals(ThemeMode.SISTEMA, temaElegido)

        compose.onNodeWithText("Voz").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("Conversión").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun ajustesIncluyeLecturaYDescargas() {
        compose.onNodeWithContentDescription("Más opciones").performClick()
        compose.onNodeWithText("Ajustes").performClick()

        compose.onNodeWithText("LECTURA ACOMPAÑADA").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("14 sp").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("1,2").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("ALMACENAMIENTO Y DESCARGAS").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("Download/Audilibros", substring = true)
            .performScrollTo()
            .assertIsDisplayed()
    }

    @Test
    fun ajustesAbreElDiccionarioDePronunciacion() {
        compose.onNodeWithContentDescription("Más opciones").performClick()
        compose.onNodeWithText("Ajustes").performClick()

        compose.onNodeWithText("Diccionario de pronunciación").performScrollTo().performClick()

        compose.waitUntil(TIMEOUT) {
            compose.onAllNodesWithText("Reglas de pronunciación").fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithText("al reconvertir un capítulo", substring = true)
            .assertIsDisplayed()
    }

    private fun libroDelShell() = NewBook(
        id = LIBRO_ID,
        title = TITULO,
        author = "Autora de prueba",
        sourcePath = "sources/$LIBRO_ID.epub",
    )

    private companion object {
        const val LIBRO_ID = "libro-shell-test"
        const val TITULO = "Libro del shell"
        const val TIMEOUT = 10_000L
    }
}
