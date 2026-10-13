package com.artur282.audilibros.almacenamiento

import com.artur282.audilibros.conversion.ConversionStorage
import com.artur282.audilibros.data.BookEntity
import com.artur282.audilibros.data.BookRepository
import com.artur282.audilibros.data.ConversionJobEntity
import com.artur282.audilibros.data.ConversionJobRepository
import com.artur282.audilibros.data.FakeBookDao
import com.artur282.audilibros.data.FakeConversionJobDao
import com.artur282.audilibros.data.JobState
import com.artur282.audilibros.data.LibraryRow
import com.artur282.audilibros.data.settings.AjustesDeCache
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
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
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

/**
 * Contrato de [AlmacenamientoViewModel]: publica uso, límite y libros
 * anclables; anclar y cambiar el límite persisten; y liberar escuchados
 * respeta el libro que suena además de refrescar uso y reporte.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class AlmacenamientoViewModelTest {

    @get:Rule
    val temporaryFolder = TemporaryFolder()

    private val dispatcher = StandardTestDispatcher()

    private lateinit var storage: ConversionStorage
    private lateinit var jobDao: FakeConversionJobDao
    private lateinit var bookDao: FakeBookDao
    private lateinit var settings: FakeAjustesDeCache
    private lateinit var cache: CacheManager
    private lateinit var libros: BookRepository

    @Before
    fun configurar() {
        Dispatchers.setMain(dispatcher)
        storage = ConversionStorage(temporaryFolder.newFolder("files"))
        jobDao = FakeConversionJobDao()
        bookDao = FakeBookDao()
        settings = FakeAjustesDeCache()
        cache = CacheManager(storage, ConversionJobRepository(jobDao) { INSTANT })
        libros = BookRepository(bookDao) { INSTANT }
    }

    @After
    fun restaurar() {
        Dispatchers.resetMain()
    }

    @Test
    fun `publica uso, limite y libros anclables`() = runTest(dispatcher) {
        publicar("libro", 0)
        bookDao.library.value = listOf(fila("libro", "Ficciones", pinned = true))
        settings.flow.value = 8 * AjustesDeCache.GIB

        val viewModel = viewModel()
        advanceUntilIdle()

        val state = viewModel.uiState.value
        assertEquals(AUDIO_BYTES + SIDECAR_BYTES, state.usage.audioBytes)
        assertEquals(8 * AjustesDeCache.GIB, state.limiteBytes)
        assertEquals(listOf("libro"), state.libros.map { it.id })
        assertTrue(state.libros.single().pinned)
        assertEquals(VOCES_BYTES, state.vocesBytes)
        assertFalse(state.cargando)
    }

    @Test
    fun `anclar persiste la preferencia del libro`() = runTest(dispatcher) {
        bookDao.stored[BOOK_ID] = libro()
        val viewModel = viewModel()
        advanceUntilIdle()

        viewModel.onAnclar(BOOK_ID, true)
        advanceUntilIdle()

        assertTrue(bookDao.stored[BOOK_ID]!!.pinned)
    }

    @Test
    fun `cambiar el limite lo persiste en ajustes`() = runTest(dispatcher) {
        val viewModel = viewModel()
        advanceUntilIdle()

        viewModel.onLimite(2 * AjustesDeCache.GIB)
        advanceUntilIdle()

        assertEquals(2 * AjustesDeCache.GIB, settings.flow.value)
        assertEquals(2 * AjustesDeCache.GIB, viewModel.uiState.value.limiteBytes)
    }

    @Test
    fun `liberar escuchados respeta el libro sonando y publica el reporte`() =
        runTest(dispatcher) {
            val sonando = publicar("libro-sonando", 0)
            val otro = publicar("libro-otro", 0)
            val viewModel = viewModel(playingBookId = "libro-sonando")
            advanceUntilIdle()

            viewModel.onLiberarEscuchados()
            advanceUntilIdle()

            val state = viewModel.uiState.value
            assertTrue(File(sonando.audioPath!!).exists())
            assertFalse(File(otro.audioPath!!).exists())
            assertEquals(1, state.reporte?.chapters)
            assertEquals(AUDIO_BYTES + SIDECAR_BYTES, state.reporte?.freedBytes)
            assertEquals(AUDIO_BYTES + SIDECAR_BYTES, state.usage.audioBytes)
            assertFalse(state.ocupado)
        }

    @Test
    fun `ajustar al limite desaloja solo lo necesario`() = runTest(dispatcher) {
        publicar("libro-viejo", 0, updatedAt = INSTANT)
        publicar("libro-nuevo", 0, updatedAt = INSTANT + 10)
        settings.flow.value = AUDIO_BYTES + SIDECAR_BYTES
        val viewModel = viewModel()
        advanceUntilIdle()

        viewModel.onAjustarAlLimite()
        advanceUntilIdle()

        val state = viewModel.uiState.value
        assertEquals(1, state.reporte?.chapters)
        assertEquals(AUDIO_BYTES + SIDECAR_BYTES, state.reporte?.freedBytes)
        assertEquals(AUDIO_BYTES + SIDECAR_BYTES, state.usage.audioBytes)
        assertFalse(state.superaLimite)
    }

    @Test
    fun `sin audio que liberar el reporte queda vacio`() = runTest(dispatcher) {
        val viewModel = viewModel()
        advanceUntilIdle()

        viewModel.onLiberarEscuchados()
        advanceUntilIdle()

        assertEquals(0, viewModel.uiState.value.reporte?.chapters)
        assertEquals(0L, viewModel.uiState.value.reporte?.freedBytes)
    }

    private fun viewModel(playingBookId: String? = null): AlmacenamientoViewModel =
        AlmacenamientoViewModel(
            cache = cache,
            books = libros,
            settings = settings,
            playingBookId = { playingBookId },
            vocesBytes = { VOCES_BYTES },
            ioDispatcher = dispatcher,
        )

    private fun publicar(
        bookId: String,
        chapterIndex: Int,
        updatedAt: Long = INSTANT,
    ): ConversionJobEntity {
        val audio = escribir(File(storage.audioRoot, "$bookId/$chapterIndex.ogg"), AUDIO_BYTES)
        val sidecar = escribir(File(storage.audioRoot, "$bookId/$chapterIndex.json"), SIDECAR_BYTES)
        val job = ConversionJobEntity(
            bookId = bookId,
            chapterIndex = chapterIndex,
            state = JobState.DONE,
            progress = 100,
            attempts = 1,
            audioPath = audio.absolutePath,
            sidecarPath = sidecar.absolutePath,
            updatedAt = updatedAt,
        )
        jobDao.seed(listOf(job))
        jobDao.seedListening(bookId, chapterIndex = chapterIndex + 1, updatedAt = updatedAt)
        return job
    }

    private fun fila(bookId: String, title: String, pinned: Boolean) = LibraryRow(
        book = libro(bookId, title).copy(pinned = pinned),
        runningProgress = null,
        doneChapters = 0,
        totalChapters = 0,
    )

    private fun libro(bookId: String = BOOK_ID, title: String = "Ficciones") = BookEntity(
        id = bookId,
        title = title,
        sourcePath = "sources/$bookId.epub",
        addedAt = INSTANT,
    )

    private fun escribir(file: File, bytes: Long): File {
        file.parentFile?.mkdirs()
        file.writeBytes(ByteArray(bytes.toInt()))
        return file
    }

    private class FakeAjustesDeCache(
        initial: Long = AjustesDeCache.LIMITE_POR_DEFECTO,
    ) : AjustesDeCache {

        val flow = MutableStateFlow(initial)

        override val cacheLimitBytes: Flow<Long> = flow

        override suspend fun setCacheLimitBytes(bytes: Long) {
            require(bytes > 0) { "El límite de caché debe ser positivo: $bytes" }
            flow.value = bytes
        }
    }

    private companion object {
        const val BOOK_ID = "libro-almacenamiento-test"
        const val INSTANT = 1_700_000_000_000L
        const val AUDIO_BYTES = 1024L
        const val SIDECAR_BYTES = 128L
        const val VOCES_BYTES = 48_000_000L
    }
}
