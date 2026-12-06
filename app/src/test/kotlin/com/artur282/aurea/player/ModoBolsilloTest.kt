package com.artur282.aurea.player

import com.artur282.aurea.data.BookRepository
import com.artur282.aurea.data.ChapterRepository
import com.artur282.aurea.data.ConversionJobRepository
import com.artur282.aurea.data.FakeBookDao
import com.artur282.aurea.data.FakeChapterDao
import com.artur282.aurea.data.FakeConversionJobDao
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/**
 * Contrato del modo bolsillo: el estado se enciende y se apaga desde el
 * ViewModel, el control gigante retrocede quince segundos sin cruzar el cero
 * y la salida sólo se abre con una pulsación sostenida sobre «Desbloquear».
 */
@OptIn(ExperimentalCoroutinesApi::class)
class ModoBolsilloTest {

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
    }

    @After
    fun restaurar() {
        Dispatchers.resetMain()
    }

    @Test
    fun `pocket mode starts off and toggles from the view model`() = runTest(dispatcher) {
        val viewModel = viewModel()
        advanceUntilIdle()
        assertFalse(viewModel.uiState.value.pocketMode)

        viewModel.onPocketMode(true)
        assertTrue(viewModel.uiState.value.pocketMode)

        viewModel.onPocketMode(false)
        assertFalse(viewModel.uiState.value.pocketMode)
    }

    @Test
    fun `playback updates keep pocket mode active`() = runTest(dispatcher) {
        val viewModel = viewModel()
        advanceUntilIdle()
        viewModel.onPocketMode(true)

        playback.emitir { copy(hasMedia = true, positionMs = 5_000L, isPlaying = true) }
        advanceUntilIdle()

        assertTrue(viewModel.uiState.value.pocketMode)
    }

    @Test
    fun `pocket rewind goes fifteen seconds back`() = runTest(dispatcher) {
        val viewModel = viewModel()
        advanceUntilIdle()
        playback.emitir { copy(hasMedia = true, positionMs = 40_000L) }
        advanceUntilIdle()

        viewModel.onPocketRewind()

        assertEquals(25_000L, playback.seeks.last())
    }

    @Test
    fun `pocket rewind clamps at zero`() = runTest(dispatcher) {
        val viewModel = viewModel()
        advanceUntilIdle()
        playback.emitir { copy(hasMedia = true, positionMs = 8_000L) }
        advanceUntilIdle()

        viewModel.onPocketRewind()

        assertEquals(0L, playback.seeks.last())
    }

    @Test
    fun `a short press does not unlock`() {
        var now = 1_000L
        val guard = PocketUnlockGuard(clock = { now }, holdMs = 1_000L)

        guard.onPress()
        now += 300L

        assertFalse(guard.onRelease())
    }

    @Test
    fun `holding the unlock button unlocks`() {
        var now = 1_000L
        val guard = PocketUnlockGuard(clock = { now }, holdMs = 1_000L)

        guard.onPress()
        now += 1_000L

        assertTrue(guard.onRelease())
    }

    @Test
    fun `a cancelled press never unlocks`() {
        var now = 1_000L
        val guard = PocketUnlockGuard(clock = { now }, holdMs = 1_000L)

        guard.onPress()
        guard.onCancel()
        now += 5_000L

        assertFalse(guard.onRelease())
    }

    @Test
    fun `the unlock guard can be reused after a short press`() {
        var now = 1_000L
        val guard = PocketUnlockGuard(clock = { now }, holdMs = 1_000L)

        guard.onPress()
        now += 200L
        assertFalse(guard.onRelease())

        guard.onPress()
        now += 1_200L
        assertTrue(guard.onRelease())
    }

    private fun viewModel(): ReproductorViewModel = ReproductorViewModel(
        bookId = BOOK_ID,
        playback = playback,
        chapters = ChapterRepository(chapterDao),
        jobs = ConversionJobRepository(jobDao) { INSTANT },
        books = BookRepository(bookDao) { INSTANT },
        ajustes = ajustes,
    )

    private companion object {
        const val BOOK_ID = "libro-modo-bolsillo-test"
        const val INSTANT = 1_700_000_000_000L
    }
}
