package com.artur282.audilibros.player

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.artur282.audilibros.core.model.SidecarUtterance
import com.artur282.audilibros.core.readalong.ReadAlongParagraph
import com.artur282.audilibros.data.BookmarkEntity
import com.artur282.audilibros.data.settings.ThemeMode
import com.artur282.audilibros.ui.theme.AudilibrosTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Contrato visual de la hoja de marcadores: crear con la frase activa, ajuste
 * ±1/5 s del tiempo, lista (más reciente primero) con salto al tocar, edición
 * de la nota y borrado con confirmación.
 *
 * Escrito, no ejecutado en esta tarea: la oleada final corre los
 * instrumentados.
 */
@RunWith(AndroidJUnit4::class)
class HojaMarcadoresTest {

    @get:Rule
    val compose = createComposeRule()

    private val llamadas = RegistroMarcadores()

    private val marcadores = listOf(
        BookmarkEntity(
            id = 8,
            bookId = "libro-marcadores-ui",
            chapterIndex = 11,
            sentenceIndex = 1,
            positionMs = 18_420,
            note = "La Biblioteca como metáfora del universo.",
            createdAt = 2,
        ),
        BookmarkEntity(
            id = 7,
            bookId = "libro-marcadores-ui",
            chapterIndex = 3,
            sentenceIndex = 4,
            positionMs = 9_150,
            note = null,
            createdAt = 1,
        ),
    )

    private fun montar(conSidecar: Boolean = true) {
        compose.setContent {
            AudilibrosTheme(themeMode = ThemeMode.OSCURO) {
                HojaMarcadores(
                    marcadores = marcadores,
                    paragraphs = if (conSidecar) paragraphs() else emptyList(),
                    activeIndex = if (conSidecar) 0 else null,
                    chapterIndex = 11,
                    positionMs = 10_000,
                    onCrear = { frase, ms, nota -> llamadas.creados += Triple(frase, ms, nota) },
                    onBorrar = { llamadas.borrados += it },
                    onActualizarNota = { id, nota -> llamadas.notas += id to nota },
                    onIrA = { llamadas.saltos += it },
                    onCerrar = { llamadas.cerrada += 1 },
                )
            }
        }
    }

    @Test
    fun crearUsaLaFraseActivaLaPosicionYLaNota() {
        montar()

        compose.onNodeWithText("«Primera frase»").assertIsDisplayed()
        compose.onNodeWithTag(TAG_NOTA_MARCADOR).performTextInput("Referencia clave")
        compose.onNodeWithTag(TAG_BOTON_GUARDAR_MARCADOR).performClick()

        assertEquals(
            listOf(Triple(0, 10_000L, "Referencia clave")),
            llamadas.creados,
        )
    }

    @Test
    fun elAjusteDeTiempoMueveLaMarcaYRemapeaLaFrase() {
        montar()

        compose.onNodeWithText("+5 s").performClick()
        compose.onNodeWithTag(TAG_BOTON_GUARDAR_MARCADOR).performClick()

        assertEquals(listOf(Triple(1, 15_000L, "")), llamadas.creados)
    }

    @Test
    fun sinFraseEnLaPosicionAjustadaNoSePuedeGuardar() {
        montar(conSidecar = false)

        compose.onNodeWithTag(TAG_BOTON_GUARDAR_MARCADOR).assertIsNotEnabled()
    }

    @Test
    fun tocarUnaFilaAvisaParaSaltarAlPunto() {
        montar()

        compose.onNodeWithTag(tagMarcadorFila(8)).performClick()

        assertEquals(listOf(marcadores.first()), llamadas.saltos)
    }

    @Test
    fun editarLaNotaParteDeLaNotaActualYLaGuarda() {
        montar()

        compose.onNodeWithTag(tagBotonEditarMarcador(8)).performClick()
        compose.onNodeWithTag(TAG_NOTA_EDICION).performTextReplacement("Nota corregida")
        compose.onNodeWithText("Guardar").performClick()

        assertEquals(listOf(8L to "Nota corregida"), llamadas.notas)
    }

    @Test
    fun borrarPideConfirmacionAntesDeBorrar() {
        montar()

        compose.onNodeWithTag(tagBotonBorrarMarcador(7)).performClick()
        compose.onNodeWithText("Se borrará el marcador y su nota. Esta acción no se puede deshacer.")
            .assertIsDisplayed()
        compose.onNodeWithText("Borrar").performClick()

        assertEquals(listOf(7L), llamadas.borrados)
    }

    private fun paragraphs() = listOf(
        ReadAlongParagraph(
            index = 0,
            utterances = listOf(
                SidecarUtterance(
                    index = 0,
                    paragraphIndex = 0,
                    startMs = 0,
                    endMs = 12_000,
                    text = "Primera frase",
                    charStart = 0,
                    charEnd = 13,
                ),
                SidecarUtterance(
                    index = 1,
                    paragraphIndex = 0,
                    startMs = 12_000,
                    endMs = 30_000,
                    text = "Segunda frase",
                    charStart = 14,
                    charEnd = 27,
                ),
            ),
        ),
        ReadAlongParagraph(
            index = 1,
            utterances = listOf(
                SidecarUtterance(
                    index = 2,
                    paragraphIndex = 1,
                    startMs = 30_000,
                    endMs = 60_000,
                    text = "Tercera frase",
                    charStart = 28,
                    charEnd = 41,
                ),
            ),
        ),
    )
}

/** Registro de las llamadas que la hoja hace a su dueño en los tests. */
private class RegistroMarcadores {
    val creados = mutableListOf<Triple<Int, Long, String?>>()
    val borrados = mutableListOf<Long>()
    val notas = mutableListOf<Pair<Long, String?>>()
    val saltos = mutableListOf<BookmarkEntity>()
    var cerrada = 0
}
