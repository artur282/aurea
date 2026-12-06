package com.artur282.aurea.player

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeUp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.artur282.aurea.core.model.SidecarUtterance
import com.artur282.aurea.core.readalong.ReadAlongParagraph
import com.artur282.aurea.data.settings.ThemeMode
import com.artur282.aurea.ui.theme.AureaTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Contrato visual del read-along sin ViewModel ni servicio: párrafos con la
 * frase activa resaltada, tap en una frase que salta a su audio, chip de
 * auto-scroll y avisos honestos cuando el capítulo no tiene texto.
 *
 * Escrito, no ejecutado en esta tarea: la oleada final corre los
 * instrumentados.
 */
@RunWith(AndroidJUnit4::class)
class ReadAlongTest {

    @get:Rule
    val compose = createComposeRule()

    private val llamadas = RegistroReadAlong()

    private fun montar(estado: ReadAlongUiState = lecturaActiva()) {
        compose.setContent {
            AureaTheme(themeMode = ThemeMode.OSCURO) {
                ReadAlongView(
                    state = estado,
                    onFraseTap = { llamadas.frases += it },
                    onUsuarioToca = { llamadas.usuarioToco += 1 },
                    onAutoScroll = { llamadas.autoScroll += it },
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }
    }

    @Test
    fun elParrafoActivoSeMarcaYElRestoQuedaAtenuado() {
        montar(lecturaActiva(activeParagraph = 0))

        compose.onNodeWithText("El universo", substring = true).assertIsDisplayed()
        compose.onNodeWithText("Desde cualquier hexágono", substring = true).assertIsDisplayed()
        compose.onNodeWithTag(tagParrafoReadAlong(0)).assertIsSelected()
        compose.onNodeWithTag(tagParrafoReadAlong(1)).assertIsNotSelected()
    }

    @Test
    fun tocarUnaFraseSaltaASuInicio() {
        montar(lecturaActiva(activeParagraph = 0))

        compose.onNodeWithText("El universo", substring = true).performClick()

        assertEquals(listOf(0L), llamadas.frases)
    }

    @Test
    fun elChipDeAutoScrollPausadoReanudaAlPulsarlo() {
        montar(lecturaActiva(autoScroll = false))

        compose.onNodeWithText("Auto-scroll pausado").assertIsDisplayed()
        compose.onNodeWithTag(TAG_CHIP_AUTO_SCROLL).performClick()

        assertEquals(listOf(true), llamadas.autoScroll)
    }

    @Test
    fun elChipActivoPausaElAutoScrollAlPulsarlo() {
        montar(lecturaActiva(autoScroll = true))

        compose.onNodeWithTag(TAG_CHIP_AUTO_SCROLL).performClick()

        assertEquals(listOf(false), llamadas.autoScroll)
    }

    @Test
    fun alDesplazarLaListaSeAvisaParaCederElAutoScroll() {
        montar(lecturaLarga())

        compose.onNodeWithTag(TAG_READ_ALONG).performTouchInput { swipeUp() }

        assertTrue(llamadas.usuarioToco > 0)
    }

    @Test
    fun sinSidecarSeAvisaYNoSeInventaTexto() {
        montar(ReadAlongUiState(aviso = AvisoReadAlong.SIN_SIDECAR))

        compose.onNodeWithText("Sin texto sincronizado").assertIsDisplayed()
        compose.onNodeWithTag(TAG_READ_ALONG).assertDoesNotExist()
    }

    @Test
    fun conSidecarIlegibleSeAvisaSinResaltar() {
        montar(ReadAlongUiState(aviso = AvisoReadAlong.SIDECAR_ILEGIBLE))

        compose.onNodeWithText("Texto ilegible").assertIsDisplayed()
        compose.onNodeWithTag(TAG_READ_ALONG).assertDoesNotExist()
    }

    private fun lecturaActiva(
        activeParagraph: Int = 0,
        autoScroll: Boolean = true,
    ) = ReadAlongUiState(
        paragraphs = listOf(
            ReadAlongParagraph(
                index = 0,
                utterances = listOf(
                    SidecarUtterance(0, 0, 0, 60_000, "El universo (que otros llaman la Biblioteca)", 0, 44),
                ),
            ),
            ReadAlongParagraph(
                index = 1,
                utterances = listOf(
                    SidecarUtterance(1, 1, 60_000, 120_000, "Desde cualquier hexágono se ven los pisos", 45, 84),
                ),
            ),
        ),
        activeIndex = activeParagraph,
        activeParagraph = activeParagraph,
        autoScroll = autoScroll,
    )

    private fun lecturaLarga() = ReadAlongUiState(
        paragraphs = List(40) { posicion ->
            ReadAlongParagraph(
                index = posicion,
                utterances = listOf(
                    SidecarUtterance(
                        index = posicion,
                        paragraphIndex = posicion,
                        startMs = posicion * 1_000L,
                        endMs = (posicion + 1) * 1_000L,
                        text = "Párrafo $posicion del capítulo sincronizado.",
                        charStart = 0,
                        charEnd = 40,
                    ),
                ),
            )
        },
        activeIndex = 0,
        activeParagraph = 0,
    )
}

/** Registro de las llamadas que la UI hace a su dueño en los tests. */
private class RegistroReadAlong {
    val frases = mutableListOf<Long>()
    var usuarioToco = 0
    val autoScroll = mutableListOf<Boolean>()
}
