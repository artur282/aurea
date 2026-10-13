package com.artur282.audilibros.gutendex

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.artur282.audilibros.core.online.LibroGutendex
import com.artur282.audilibros.descargas.FaseDeDescarga
import com.artur282.audilibros.descargas.ProgresoDeDescarga
import com.artur282.audilibros.ui.theme.AudilibrosTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Contrato de [ContenidoGutenberg]: la búsqueda pinta los resultados, pulsar
 * «Descargar EPUB» entrega el libro, un libro sin EPUB se ve como «Sin EPUB» y
 * no se puede descargar, la tarjeta de progreso enseña los bytes, «Cargar más»
 * pide la siguiente página y un fallo se pinta con «Reintentar» que reintenta
 * la descarga (no la búsqueda).
 */
@RunWith(AndroidJUnit4::class)
class PantallaGutenbergTest {

    @get:Rule
    val compose = createComposeRule()

    @Test
    fun pulsarDescargarEpubEntregaElLibro() {
        var descargado: LibroGutendex? = null

        montar(estadoConResultado()) { onDescargar = { descargado = it } }

        compose.onNodeWithTag(TAG_DESCARGAR_EPUB).performClick()

        assertEquals(LIBRO, descargado)
    }

    @Test
    fun unLibroSinEpubNoSePuedeDescargar() {
        montar(estadoConResultado(), libro = LIBRO.copy(epubUrl = null))

        compose.onNodeWithText("Sin EPUB").assertIsDisplayed()
        compose.onNodeWithTag(TAG_DESCARGAR_EPUB).assertIsNotEnabled()
    }

    @Test
    fun elProgresoDeDescargaMuestraBytesYTotal() {
        montar(
            estadoConResultado(
                descargando = ProgresoDeDescarga(LIBRO.titulo, FaseDeDescarga.DESCARGANDO, 10, 100),
            ),
        )

        compose.onNodeWithText("Descargando «${LIBRO.titulo}»…").assertIsDisplayed()
        compose.onNodeWithText("10 B de 100 B").assertIsDisplayed()
    }

    @Test
    fun unErrorDeDescargaSeVeYPermiteReintentarLaDescarga() {
        var reintentos = 0
        var busquedas = 0

        montar(
            estadoConResultado(
                error = "Este libro no ofrece EPUB",
                errorDeDescarga = true,
            ),
        ) {
            onReintentarDescarga = { reintentos++ }
            onBuscar = { busquedas++ }
        }

        compose.onAllNodesWithText("Este libro no ofrece EPUB")
            .onFirst()
            .assertIsDisplayed()
        compose.onAllNodesWithText("Reintentar").onFirst().performClick()

        assertEquals(1, reintentos)
        assertEquals(0, busquedas)
    }

    @Test
    fun cargarMasPideLaSiguientePagina() {
        var cargas = 0

        montar(estadoConResultado(siguiente = SIGUIENTE)) { onCargarMas = { cargas++ } }

        compose.onNodeWithTag(TAG_CARGAR_MAS).performClick()

        assertEquals(1, cargas)
    }

    private class Callbacks {
        var onDescargar: (LibroGutendex) -> Unit = {}
        var onBuscar: () -> Unit = {}
        var onReintentarDescarga: () -> Unit = {}
        var onCargarMas: () -> Unit = {}
    }

    private fun montar(
        state: GutenbergUiState,
        libro: LibroGutendex = LIBRO,
        configurar: Callbacks.() -> Unit = {},
    ) {
        val callbacks = Callbacks().apply(configurar)
        compose.setContent {
            AudilibrosTheme {
                ContenidoGutenberg(
                    state = state.copy(seleccionado = libro, resultados = listOf(libro)),
                    onConsulta = {},
                    onTema = {},
                    onIdioma = {},
                    onOrden = {},
                    onBuscar = callbacks.onBuscar,
                    onCargarMas = callbacks.onCargarMas,
                    onDescargar = callbacks.onDescargar,
                    onReintentarDescarga = callbacks.onReintentarDescarga,
                    onCancelarDescarga = {},
                    onGuardarEn = {},
                    onInformeVisto = {},
                    onDescartarAviso = {},
                )
            }
        }
    }

    private fun estadoConResultado(
        descargando: ProgresoDeDescarga? = null,
        error: String? = null,
        errorDeDescarga: Boolean = false,
        siguiente: String? = null,
    ) = GutenbergUiState(
        consulta = "quijote",
        resultados = listOf(LIBRO),
        seleccionado = LIBRO,
        siguiente = siguiente,
        descargando = descargando,
        error = error,
        errorDeDescarga = errorDeDescarga,
    )

    private companion object {
        const val SIGUIENTE = "https://gutendex.com/books/?languages=es&page=2"

        val LIBRO = LibroGutendex(
            id = 2000,
            titulo = "Don Quijote de la Mancha",
            autores = listOf("Miguel de Cervantes Saavedra"),
            temas = listOf("Novela"),
            idiomas = listOf("es"),
            descargas = 45678,
            epubUrl = "https://www.gutenberg.org/ebooks/2000.epub3.images",
            htmlUrl = null,
            txtUrl = null,
        )
    }
}
