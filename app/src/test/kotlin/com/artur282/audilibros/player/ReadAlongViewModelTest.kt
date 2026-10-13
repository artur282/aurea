package com.artur282.audilibros.player

import com.artur282.audilibros.core.model.ChapterSidecar
import com.artur282.audilibros.core.model.SidecarUtterance
import com.artur282.audilibros.data.ConversionJobEntity
import com.artur282.audilibros.data.ConversionJobRepository
import com.artur282.audilibros.data.FakeConversionJobDao
import com.artur282.audilibros.data.JobState
import com.artur282.audilibros.playback.PlayerUiState
import java.io.File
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
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

/**
 * Contrato de [ReadAlongViewModel]: carga del sidecar del capítulo activo,
 * mapeo de posición a frase/párrafo, recarga al cambiar de capítulo, avisos
 * honestos cuando falta o no parsea, salto al tocar y auto-scroll que cede.
 *
 * La lectura real del fichero se hace sobre [TemporaryFolder]: el ViewModel no
 * inventa una capa de acceso a disco que el sidecar no necesita.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class ReadAlongViewModelTest {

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
    fun `la posicion resuelve la frase y el parrafo activos`() = runTest(dispatcher) {
        val sidecar = temporal.newFile("cap0.json")
        sidecar.writeText(
            sidecarDe(
                frase(0, parrafo = 0, startMs = 500, endMs = 1_500, texto = "Primera"),
                frase(1, parrafo = 0, startMs = 1_500, endMs = 2_500, texto = "Segunda"),
                frase(2, parrafo = 1, startMs = 3_000, endMs = 4_000, texto = "Tercera"),
            ),
        )
        seedJob(chapterIndex = 0, sidecarPath = sidecar.absolutePath)
        val viewModel = viewModel()
        advanceUntilIdle()

        assertEquals(2, viewModel.uiState.value.paragraphs.size)
        assertNull(viewModel.uiState.value.activeIndex)

        playback.emitir { copy(positionMs = 500) }
        advanceUntilIdle()
        assertEquals(0, viewModel.uiState.value.activeIndex)
        assertEquals(0, viewModel.uiState.value.activeParagraph)

        playback.emitir { copy(positionMs = 2_800) }
        advanceUntilIdle()
        assertEquals(1, viewModel.uiState.value.activeIndex)
        assertEquals(0, viewModel.uiState.value.activeParagraph)

        playback.emitir { copy(positionMs = 3_100) }
        advanceUntilIdle()
        assertEquals(2, viewModel.uiState.value.activeIndex)
        assertEquals(1, viewModel.uiState.value.activeParagraph)
    }

    @Test
    fun `el cambio de capitulo recarga el sidecar`() = runTest(dispatcher) {
        val cap0 = temporal.newFile("cap0.json")
        cap0.writeText(sidecarDe(frase(0, parrafo = 0, startMs = 0, endMs = 1_000, texto = "Uno")))
        val cap1 = temporal.newFile("cap1.json")
        cap1.writeText(sidecarDe(frase(0, parrafo = 0, startMs = 0, endMs = 1_000, texto = "Dos")))
        seedJob(chapterIndex = 0, sidecarPath = cap0.absolutePath)
        seedJob(chapterIndex = 1, sidecarPath = cap1.absolutePath)
        val viewModel = viewModel()
        advanceUntilIdle()
        assertEquals("Uno", viewModel.textoDeLaPrimeraFrase())

        playback.emitir { copy(chapterIndex = 1, positionMs = 0) }
        advanceUntilIdle()

        assertEquals("Dos", viewModel.textoDeLaPrimeraFrase())
        assertEquals(0, viewModel.uiState.value.activeIndex)
        assertNull(viewModel.uiState.value.aviso)
    }

    @Test
    fun `un capitulo sin sidecar avisa y no inventa texto`() = runTest(dispatcher) {
        seedJob(chapterIndex = 0, sidecarPath = null)
        val viewModel = viewModel()
        advanceUntilIdle()

        val state = viewModel.uiState.value
        assertTrue(state.paragraphs.isEmpty())
        assertEquals(AvisoReadAlong.SIN_SIDECAR, state.aviso)
        assertNull(state.activeIndex)
        assertNull(state.activeParagraph)

        playback.emitir { copy(positionMs = 5_000) }
        advanceUntilIdle()
        assertNull(viewModel.uiState.value.activeIndex)
    }

    @Test
    fun `un sidecar ilegible avisa sin resaltar`() = runTest(dispatcher) {
        val roto = temporal.newFile("roto.json")
        roto.writeText("{ esto no es un sidecar")
        seedJob(chapterIndex = 0, sidecarPath = roto.absolutePath)
        val viewModel = viewModel()
        advanceUntilIdle()

        val state = viewModel.uiState.value
        assertTrue(state.paragraphs.isEmpty())
        assertEquals(AvisoReadAlong.SIDECAR_ILEGIBLE, state.aviso)
        assertNull(state.activeIndex)
    }

    @Test
    fun `un sidecar que no existe avisa sin resaltar`() = runTest(dispatcher) {
        val ausente = File(temporal.root, "no-existe.json")
        seedJob(chapterIndex = 0, sidecarPath = ausente.absolutePath)
        val viewModel = viewModel()
        advanceUntilIdle()

        assertEquals(AvisoReadAlong.SIDECAR_ILEGIBLE, viewModel.uiState.value.aviso)
    }

    @Test
    fun `tocar una frase salta a su inicio`() = runTest(dispatcher) {
        val sidecar = temporal.newFile("cap0.json")
        sidecar.writeText(
            sidecarDe(frase(0, parrafo = 0, startMs = 3_000, endMs = 4_000, texto = "Frase")),
        )
        seedJob(chapterIndex = 0, sidecarPath = sidecar.absolutePath)
        val viewModel = viewModel()
        advanceUntilIdle()

        viewModel.onFraseTap(3_000)
        advanceUntilIdle()
        assertEquals(listOf(3_000L), playback.seeks)

        viewModel.onFraseTap(-500)
        advanceUntilIdle()
        assertEquals(0L, playback.seeks.last())
    }

    @Test
    fun `el auto-scroll cede al tocar y vuelve a los cuatro segundos`() = runTest(dispatcher) {
        val sidecar = temporal.newFile("cap0.json")
        sidecar.writeText(
            sidecarDe(frase(0, parrafo = 0, startMs = 0, endMs = 1_000, texto = "Frase")),
        )
        seedJob(chapterIndex = 0, sidecarPath = sidecar.absolutePath)
        val viewModel = viewModel()
        advanceUntilIdle()
        assertTrue(viewModel.uiState.value.autoScroll)

        viewModel.onInteraccionUsuario()
        assertFalse(viewModel.uiState.value.autoScroll)

        advanceTimeBy(3_999)
        runCurrent()
        assertFalse(viewModel.uiState.value.autoScroll)

        advanceTimeBy(1)
        runCurrent()
        assertTrue(viewModel.uiState.value.autoScroll)
    }

    @Test
    fun `cada toque reinicia la cuenta atras del auto-scroll`() = runTest(dispatcher) {
        val sidecar = temporal.newFile("cap0.json")
        sidecar.writeText(
            sidecarDe(frase(0, parrafo = 0, startMs = 0, endMs = 1_000, texto = "Frase")),
        )
        seedJob(chapterIndex = 0, sidecarPath = sidecar.absolutePath)
        val viewModel = viewModel()
        advanceUntilIdle()

        viewModel.onInteraccionUsuario()
        advanceTimeBy(3_000)
        runCurrent()
        viewModel.onInteraccionUsuario()

        advanceTimeBy(3_999)
        runCurrent()
        assertFalse(viewModel.uiState.value.autoScroll)

        advanceTimeBy(1)
        runCurrent()
        assertTrue(viewModel.uiState.value.autoScroll)
    }

    @Test
    fun `la pausa manual del chip no vence con el tiempo`() = runTest(dispatcher) {
        val sidecar = temporal.newFile("cap0.json")
        sidecar.writeText(
            sidecarDe(frase(0, parrafo = 0, startMs = 0, endMs = 1_000, texto = "Frase")),
        )
        seedJob(chapterIndex = 0, sidecarPath = sidecar.absolutePath)
        val viewModel = viewModel()
        advanceUntilIdle()

        viewModel.onAutoScroll(false)
        viewModel.onInteraccionUsuario()
        advanceTimeBy(10_000)
        runCurrent()
        assertFalse(viewModel.uiState.value.autoScroll)

        viewModel.onAutoScroll(true)
        assertTrue(viewModel.uiState.value.autoScroll)
    }

    @Test
    fun `la cesion por toque vence sola y la manual no`() {
        val inicial = CesionAutoScroll()
        assertTrue(inicial.activo)
        assertFalse(inicial.porToque)

        val cedido = inicial.tocar()
        assertFalse(cedido.activo)
        assertTrue(cedido.porToque)
        assertTrue(cedido.vencerPausa().activo)
        assertFalse(cedido.vencerPausa().porToque)

        val manual = inicial.fijar(false)
        assertFalse(manual.activo)
        assertFalse(manual.tocar().activo)
        assertFalse(manual.tocar().vencerPausa().activo)
        assertTrue(manual.fijar(true).activo)
    }

    private fun viewModel(): ReadAlongViewModel = ReadAlongViewModel(
        bookId = BOOK_ID,
        playback = playback,
        jobs = ConversionJobRepository(jobDao) { INSTANT },
        io = dispatcher,
    )

    private fun seedJob(chapterIndex: Int, sidecarPath: String?) {
        jobDao.seed(
            listOf(
                ConversionJobEntity(
                    bookId = BOOK_ID,
                    chapterIndex = chapterIndex,
                    state = JobState.DONE,
                    progress = 100,
                    audioPath = "$chapterIndex.ogg",
                    sidecarPath = sidecarPath,
                    updatedAt = INSTANT,
                ),
            ),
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

    private fun ReadAlongViewModel.textoDeLaPrimeraFrase(): String =
        uiState.value.paragraphs.first().utterances.first().text

    private companion object {
        const val BOOK_ID = "libro-read-along-test"
        const val INSTANT = 1_700_000_000_000L
    }
}
