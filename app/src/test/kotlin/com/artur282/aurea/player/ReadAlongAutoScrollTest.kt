package com.artur282.aurea.player

import com.artur282.aurea.core.model.ChapterSidecar
import com.artur282.aurea.core.model.SidecarUtterance
import com.artur282.aurea.data.ConversionJobEntity
import com.artur282.aurea.data.ConversionJobRepository
import com.artur282.aurea.data.FakeConversionJobDao
import com.artur282.aurea.data.JobState
import com.artur282.aurea.playback.PlayerUiState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

/**
 * Contrato de «Dedo Libre» (S1) y del tap-to-seek que se conserva (S2): el
 * arrastre pausa el auto-scroll **sin vencimiento**, el audio que avanza no lo
 * reactiva, «Volver al audio actual» lo reanuda y tocar una frase sigue
 * saltando a su `startMs` exacto.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class ReadAlongAutoScrollTest {

    @get:Rule
    val temporal = TemporaryFolder()

    private val dispatcher = StandardTestDispatcher()
    private val playback = FakePlaybackController(
        PlayerUiState(bookId = BOOK_ID, chapterIndex = 0, hasMedia = true, positionMs = 0),
    )
    private lateinit var jobDao: FakeConversionJobDao

    @Before
    fun configurar() {
        Dispatchers.setMain(dispatcher)
        jobDao = FakeConversionJobDao()
    }

    @After
    fun restaurar() {
        Dispatchers.resetMain()
    }

    @Test
    fun `arrastrar pausa el auto-scroll sin que vuelva por tiempo`() = runTest(dispatcher) {
        val viewModel = viewModelConTexto()
        advanceUntilIdle()
        assertTrue(viewModel.uiState.value.autoScroll)

        viewModel.onInteraccionUsuario()
        assertFalse(viewModel.uiState.value.autoScroll)

        // Treinta minutos sin tocar nada: la cesión no vence sola.
        advanceTimeBy(30 * 60_000L)
        runCurrent()
        assertFalse(viewModel.uiState.value.autoScroll)
    }

    @Test
    fun `el audio que avanza no reactiva el seguimiento cedido`() = runTest(dispatcher) {
        val viewModel = viewModelConTexto()
        advanceUntilIdle()

        viewModel.onInteraccionUsuario()
        playback.emitir { copy(positionMs = 3_100) }
        advanceUntilIdle()

        // El resaltado sigue a la voz, pero la lista no vuelve a seguirlo.
        assertEquals(1, viewModel.uiState.value.activeParagraph)
        assertFalse(viewModel.uiState.value.autoScroll)
    }

    @Test
    fun `volver al audio actual reanuda el seguimiento`() = runTest(dispatcher) {
        val viewModel = viewModelConTexto()
        advanceUntilIdle()
        playback.emitir { copy(positionMs = 3_100) }
        advanceUntilIdle()

        viewModel.onInteraccionUsuario()
        assertFalse(viewModel.uiState.value.autoScroll)

        viewModel.onVolverAlAudio()

        assertTrue(viewModel.uiState.value.autoScroll)
        assertEquals(1, viewModel.uiState.value.activeParagraph)
    }

    @Test
    fun `tocar una frase sigue saltando a su inicio exacto`() = runTest(dispatcher) {
        val viewModel = viewModelConTexto()
        advanceUntilIdle()

        viewModel.onFraseTap(3_000)
        advanceUntilIdle()
        assertEquals(listOf(3_000L), playback.seeks)

        viewModel.onFraseTap(-500)
        advanceUntilIdle()
        assertEquals(0L, playback.seeks.last())
    }

    @Test
    fun `la pausa manual del chip sigue sin vencer sola`() = runTest(dispatcher) {
        val viewModel = viewModelConTexto()
        advanceUntilIdle()

        viewModel.onAutoScroll(false)
        advanceTimeBy(10 * 60_000L)
        runCurrent()
        assertFalse(viewModel.uiState.value.autoScroll)

        viewModel.onAutoScroll(true)
        assertTrue(viewModel.uiState.value.autoScroll)
    }

    private fun viewModelConTexto(): ReadAlongViewModel {
        val sidecar = temporal.newFile("cap0.json")
        sidecar.writeText(
            sidecarDe(
                frase(0, parrafo = 0, startMs = 500, endMs = 1_500, texto = "Primera"),
                frase(1, parrafo = 0, startMs = 1_500, endMs = 2_500, texto = "Segunda"),
                frase(2, parrafo = 1, startMs = 3_000, endMs = 4_000, texto = "Tercera"),
            ),
        )
        jobDao.seed(
            listOf(
                ConversionJobEntity(
                    bookId = BOOK_ID,
                    chapterIndex = 0,
                    state = JobState.DONE,
                    progress = 100,
                    audioPath = "0.ogg",
                    sidecarPath = sidecar.absolutePath,
                    updatedAt = INSTANT,
                ),
            ),
        )
        return ReadAlongViewModel(
            bookId = BOOK_ID,
            playback = playback,
            jobs = ConversionJobRepository(jobDao) { INSTANT },
            io = dispatcher,
        )
    }

    private fun sidecarDe(vararg utterances: SidecarUtterance): String = ChapterSidecar(
        chapter = 0,
        durationMs = 10_000,
        voice = "es-voz",
        utterances = utterances.toList(),
    ).toJson()

    private fun frase(
        index: Int,
        parrafo: Int,
        startMs: Long,
        endMs: Long,
        texto: String,
    ) = SidecarUtterance(
        index = index,
        paragraphIndex = parrafo,
        startMs = startMs,
        endMs = endMs,
        text = texto,
        charStart = 0,
        charEnd = texto.length,
    )

    private companion object {
        const val BOOK_ID = "libro-dedo-libre-test"
        const val INSTANT = 1_700_000_000_000L
    }
}
