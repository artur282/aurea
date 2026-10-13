package com.artur282.audilibros.player

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.artur282.audilibros.core.model.SidecarUtterance
import com.artur282.audilibros.core.readalong.ReadAlongParagraph
import com.artur282.audilibros.data.BookmarkEntity
import com.artur282.audilibros.data.JobState
import com.artur282.audilibros.data.settings.ThemeMode
import com.artur282.audilibros.ui.theme.AudilibrosTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Contrato visual del reproductor sin ViewModel ni servicio: pestañas
 * Portada ⇄ Read-along, transporte, hojas de velocidad, temporizador,
 * capítulos y cola, y el marcador aún deshabilitado (tarea 5).
 *
 * Escrito, no ejecutado en esta tarea: la oleada final corre los
 * instrumentados.
 */
@RunWith(AndroidJUnit4::class)
class PantallaReproductorTest {

    @get:Rule
    val compose = createComposeRule()

    private val llamadas = RegistroReproductor()
    private var estado by mutableStateOf(estadoBase())

    private fun montar(readAlongState: ReadAlongUiState = estadoReadAlong()) {
        compose.setContent {
            AudilibrosTheme(themeMode = ThemeMode.OSCURO) {
                ContenidoReproductor(
                    state = estado,
                    readAlongState = readAlongState,
                    marcadores = emptyList(),
                    onFraseTap = { llamadas.lecturas += it },
                    onUsuarioToca = { llamadas.usuarioToco += 1 },
                    onAutoScroll = { llamadas.autoScroll += it },
                    onPlayPause = { llamadas.playPause += 1 },
                    onSeekTo = { llamadas.seeks += it },
                    onRetroceder = { llamadas.retroceder += 1 },
                    onAvanzar = { llamadas.avanzar += 1 },
                    onAnterior = { llamadas.anterior += 1 },
                    onSiguiente = { llamadas.siguiente += 1 },
                    onCapitulo = { llamadas.capitulos += it },
                    onSpeed = { llamadas.velocidades += it },
                    onRebobinar = { llamadas.rebobinados += it },
                    onSleep = { opcion, fade -> llamadas.suenos += opcion to fade },
                    onCrearMarcador = { frase, ms, nota ->
                        llamadas.marcadoresCreados += Triple(frase, ms, nota)
                    },
                    onBorrarMarcador = { llamadas.marcadoresBorrados += it },
                    onActualizarNota = { id, nota -> llamadas.notasMarcadores += id to nota },
                    onIrAMarcador = { llamadas.saltos += it },
                )
            }
        }
    }

    @Test
    fun laPortadaYElReadAlongSeAlternan() {
        montar()

        compose.onNodeWithText("Ficciones").assertIsDisplayed()
        compose.onNodeWithText("Capítulo 1: El Sur").assertIsDisplayed()

        compose.onNodeWithText("Read-along").performClick()
        compose.onNodeWithText("El universo", substring = true).assertIsDisplayed()

        compose.onNodeWithText("Portada").performClick()
        compose.onNodeWithText("Ficciones").assertIsDisplayed()
    }

    @Test
    fun elTransporteAvisaDeCadaAccion() {
        montar()

        compose.onNodeWithContentDescription("Reproducir").performClick()
        compose.onNodeWithContentDescription("Retroceder 10 segundos").performClick()
        compose.onNodeWithContentDescription("Avanzar 30 segundos").performClick()
        compose.onNodeWithContentDescription("Capítulo anterior").performClick()
        compose.onNodeWithContentDescription("Capítulo siguiente").performClick()

        assertEquals(1, llamadas.playPause)
        assertEquals(1, llamadas.retroceder)
        assertEquals(1, llamadas.avanzar)
        assertEquals(1, llamadas.anterior)
        assertEquals(1, llamadas.siguiente)
    }

    @Test
    fun losMarcadoresSeAbrenConFraseActiva() {
        montar()

        compose.onNodeWithContentDescription("Marcadores").performClick()
        compose.onNodeWithText("Guardar marcador", substring = true).assertIsDisplayed()
        compose.onNodeWithText("Todavía no hay marcadores en este libro.").assertIsDisplayed()
    }

    @Test
    fun sinSidecarLosMarcadoresQuedanDeshabilitados() {
        montar(ReadAlongUiState(aviso = AvisoReadAlong.SIN_SIDECAR))

        compose.onNodeWithContentDescription("Marcadores").assertIsNotEnabled()
    }

    @Test
    fun laHojaDeVelocidadOfreceLosExtremosYPersiste() {
        montar()

        compose.onNodeWithContentDescription("Velocidad").performClick()
        compose.onNodeWithText("0.5×").assertIsDisplayed()
        compose.onNodeWithText("3×").assertIsDisplayed()

        compose.onNodeWithText("1.5×").performClick()
        compose.onNodeWithText("30 s").performClick()
        compose.onNodeWithText("Guardar y continuar").performClick()

        assertEquals(listOf(1.5f), llamadas.velocidades)
        assertEquals(listOf(30), llamadas.rebobinados)
    }

    @Test
    fun elTemporizadorOfreceDuracionesFinDeCapituloYFundido() {
        montar()

        compose.onNodeWithContentDescription("Sueño").performClick()
        listOf("5 min", "15 min", "30 min", "45 min", "60 min", "Fin de capítulo").forEach { texto ->
            compose.onNodeWithText(texto).assertIsDisplayed()
        }

        compose.onNodeWithText("15 min").performClick()
        compose.onNodeWithTag(TAG_SWITCH_FUNDIDO).performClick()
        compose.onNodeWithText("Iniciar (15 min)").performClick()

        assertEquals(listOf(TemporizadorApagado.Duracion(15) to true), llamadas.suenos)
    }

    @Test
    fun losCapitulosNoListosMuestranSuEstadoYNoNavegan() {
        montar()

        compose.onNodeWithContentDescription("Capítulos").performClick()
        compose.onNodeWithText("Convirtiendo 40 %").assertIsDisplayed()
        compose.onNodeWithText("En cola").assertIsDisplayed()

        compose.onNodeWithTag(tagCapituloFila(1)).assertIsNotEnabled()
        compose.onNodeWithTag(tagCapituloFila(1)).performClick()
        compose.onNodeWithText("Reproduciendo").assertIsDisplayed()
        compose.onNodeWithTag(tagCapituloFila(0)).performClick()

        assertEquals(listOf(0), llamadas.capitulos)
    }

    @Test
    fun laColaMuestraSoloLosListosYElActualEnCurso() {
        montar()

        compose.onNodeWithContentDescription("Cola").performClick()
        compose.onNodeWithText("Reproduciendo").assertIsDisplayed()
        compose.onNodeWithTag(tagCapituloFila(1)).assertDoesNotExist()
        compose.onNodeWithTag(tagCapituloFila(2)).assertDoesNotExist()
        compose.onNodeWithTag(tagCapituloFila(0)).performClick()

        assertEquals(listOf(0), llamadas.capitulos)
    }

    private fun estadoReadAlong() = ReadAlongUiState(
        paragraphs = listOf(
            ReadAlongParagraph(
                index = 0,
                utterances = listOf(
                    SidecarUtterance(
                        index = 0,
                        paragraphIndex = 0,
                        startMs = 0,
                        endMs = 60_000,
                        text = "El universo (que otros llaman la Biblioteca) se compone de galerías.",
                        charStart = 0,
                        charEnd = 67,
                    ),
                ),
            ),
        ),
        activeIndex = 0,
        activeParagraph = 0,
    )

    private fun estadoBase() = ReproductorUiState(
        bookId = "libro-reproductor-ui",
        chapterIndex = 0,
        chapterTitle = "El Sur",
        bookTitle = "Ficciones",
        author = "Jorge Luis Borges",
        positionMs = 12_000,
        durationMs = 60_000,
        isPlaying = false,
        speed = 1f,
        hasMedia = true,
        rebobinadoSegundos = 10,
        chapters = listOf(
            ChapterItem(0, "El Sur", JobState.DONE, 100, 60_000),
            ChapterItem(1, "El Aleph", JobState.RUNNING, 40, null),
            ChapterItem(2, "El informe de Brodie", JobState.PENDING, 0, null),
        ),
    )
}

/** Registro de las llamadas que la UI hace a su dueño en los tests. */
private class RegistroReproductor {
    var playPause = 0
    var retroceder = 0
    var avanzar = 0
    var anterior = 0
    var siguiente = 0
    val seeks = mutableListOf<Long>()
    val capitulos = mutableListOf<Int>()
    val velocidades = mutableListOf<Float>()
    val rebobinados = mutableListOf<Int>()
    val suenos = mutableListOf<Pair<TemporizadorApagado, Boolean>>()
    val lecturas = mutableListOf<Long>()
    var usuarioToco = 0
    val autoScroll = mutableListOf<Boolean>()
    val marcadoresCreados = mutableListOf<Triple<Int, Long, String?>>()
    val marcadoresBorrados = mutableListOf<Long>()
    val notasMarcadores = mutableListOf<Pair<Long, String?>>()
    val saltos = mutableListOf<BookmarkEntity>()
}
