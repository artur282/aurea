package com.artur282.aurea.player

import com.artur282.aurea.data.BookEntity
import com.artur282.aurea.data.BookRepository
import com.artur282.aurea.data.ChapterEntity
import com.artur282.aurea.data.ChapterRepository
import com.artur282.aurea.data.ConversionJobEntity
import com.artur282.aurea.data.ConversionJobRepository
import com.artur282.aurea.data.FakeBookDao
import com.artur282.aurea.data.FakeChapterDao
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
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/**
 * Contrato de [ReproductorViewModel]: arranque y reanudación con rebobinado,
 * espejo del estado del reproductor, mapeo de velocidad (recorte y paso),
 * capítulos navegables y temporizador de apagado con reloj virtual.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class ReproductorViewModelTest {

    private val dispatcher = StandardTestDispatcher()
    private val playback = FakePlaybackController()
    private val ajustes = FakeAjustesDeReproduccion()
    private lateinit var bookDao: FakeBookDao
    private lateinit var chapterDao: FakeChapterDao
    private lateinit var jobDao: FakeConversionJobDao

    @Before
    fun configurar() {
        Dispatchers.setMain(dispatcher)
        bookDao = FakeBookDao()
        chapterDao = FakeChapterDao()
        jobDao = FakeConversionJobDao()
        bookDao.stored[BOOK_ID] = BookEntity(
            id = BOOK_ID,
            title = "Ficciones",
            author = "Jorge Luis Borges",
            sourcePath = "sources/$BOOK_ID.epub",
            coverPath = "covers/$BOOK_ID.jpg",
            addedAt = INSTANT,
        )
    }

    @After
    fun restaurar() {
        Dispatchers.resetMain()
    }

    @Test
    fun `arranca la reproduccion al abrir y no la repite si ya suena`() = runTest(dispatcher) {
        viewModel()
        advanceUntilIdle()
        assertEquals(listOf(BOOK_ID), playback.librosReproducidos)

        val yaSonando = FakePlaybackController(
            PlayerUiState(bookId = BOOK_ID, hasMedia = true, positionMs = 60_000),
        )
        viewModel(playback = yaSonando)
        advanceUntilIdle()
        assertTrue(yaSonando.librosReproducidos.isEmpty())
    }

    @Test
    fun `rebobina la posicion de reanudacion segun el ajuste una sola vez`() = runTest(dispatcher) {
        ajustes.setRebobinadoSegundos(15)
        playback.alReproducir = { playback.emitir { copy(positionMs = 30_000) } }

        viewModel()
        advanceUntilIdle()

        assertEquals(listOf(15_000L), playback.seeks)
        playback.emitir { copy(positionMs = 29_000) }
        advanceUntilIdle()
        assertEquals(1, playback.seeks.size)
    }

    @Test
    fun `un inicio explicito salta al capitulo y a la posicion pedidos sin rebobinar`() =
        runTest(dispatcher) {
            ajustes.setRebobinadoSegundos(15)
            playback.alReproducir = { playback.emitir { copy(positionMs = 30_000) } }

            viewModel(capituloInicial = 2, posicionInicial = 12_000)
            advanceUntilIdle()

            assertEquals(listOf(2), playback.capitulosBuscados)
            assertEquals(listOf(12_000L), playback.seeks)
        }

    @Test
    fun `no rebobina si la posicion guardada es menor que el ajuste`() = runTest(dispatcher) {
        ajustes.setRebobinadoSegundos(30)
        playback.alReproducir = { playback.emitir { copy(positionMs = 8_000) } }

        viewModel()
        advanceUntilIdle()

        assertTrue(playback.seeks.isEmpty())
    }

    @Test
    fun `espeja posicion duracion velocidad y titulo del reproductor`() = runTest(dispatcher) {
        val viewModel = viewModel()
        advanceUntilIdle()

        playback.emitir {
            copy(
                chapterIndex = 12,
                title = "La biblioteca de Babel",
                positionMs = 18_420,
                durationMs = 2_710_000,
                isPlaying = true,
                speed = 1.25f,
            )
        }
        advanceUntilIdle()

        val state = viewModel.uiState.value
        assertEquals(12, state.chapterIndex)
        assertEquals("La biblioteca de Babel", state.chapterTitle)
        assertEquals(18_420L, state.positionMs)
        assertEquals(2_710_000L, state.durationMs)
        assertTrue(state.isPlaying)
        assertEquals(1.25f, state.speed)
        assertEquals("Ficciones", state.bookTitle)
        assertEquals("Jorge Luis Borges", state.author)
        assertEquals("covers/$BOOK_ID.jpg", state.coverPath)
        assertNull(state.sleepRestanteMs)
    }

    @Test
    fun `un error del reproductor se publica y se limpia`() = runTest(dispatcher) {
        val viewModel = viewModel()
        advanceUntilIdle()

        playback.emitir { copy(error = "No se pudo reproducir (ERROR_CODE_IO_FILE_NOT_FOUND)") }
        advanceUntilIdle()
        assertEquals(
            "No se pudo reproducir (ERROR_CODE_IO_FILE_NOT_FOUND)",
            viewModel.uiState.value.error,
        )

        playback.emitir { copy(error = null) }
        advanceUntilIdle()
        assertNull(viewModel.uiState.value.error)
    }

    @Test
    fun `la velocidad por defecto se aplica al arrancar`() = runTest(dispatcher) {
        val ajustes = FakeAjustesDeReproduccion(velocidadInicial = 1.25f)
        val viewModel = viewModel(ajustes = ajustes)
        advanceUntilIdle()

        assertEquals(listOf(1.25f), playback.velocidades)
        assertEquals(1.25f, viewModel.uiState.value.speed)
    }

    @Test
    fun `la velocidad se recorta al rango y se redondea al paso de 005`() = runTest(dispatcher) {
        val viewModel = viewModel()
        advanceUntilIdle()

        viewModel.onSpeed(0.1f)
        advanceUntilIdle()
        assertEquals(0.5f, playback.velocidades.last())
        assertEquals(0.5f, viewModel.uiState.value.speed)

        viewModel.onSpeed(4.2f)
        advanceUntilIdle()
        assertEquals(3f, playback.velocidades.last())

        viewModel.onSpeed(1.237f)
        advanceUntilIdle()
        assertEquals(1.25f, playback.velocidades.last())

        assertEquals(listOf(0.5f, 3f, 1.25f), ajustes.velocidadesGuardadas)
    }

    @Test
    fun `el rebobinado elegido se expone y se persiste`() = runTest(dispatcher) {
        val viewModel = viewModel()
        advanceUntilIdle()

        viewModel.onRebobinar(30)
        advanceUntilIdle()

        assertEquals(30, viewModel.uiState.value.rebobinadoSegundos)
        assertEquals(listOf(30), ajustes.rebobinadosGuardados)
    }

    @Test
    fun `los capitulos se mapean con su estado y solo los listos navegan`() = runTest(dispatcher) {
        chapterDao.seed(
            listOf(
                ChapterEntity(BOOK_ID, 0, "Uno", 100, durationMs = 60_000),
                ChapterEntity(BOOK_ID, 1, "Dos", 200),
                ChapterEntity(BOOK_ID, 2, null, 300),
            ),
        )
        jobDao.seed(
            listOf(
                job(0, JobState.DONE),
                job(1, JobState.RUNNING, progress = 40),
            ),
        )
        val viewModel = viewModel()
        advanceUntilIdle()

        val capitulos = viewModel.uiState.value.chapters
        assertEquals(listOf(0, 1, 2), capitulos.map { it.index })
        assertEquals(listOf("Uno", "Dos", "Capítulo 3"), capitulos.map { it.title })
        assertEquals(listOf(JobState.DONE, JobState.RUNNING, null), capitulos.map { it.state })
        assertEquals(listOf(true, false, false), capitulos.map { it.navigable })

        viewModel.onCapitulo(1)
        viewModel.onCapitulo(99)
        advanceUntilIdle()
        assertTrue(playback.capitulosBuscados.isEmpty())

        viewModel.onCapitulo(0)
        advanceUntilIdle()
        assertEquals(listOf(0), playback.capitulosBuscados)
    }

    @Test
    fun `onRetroceder y onAvanzar saltan 10 y 30 segundos con recorte`() = runTest(dispatcher) {
        val viewModel = viewModel()
        advanceUntilIdle()
        playback.emitir { copy(hasMedia = true, positionMs = 12_000, durationMs = 60_000) }
        advanceUntilIdle()

        viewModel.onRetroceder()
        viewModel.onAvanzar()
        advanceUntilIdle()
        assertEquals(listOf(2_000L, 42_000L), playback.seeks)

        playback.emitir { copy(positionMs = 5_000) }
        advanceUntilIdle()
        viewModel.onRetroceder()
        advanceUntilIdle()
        assertEquals(0L, playback.seeks.last())

        playback.emitir { copy(positionMs = 50_000) }
        advanceUntilIdle()
        viewModel.onAvanzar()
        advanceUntilIdle()
        assertEquals(60_000L, playback.seeks.last())
    }

    @Test
    fun `onSeekTo nunca lleva a posiciones negativas`() = runTest(dispatcher) {
        val viewModel = viewModel()
        advanceUntilIdle()

        viewModel.onSeekTo(-7_000)
        advanceUntilIdle()

        assertEquals(listOf(0L), playback.seeks)
    }

    @Test
    fun `un seek manual guarda el punto de origen en el historial`() = runTest(dispatcher) {
        val viewModel = viewModel()
        advanceUntilIdle()
        playback.emitir { copy(hasMedia = true, chapterIndex = 3, positionMs = 42_000) }
        advanceUntilIdle()

        viewModel.onSeekTo(90_000)
        advanceUntilIdle()

        val state = viewModel.uiState.value
        assertEquals(
            listOf(Salto(3, 42_000L, EtiquetasDeSalto.SALTO_MANUAL)),
            state.historial,
        )
        assertTrue(state.puedeVolver)
    }

    @Test
    fun `un cambio de capitulo guarda el punto de origen antes de saltar`() = runTest(dispatcher) {
        chapterDao.seed(
            listOf(
                ChapterEntity(BOOK_ID, 0, "Uno", 100),
                ChapterEntity(BOOK_ID, 1, "Dos", 100),
            ),
        )
        jobDao.seed(listOf(job(0, JobState.DONE), job(1, JobState.DONE)))
        val viewModel = viewModel()
        advanceUntilIdle()
        playback.emitir { copy(hasMedia = true, chapterIndex = 1, positionMs = 5_000) }
        advanceUntilIdle()

        viewModel.onCapitulo(0)
        advanceUntilIdle()

        assertEquals(listOf(0), playback.capitulosBuscados)
        assertEquals(
            listOf(Salto(1, 5_000L, EtiquetasDeSalto.CAMBIO_DE_CAPITULO)),
            viewModel.uiState.value.historial,
        )
    }

    @Test
    fun `los capitulos no navegables no dejan salto en el historial`() = runTest(dispatcher) {
        chapterDao.seed(listOf(ChapterEntity(BOOK_ID, 0, "Uno", 100)))
        jobDao.seed(listOf(job(0, JobState.RUNNING, progress = 20)))
        val viewModel = viewModel()
        advanceUntilIdle()
        playback.emitir { copy(hasMedia = true, positionMs = 7_000) }
        advanceUntilIdle()

        viewModel.onCapitulo(0)
        advanceUntilIdle()

        assertTrue(playback.capitulosBuscados.isEmpty())
        assertTrue(viewModel.uiState.value.historial.isEmpty())
    }

    @Test
    fun `volver al salto anterior mueve el audio y no registra el retorno`() = runTest(dispatcher) {
        val viewModel = viewModel()
        advanceUntilIdle()
        playback.emitir { copy(hasMedia = true, chapterIndex = 2, positionMs = 10_000) }
        advanceUntilIdle()
        viewModel.onSeekTo(50_000)
        advanceUntilIdle()
        playback.emitir { copy(chapterIndex = 4, positionMs = 80_000) }
        advanceUntilIdle()

        viewModel.volverAlSaltoAnterior()
        advanceUntilIdle()

        assertEquals(listOf(2), playback.capitulosBuscados)
        assertEquals(10_000L, playback.seeks.last())
        assertTrue(viewModel.uiState.value.historial.isEmpty())
        assertFalse(viewModel.uiState.value.puedeVolver)
    }

    @Test
    fun `volver sin historial no mueve el audio`() = runTest(dispatcher) {
        val viewModel = viewModel()
        advanceUntilIdle()

        viewModel.volverAlSaltoAnterior()
        advanceUntilIdle()

        assertTrue(playback.seeks.isEmpty())
        assertFalse(viewModel.uiState.value.puedeVolver)
    }

    @Test
    fun `tocar una entrada del historial salta sin quitarla`() = runTest(dispatcher) {
        val viewModel = viewModel()
        advanceUntilIdle()
        playback.emitir { copy(hasMedia = true, chapterIndex = 2, positionMs = 10_000) }
        advanceUntilIdle()
        viewModel.onSeekTo(50_000)
        advanceUntilIdle()
        val salto = viewModel.uiState.value.historial.single()

        viewModel.onSaltoDelHistorial(salto)
        advanceUntilIdle()

        assertEquals(10_000L, playback.seeks.last())
        assertEquals(listOf(salto), viewModel.uiState.value.historial)
    }

    @Test
    fun `un marcador guarda el punto de origen con su etiqueta`() = runTest(dispatcher) {
        val viewModel = viewModel()
        advanceUntilIdle()
        playback.emitir { copy(hasMedia = true, chapterIndex = 1, positionMs = 33_000) }
        advanceUntilIdle()

        viewModel.registrarSaltoAMarcador()
        advanceUntilIdle()

        assertEquals(
            listOf(Salto(1, 33_000L, EtiquetasDeSalto.MARCADOR)),
            viewModel.uiState.value.historial,
        )
    }

    @Test
    fun `retroceder y avanzar dejan cada salto manual en el historial`() = runTest(dispatcher) {
        val viewModel = viewModel()
        advanceUntilIdle()
        playback.emitir { copy(hasMedia = true, positionMs = 12_000) }
        advanceUntilIdle()

        viewModel.onRetroceder()
        advanceUntilIdle()
        viewModel.onAvanzar()
        advanceUntilIdle()

        assertEquals(
            listOf(2_000L, 12_000L),
            viewModel.uiState.value.historial.map { it.positionMs },
        )
    }

    @Test
    fun `el historial se limpia al cambiar de libro`() = runTest(dispatcher) {
        val viewModel = viewModel()
        advanceUntilIdle()
        playback.emitir { copy(hasMedia = true, positionMs = 10_000) }
        advanceUntilIdle()
        viewModel.onSeekTo(20_000)
        advanceUntilIdle()
        assertTrue(viewModel.uiState.value.puedeVolver)

        playback.emitir { copy(bookId = "otro-libro", positionMs = 0) }
        advanceUntilIdle()

        assertTrue(viewModel.uiState.value.historial.isEmpty())
        assertFalse(viewModel.uiState.value.puedeVolver)
    }

    @Test
    fun `el rebobinado automatico al reanudar no entra al historial`() = runTest(dispatcher) {
        var nowMs = 1_000_000L
        val policy = SmartRewindPolicy(clock = { nowMs })
        val viewModel = viewModel(smartRewind = policy)
        advanceUntilIdle()
        playback.emitir {
            copy(bookId = BOOK_ID, hasMedia = true, isPlaying = true, positionMs = 120_000)
        }
        advanceUntilIdle()
        playback.emitir { copy(isPlaying = false) }
        advanceUntilIdle()

        nowMs += SmartRewindPolicy.LONG_PAUSE_MS + 1
        playback.emitir { copy(isPlaying = true) }
        advanceUntilIdle()

        assertEquals(116_000L, playback.seeks.last())
        assertTrue(viewModel.uiState.value.historial.isEmpty())
        assertFalse(viewModel.uiState.value.puedeVolver)
    }

    @Test
    fun `el temporizador cuenta atras y pausa al llegar a cero`() = runTest(dispatcher) {
        val viewModel = viewModel()
        advanceUntilIdle()
        playback.emitir { copy(hasMedia = true, isPlaying = true) }

        viewModel.onSleep(TemporizadorApagado.Duracion(5))
        advanceTimeBy(299_000)
        runCurrent()

        assertEquals(TemporizadorApagado.Duracion(5), viewModel.uiState.value.sleepActivo)
        assertEquals(1_000L, viewModel.uiState.value.sleepRestanteMs)
        assertEquals(0, playback.toggles)

        advanceTimeBy(1_000)
        runCurrent()

        assertEquals(1, playback.toggles)
        assertEquals(TemporizadorApagado.Inactivo, viewModel.uiState.value.sleepActivo)
        assertNull(viewModel.uiState.value.sleepRestanteMs)
    }

    @Test
    fun `el fundido baja el volumen en los ultimos 30 segundos y lo restaura`() = runTest(dispatcher) {
        val viewModel = viewModel()
        advanceUntilIdle()
        playback.emitir { copy(hasMedia = true, isPlaying = true) }

        viewModel.onSleep(TemporizadorApagado.Duracion(5), fade = true)
        advanceTimeBy(269_000)
        runCurrent()
        assertEquals(31_000L, viewModel.uiState.value.sleepRestanteMs)
        assertTrue(playback.volumenes.isEmpty())

        advanceTimeBy(1_000)
        runCurrent()
        assertEquals(1f, playback.volumenes.last())

        advanceTimeBy(29_000)
        runCurrent()
        assertTrue(playback.volumenes.last() < 0.1f)

        advanceTimeBy(1_000)
        runCurrent()
        assertEquals(1, playback.toggles)
        assertEquals(1f, playback.volumenes.last())
        assertEquals(TemporizadorApagado.Inactivo, viewModel.uiState.value.sleepActivo)
    }

    @Test
    fun `desactivar el temporizador no pausa y restaura el volumen`() = runTest(dispatcher) {
        val viewModel = viewModel()
        advanceUntilIdle()
        playback.emitir { copy(hasMedia = true, isPlaying = true) }

        viewModel.onSleep(TemporizadorApagado.Duracion(5), fade = true)
        advanceTimeBy(281_000)
        runCurrent()
        assertTrue(playback.volumenes.last() < 1f)

        viewModel.onSleep(TemporizadorApagado.Inactivo)
        advanceUntilIdle()

        assertEquals(TemporizadorApagado.Inactivo, viewModel.uiState.value.sleepActivo)
        assertEquals(1f, playback.volumenes.last())
        assertEquals(0, playback.toggles)

        advanceTimeBy(120_000)
        runCurrent()
        assertEquals(0, playback.toggles)
    }

    @Test
    fun `reprogramar el temporizador restaura el volumen del fundido`() = runTest(dispatcher) {
        val viewModel = viewModel()
        advanceUntilIdle()
        playback.emitir { copy(hasMedia = true, isPlaying = true) }

        viewModel.onSleep(TemporizadorApagado.Duracion(5), fade = true)
        advanceTimeBy(281_000)
        runCurrent()
        assertTrue(playback.volumenes.last() < 1f)

        viewModel.onSleep(TemporizadorApagado.Duracion(15), fade = false)
        runCurrent()

        assertEquals(1f, playback.volumenes.last())
        assertEquals(TemporizadorApagado.Duracion(15), viewModel.uiState.value.sleepActivo)
        advanceTimeBy(60_000)
        runCurrent()
        assertEquals(0, playback.toggles)
    }

    @Test
    fun `fin de capitulo pausa cuando cambia el capitulo`() = runTest(dispatcher) {
        val viewModel = viewModel()
        advanceUntilIdle()
        playback.emitir { copy(hasMedia = true, isPlaying = true, chapterIndex = 0) }

        viewModel.onSleep(TemporizadorApagado.FinDeCapitulo)
        advanceUntilIdle()
        assertEquals(0, playback.toggles)

        playback.emitir { copy(chapterIndex = 1) }
        advanceUntilIdle()

        assertEquals(1, playback.toggles)
        assertEquals(TemporizadorApagado.Inactivo, viewModel.uiState.value.sleepActivo)
    }

    @Test
    fun `fin de frase pausa al llegar al final de la frase`() = runTest(dispatcher) {
        val viewModel = viewModel()
        advanceUntilIdle()
        playback.emitir { copy(hasMedia = true, isPlaying = true, positionMs = 1_000) }

        viewModel.onSleepFinDeFrase(5_000)
        advanceUntilIdle()
        assertEquals(TemporizadorApagado.FinDeFrase, viewModel.uiState.value.sleepActivo)

        playback.emitir { copy(positionMs = 4_999) }
        advanceUntilIdle()
        assertEquals(0, playback.toggles)

        playback.emitir { copy(positionMs = 5_000) }
        advanceUntilIdle()

        assertEquals(1, playback.toggles)
        assertEquals(TemporizadorApagado.Inactivo, viewModel.uiState.value.sleepActivo)
        assertNull(viewModel.uiState.value.sleepRestanteMs)
    }

    @Test
    fun `fin de frase pausa si el capitulo cambia antes del final`() = runTest(dispatcher) {
        val viewModel = viewModel()
        advanceUntilIdle()
        playback.emitir { copy(hasMedia = true, isPlaying = true, chapterIndex = 0) }

        viewModel.onSleepFinDeFrase(999_000)
        advanceUntilIdle()
        assertEquals(0, playback.toggles)

        playback.emitir { copy(chapterIndex = 1) }
        advanceUntilIdle()

        assertEquals(1, playback.toggles)
        assertEquals(TemporizadorApagado.Inactivo, viewModel.uiState.value.sleepActivo)
    }

    @Test
    fun `fin de frase exige un final positivo`() = runTest(dispatcher) {
        val viewModel = viewModel()
        advanceUntilIdle()

        assertThrows(IllegalArgumentException::class.java) {
            viewModel.onSleepFinDeFrase(0)
        }
        assertThrows(IllegalArgumentException::class.java) {
            viewModel.onSleepFinDeFrase(-1)
        }
    }

    @Test
    fun `onSleep con fin de frase cae a fin de capitulo sin final conocido`() =
        runTest(dispatcher) {
            val viewModel = viewModel()
            advanceUntilIdle()
            playback.emitir { copy(hasMedia = true, isPlaying = true, chapterIndex = 0) }

            viewModel.onSleep(TemporizadorApagado.FinDeFrase)
            advanceUntilIdle()
            assertEquals(TemporizadorApagado.FinDeCapitulo, viewModel.uiState.value.sleepActivo)

            playback.emitir { copy(chapterIndex = 1) }
            advanceUntilIdle()

            assertEquals(1, playback.toggles)
            assertEquals(TemporizadorApagado.Inactivo, viewModel.uiState.value.sleepActivo)
        }

    @Test
    fun `las opciones de minutos del temporizador rechazan valores fuera de catalogo`() {
        var fallo = false
        try {
            TemporizadorApagado.Duracion(7)
        } catch (esperado: IllegalArgumentException) {
            fallo = true
        }
        assertTrue(fallo)
    }

    private fun viewModel(
        playback: FakePlaybackController = this.playback,
        ajustes: FakeAjustesDeReproduccion = this.ajustes,
        capituloInicial: Int? = null,
        posicionInicial: Long? = null,
        smartRewind: SmartRewindPolicy = SmartRewindPolicy(),
    ): ReproductorViewModel = ReproductorViewModel(
        bookId = BOOK_ID,
        playback = playback,
        chapters = ChapterRepository(chapterDao),
        jobs = ConversionJobRepository(jobDao) { INSTANT },
        books = BookRepository(bookDao) { INSTANT },
        ajustes = ajustes,
        capituloInicial = capituloInicial,
        posicionInicial = posicionInicial,
        smartRewind = smartRewind,
    )

    private fun job(
        index: Int,
        state: JobState,
        progress: Int = 0,
    ) = ConversionJobEntity(
        bookId = BOOK_ID,
        chapterIndex = index,
        state = state,
        progress = progress,
        audioPath = "$index.ogg".takeIf { state == JobState.DONE },
        sidecarPath = "$index.json".takeIf { state == JobState.DONE },
        updatedAt = INSTANT,
    )

    private companion object {
        const val BOOK_ID = "libro-reproductor-test"
        const val INSTANT = 1_700_000_000_000L
    }
}
