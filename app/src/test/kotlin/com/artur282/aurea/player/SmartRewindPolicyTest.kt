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
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test

/**
 * Contrato de [SmartRewindPolicy]: una pausa corta no rebobina; una pausa de
 * más de diez minutos retrocede cuatro segundos, se recorta a cero y prefiere
 * el inicio de la frase activa. La reconexión de auriculares rebobina aunque
 * la pausa haya sido corta. La segunda mitad cubre el cableado en
 * [ReproductorViewModel]: el rebobinado manual manda sobre el inteligente.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class SmartRewindPolicyTest {

    private val dispatcher = StandardTestDispatcher()
    private val playback = FakePlaybackController()
    private val ajustes = FakeAjustesDeReproduccion()
    private lateinit var bookDao: FakeBookDao
    private lateinit var chapterDao: FakeChapterDao
    private lateinit var jobDao: FakeConversionJobDao

    private var nowMs = 1_000_000L
    private val policy = SmartRewindPolicy(clock = { nowMs })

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
    fun `short pause does not rewind`() {
        policy.onPaused()
        nowMs += 9 * 60_000L

        assertNull(policy.onResumed(positionMs = 180_000L))
    }

    @Test
    fun `a pause of exactly ten minutes is still short`() {
        policy.onPaused()
        nowMs += SmartRewindPolicy.LONG_PAUSE_MS

        assertNull(policy.onResumed(positionMs = 180_000L))
    }

    @Test
    fun `a long pause rewinds four seconds`() {
        policy.onPaused()
        nowMs += SmartRewindPolicy.LONG_PAUSE_MS + 1

        val rewind = policy.onResumed(positionMs = 180_000L)

        assertEquals(SmartRewindTrigger.LONG_PAUSE, rewind?.trigger)
        assertEquals(176_000L, rewind?.targetMs)
        assertEquals(4_000L, rewind?.rewindMs)
    }

    @Test
    fun `rewind clamps at zero`() {
        policy.onPaused()
        nowMs += SmartRewindPolicy.LONG_PAUSE_MS + 1

        val rewind = policy.onResumed(positionMs = 2_500L)

        assertEquals(0L, rewind?.targetMs)
        assertEquals(2_500L, rewind?.rewindMs)
    }

    @Test
    fun `rewind at zero does not seek`() {
        policy.onPaused()
        nowMs += SmartRewindPolicy.LONG_PAUSE_MS + 1

        assertNull(policy.onResumed(positionMs = 0L))
    }

    @Test
    fun `sentence start wins over the fixed backoff`() {
        policy.onPaused()
        nowMs += SmartRewindPolicy.LONG_PAUSE_MS + 1

        val rewind = policy.onResumed(positionMs = 180_000L, sentenceStartMs = 173_500L)

        assertEquals(173_500L, rewind?.targetMs)
        assertEquals(6_500L, rewind?.rewindMs)
    }

    @Test
    fun `a stale sentence start falls back to the fixed backoff`() {
        policy.onPaused()
        nowMs += SmartRewindPolicy.LONG_PAUSE_MS + 1

        val rewind = policy.onResumed(positionMs = 180_000L, sentenceStartMs = 181_000L)

        assertEquals(176_000L, rewind?.targetMs)
    }

    @Test
    fun `headphone reconnection rewinds despite a short pause`() {
        policy.onPaused()
        nowMs += 30_000L

        val rewind = policy.onResumed(
            positionMs = 180_000L,
            headphonesReconnected = true,
        )

        assertEquals(SmartRewindTrigger.HEADPHONES_RECONNECTED, rewind?.trigger)
        assertEquals(176_000L, rewind?.targetMs)
    }

    @Test
    fun `a resume without a pause does not rewind`() {
        assertNull(policy.onResumed(positionMs = 90_000L))
    }

    @Test
    fun `each pause yields at most one rewind`() {
        policy.onPaused()
        nowMs += SmartRewindPolicy.LONG_PAUSE_MS + 1

        assertEquals(176_000L, policy.onResumed(positionMs = 180_000L)?.targetMs)
        assertNull(policy.onResumed(positionMs = 180_000L))
    }

    @Test
    fun `cancel forgets the pending pause`() {
        policy.onPaused()
        policy.cancel()
        nowMs += SmartRewindPolicy.LONG_PAUSE_MS + 1

        assertNull(policy.onResumed(positionMs = 180_000L))
    }

    @Test
    fun `a long pause resumed in the view model seeks to the sentence start`() =
        runTest(dispatcher) {
            val viewModel = viewModel(policy)
            advanceUntilIdle()

            playback.emitir {
                copy(bookId = BOOK_ID, hasMedia = true, isPlaying = true, positionMs = 120_000)
            }
            advanceUntilIdle()
            playback.emitir { copy(isPlaying = false) }
            advanceUntilIdle()

            viewModel.onActiveSentenceStart(117_500L)
            nowMs += SmartRewindPolicy.LONG_PAUSE_MS + 1
            playback.emitir { copy(isPlaying = true) }
            advanceUntilIdle()

            assertEquals(117_500L, playback.seeks.last())
        }

    @Test
    fun `a short pause resumed in the view model does not seek`() = runTest(dispatcher) {
        val viewModel = viewModel(policy)
        advanceUntilIdle()

        playback.emitir {
            copy(bookId = BOOK_ID, hasMedia = true, isPlaying = true, positionMs = 120_000)
        }
        advanceUntilIdle()
        playback.emitir { copy(isPlaying = false) }
        advanceUntilIdle()

        nowMs += 60_000L
        playback.emitir { copy(isPlaying = true) }
        advanceUntilIdle()

        assertEquals(emptyList<Long>(), playback.seeks)
        assertEquals("espejo intacto", 120_000L, viewModel.uiState.value.positionMs)
    }

    @Test
    fun `a manual seek wins over the smart rewind`() = runTest(dispatcher) {
        val viewModel = viewModel(policy)
        advanceUntilIdle()

        playback.emitir {
            copy(bookId = BOOK_ID, hasMedia = true, isPlaying = true, positionMs = 120_000)
        }
        advanceUntilIdle()
        playback.emitir { copy(isPlaying = false) }
        advanceUntilIdle()

        nowMs += SmartRewindPolicy.LONG_PAUSE_MS + 1
        viewModel.onSeekTo(60_000L)
        playback.emitir { copy(isPlaying = true) }
        advanceUntilIdle()

        assertEquals(listOf(60_000L), playback.seeks)
    }

    private fun viewModel(policy: SmartRewindPolicy): ReproductorViewModel = ReproductorViewModel(
        bookId = BOOK_ID,
        playback = playback,
        chapters = ChapterRepository(chapterDao),
        jobs = ConversionJobRepository(jobDao) { INSTANT },
        books = BookRepository(bookDao) { INSTANT },
        ajustes = ajustes,
        smartRewind = policy,
    )

    private companion object {
        const val BOOK_ID = "libro-smart-rewind-test"
        const val INSTANT = 1_700_000_000_000L
    }
}
