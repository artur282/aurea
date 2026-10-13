package com.artur282.audilibros.ui.ajustes

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.artur282.audilibros.ui.theme.AudilibrosTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Contrato de [ContenidoDiccionario]: el aviso de reconversión, la fila
 * editable con su error de patrón, el resultado de «Probar» y los callbacks de
 * alta/borrado/guardado. Escrito, no ejecutado en esta tarea: la oleada final
 * corre los instrumentados.
 */
@RunWith(AndroidJUnit4::class)
class DiccionarioPantallaTest {

    @get:Rule
    val compose = createComposeRule()

    @Test
    fun pintaElAvisoDeReconversionYLasReglasGuardadas() {
        montar(
            DiccionarioUiState(
                cargando = false,
                reglas = listOf(ReglaEditable(patron = "Fulgrim", reemplazo = "Fúlgrim")),
            ),
        )

        compose.onNodeWithText("Reglas de pronunciación").assertIsDisplayed()
        compose.onNodeWithText("Fulgrim").assertIsDisplayed()
        compose.onNodeWithText("Fúlgrim").assertIsDisplayed()
        compose.onNodeWithText("al reconvertir un capítulo", substring = true)
            .assertIsDisplayed()
    }

    @Test
    fun elPatronInvalidoSeMuestraYBloqueaElGuardado() {
        montar(
            DiccionarioUiState(
                cargando = false,
                hayCambios = true,
                reglas = listOf(
                    ReglaEditable(
                        patron = "(",
                        reemplazo = "x",
                        errorPatron = "La expresión regular \"(\" no es válida",
                    ),
                ),
            ),
        )

        compose.onNodeWithText("no es válida", substring = true).assertIsDisplayed()
        compose.onNodeWithTag(TAG_BOTON_GUARDAR).assertIsNotEnabled()
    }

    @Test
    fun probarMuestraElResultadoNormalizado() {
        montar(
            DiccionarioUiState(
                cargando = false,
                reglas = listOf(ReglaEditable(patron = "Fulgrim", reemplazo = "Fúlgrim")),
                probarEntrada = "Fulgrim y el año 1984",
                probarSalida = "Fúlgrim y el año mil novecientos ochenta y cuatro",
            ),
        )

        compose.onNodeWithText(
            "Resultado: Fúlgrim y el año mil novecientos ochenta y cuatro",
        ).assertIsDisplayed()
    }

    @Test
    fun losBotonesLlamanALosCallbacks() {
        var altas = 0
        var probar = 0
        var guardar = 0
        var borradas = 0
        montar(
            state = DiccionarioUiState(
                cargando = false,
                hayCambios = true,
                reglas = listOf(ReglaEditable(patron = "Fulgrim", reemplazo = "Fúlgrim")),
                probarEntrada = "Fulgrim",
            ),
            onAgregarRegla = { altas++ },
            onEliminarRegla = { borradas++ },
            onProbar = { probar++ },
            onGuardar = { guardar++ },
        )

        compose.onNodeWithText("Añadir regla").performClick()
        compose.onNodeWithTag(TAG_BOTON_PROBAR).performClick()
        compose.onNodeWithTag(TAG_BOTON_GUARDAR).performClick()
        compose.onNodeWithContentDescription("Eliminar regla 1").performClick()

        assertEquals(1, altas)
        assertEquals(1, probar)
        assertEquals(1, guardar)
        assertEquals(1, borradas)
    }

    private fun montar(
        state: DiccionarioUiState,
        onAgregarRegla: () -> Unit = {},
        onEliminarRegla: (Int) -> Unit = {},
        onProbar: () -> Unit = {},
        onGuardar: () -> Unit = {},
    ) {
        compose.setContent {
            AudilibrosTheme {
                ContenidoDiccionario(
                    state = state,
                    onAgregarRegla = onAgregarRegla,
                    onCambiarPatron = { _, _ -> },
                    onCambiarReemplazo = { _, _ -> },
                    onEliminarRegla = onEliminarRegla,
                    onCambiarProbarEntrada = {},
                    onProbar = onProbar,
                    onGuardar = onGuardar,
                )
            }
        }
    }
}
