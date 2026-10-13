package com.artur282.audilibros.lector

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.artur282.audilibros.data.settings.ThemeMode
import com.artur282.audilibros.ui.theme.AudilibrosTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Contrato visual del modo lectura sin ViewModel: cabecera con el capítulo,
 * párrafos visibles, chip «Escuchar desde aquí» por párrafo cuando el capítulo
 * tiene sidecar (estado `audioDisponible`), aviso honesto sin audio y la hoja
 * «Lectura» que cambia tamaño e interlineado.
 *
 * Escrito, no ejecutado en esta tarea: la oleada final corre los
 * instrumentados.
 */
@RunWith(AndroidJUnit4::class)
class PantallaLectorTest {

    @get:Rule
    val compose = createComposeRule()

    private val parrafosTocados = mutableListOf<Int>()
    private val tamanosElegidos = mutableListOf<Int>()
    private val interlineadosElegidos = mutableListOf<Float>()

    @Test
    fun elTextoDelCapituloSeVeConSuTituloYParrafos() {
        montar()

        compose.onNodeWithText("Capítulo 1: El Sur").assertIsDisplayed()
        compose.onNodeWithText("El universo es un libro").assertIsDisplayed()
        compose.onNodeWithText("La segunda página").assertIsDisplayed()
    }

    @Test
    fun unParrafoConSidecarOfreceEscucharDesdeAqui() {
        montar(estadoBase(audioDisponible = true))

        compose.onNodeWithTag(tagEscucharDesdeAqui(1)).performClick()

        assertEquals(listOf(1), parrafosTocados)
    }

    @Test
    fun sinAudioSeAvisaYNoHayChipDeEscucha() {
        montar()

        compose.onNodeWithText("Sin audio convertido", substring = true).assertIsDisplayed()
        compose.onNodeWithTag(tagEscucharDesdeAqui(0)).assertDoesNotExist()
    }

    @Test
    fun laHojaDeLecturaCambiaElTamanoYElInterlineado() {
        compose.setContent {
            AudilibrosTheme(themeMode = ThemeMode.OSCURO) {
                HojaLectura(
                    tamanoSp = 18,
                    interlineado = 1.6f,
                    onTamano = { tamanosElegidos += it },
                    onInterlineado = { interlineadosElegidos += it },
                    onCerrar = {},
                )
            }
        }

        compose.onNodeWithTag(tagChipTamano(20)).performClick()
        compose.onNodeWithTag(tagChipInterlineado(1.8f)).performClick()

        assertEquals(listOf(20), tamanosElegidos)
        assertEquals(listOf(1.8f), interlineadosElegidos)
    }

    private fun montar(state: LectorUiState = estadoBase()) {
        compose.setContent {
            AudilibrosTheme(themeMode = ThemeMode.OSCURO) {
                ContenidoLector(
                    state = state,
                    onParrafoTap = { parrafosTocados += it },
                    onAnterior = {},
                    onSiguiente = {},
                    onAbrirCapitulos = {},
                    onAbrirAjustes = {},
                )
            }
        }
    }

    private fun estadoBase(audioDisponible: Boolean = false) = LectorUiState(
        titulo = "Ficciones",
        capitulos = listOf(
            CapituloDeLectura(0, "Capítulo 1: El Sur", emptyList()),
            CapituloDeLectura(1, "Capítulo 2: El Aleph", emptyList()),
        ),
        chapterIndex = 0,
        parrafos = listOf(
            "El universo es un libro",
            "La segunda página",
        ),
        cargando = false,
        audioDisponible = audioDisponible,
    )
}
