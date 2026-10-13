package com.artur282.audilibros.biblioteca

import com.artur282.audilibros.conversion.ConversionQueue
import com.artur282.audilibros.conversion.ConversionStorage
import com.artur282.audilibros.conversion.RecordingScheduler
import com.artur282.audilibros.data.BookEntity
import com.artur282.audilibros.data.BookRepository
import com.artur282.audilibros.data.BookStatus
import com.artur282.audilibros.data.ChapterEntity
import com.artur282.audilibros.data.ChapterRepository
import com.artur282.audilibros.data.ConversionJobEntity
import com.artur282.audilibros.data.ConversionJobRepository
import com.artur282.audilibros.data.FakeBookDao
import com.artur282.audilibros.data.FakeChapterDao
import com.artur282.audilibros.data.FakeConversionJobDao
import com.artur282.audilibros.data.FakeProgressDao
import com.artur282.audilibros.data.FakeVoiceDao
import com.artur282.audilibros.data.JobState
import com.artur282.audilibros.data.ProgressEntity
import com.artur282.audilibros.data.ProgressRepository
import com.artur282.audilibros.data.VoiceEntity
import com.artur282.audilibros.data.VoiceRepository
import com.artur282.audilibros.playback.PlayerUiState
import com.artur282.audilibros.player.FakePlaybackController
import com.artur282.audilibros.player.PlaybackController
import java.io.File
import kotlinx.coroutines.CoroutineScope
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
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

/**
 * Contrato de [DetalleLibroViewModel]: mapea capítulos y trabajos a filas,
 * resume la conversión, relee el estado real de Room (anclar, voz), encola
 * capítulos por la cola de la fase 3 y borra los datos del libro.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class DetalleLibroViewModelTest {

    @get:Rule
    val temporaryFolder = TemporaryFolder()

    private val dispatcher = StandardTestDispatcher()

    private lateinit var bookDao: FakeBookDao
    private lateinit var chapterDao: FakeChapterDao
    private lateinit var jobDao: FakeConversionJobDao
    private lateinit var voiceDao: FakeVoiceDao
    private lateinit var progressDao: FakeProgressDao
    private lateinit var scheduler: RecordingScheduler
    private lateinit var storage: ConversionStorage

    @Before
    fun configurar() {
        Dispatchers.setMain(dispatcher)
        bookDao = FakeBookDao()
        chapterDao = FakeChapterDao()
        jobDao = FakeConversionJobDao()
        voiceDao = FakeVoiceDao()
        progressDao = FakeProgressDao()
        scheduler = RecordingScheduler()
        storage = ConversionStorage(temporaryFolder.newFolder("files"))
    }

    @After
    fun restaurar() {
        Dispatchers.resetMain()
    }

    @Test
    fun `mapea capitulos y trabajos a filas ordenadas con su resumen`() = runTest(dispatcher) {
        bookDao.stored[BOOK_ID] = libro()
        chapterDao.seed(
            listOf(
                ChapterEntity(BOOK_ID, 0, "Uno", 100, durationMs = 60_000),
                ChapterEntity(BOOK_ID, 1, "Dos", 200),
                ChapterEntity(BOOK_ID, 2, "Tres", 300),
            ),
        )
        jobDao.seed(
            listOf(
                trabajo(0, JobState.DONE, progress = 100),
                trabajo(1, JobState.RUNNING, progress = 40),
            ),
        )

        val viewModel = viewModel()
        advanceUntilIdle()

        val filas = viewModel.uiState.value.chapters
        assertEquals(listOf(0, 1, 2), filas.map { it.index })
        assertEquals(listOf("Uno", "Dos", "Tres"), filas.map { it.title })
        assertEquals(listOf(JobState.DONE, JobState.RUNNING, null), filas.map { it.state })
        assertEquals(listOf(100, 40, 0), filas.map { it.progress })
        assertEquals(60_000L, filas[0].durationMs)
        assertNull(filas[1].durationMs)

        val conversion = viewModel.uiState.value.convertState
        assertEquals(3, conversion.total)
        assertEquals(1, conversion.done)
        assertEquals(1, conversion.running)
        assertEquals(0, conversion.failed)
        assertEquals(46, conversion.percent)
    }

    @Test
    fun `un PDF sin capa de texto avisa de OCR y no tiene conversion`() = runTest(dispatcher) {
        bookDao.stored[BOOK_ID] = libro(status = BookStatus.NEEDS_OCR)

        val viewModel = viewModel()
        advanceUntilIdle()

        assertTrue(viewModel.uiState.value.requiereOcr)
        assertEquals(0, viewModel.uiState.value.convertState.total)
        assertFalse(viewModel.uiState.value.convertState.todosListos)
    }

    @Test
    fun `un libro que ya no existe se marca como no encontrado`() = runTest(dispatcher) {
        val viewModel = viewModel()
        advanceUntilIdle()

        assertTrue(viewModel.uiState.value.noEncontrado)
        assertNull(viewModel.uiState.value.book)
    }

    @Test
    fun `anclar alterna el estado persistido del libro`() = runTest(dispatcher) {
        bookDao.stored[BOOK_ID] = libro()
        val viewModel = viewModel()
        advanceUntilIdle()

        viewModel.onAnclar()
        advanceUntilIdle()
        assertTrue(bookDao.stored[BOOK_ID]!!.pinned)

        viewModel.onAnclar()
        advanceUntilIdle()
        assertFalse(bookDao.stored[BOOK_ID]!!.pinned)
    }

    @Test
    fun `asignar voz actualiza el libro y resuelve el nombre`() = runTest(dispatcher) {
        bookDao.stored[BOOK_ID] = libro()
        voiceDao.upsert(
            VoiceEntity(
                id = VOZ_ID,
                name = "Helena Neural",
                language = "es",
                sizeBytes = 48_000_000,
                installedAt = INSTANT,
            ),
        )
        val viewModel = viewModel()
        advanceUntilIdle()

        viewModel.onAsignarVoz(VOZ_ID)
        advanceUntilIdle()

        assertEquals(VOZ_ID, bookDao.stored[BOOK_ID]!!.voiceId)
        assertEquals("Helena Neural", viewModel.uiState.value.voz?.name)

        viewModel.onAsignarVoz(null)
        advanceUntilIdle()

        assertNull(bookDao.stored[BOOK_ID]!!.voiceId)
        assertNull(viewModel.uiState.value.voz)
    }

    @Test
    fun `convertir un capitulo sin trabajo lo encola en la cola real`() = runTest(dispatcher) {
        bookDao.stored[BOOK_ID] = libro()
        chapterDao.seed(listOf(ChapterEntity(BOOK_ID, 0, "Uno", 100)))
        val viewModel = viewModel()
        advanceUntilIdle()

        viewModel.onConvertirCapitulo(0)
        advanceUntilIdle()

        assertEquals(JobState.PENDING, jobDao.find(BOOK_ID, 0)!!.state)
        assertTrue(scheduler.enqueuedNames.isNotEmpty())
    }

    @Test
    fun `reintentar un capitulo fallido lo devuelve a pendiente`() = runTest(dispatcher) {
        bookDao.stored[BOOK_ID] = libro()
        chapterDao.seed(listOf(ChapterEntity(BOOK_ID, 0, "Uno", 100)))
        jobDao.seed(listOf(trabajo(0, JobState.FAILED, error = "sin motor")))
        val viewModel = viewModel()
        advanceUntilIdle()

        viewModel.onConvertirCapitulo(0)
        advanceUntilIdle()

        val job = jobDao.find(BOOK_ID, 0)!!
        assertEquals(JobState.PENDING, job.state)
        assertNull(job.error)
    }

    @Test
    fun `borrar datos elimina ficheros, filas y trabajos de la cola`() = runTest(dispatcher) {
        val source = escribir("sources/$BOOK_ID.epub", "epub")
        val cover = escribir("covers/$BOOK_ID.jpg", "jpeg")
        escribir("audio/$BOOK_ID/0.ogg", "audio")
        escribir("audio/$BOOK_ID/0.json", "{}")
        escribir("conversion/$BOOK_ID/0.txt", "texto")
        bookDao.stored[BOOK_ID] = libro(
            sourcePath = source.absolutePath,
            coverPath = cover.absolutePath,
        )
        val viewModel = viewModel()
        advanceUntilIdle()

        viewModel.onBorrarDatos()
        advanceUntilIdle()

        assertFalse(source.exists())
        assertFalse(cover.exists())
        assertFalse(File(storage.audioRoot, BOOK_ID).exists())
        assertFalse(File(storage.stagedRoot, BOOK_ID).exists())
        assertNull(bookDao.find(BOOK_ID))
        assertTrue(scheduler.cancelledTags.any { it.contains(BOOK_ID) })
        assertTrue(viewModel.uiState.value.borrado)
    }

    @Test
    fun `borrar el libro que suena detiene la reproduccion y limpia el mini-player`() =
        runTest(dispatcher) {
            bookDao.stored[BOOK_ID] = libro()
            val playback = FakePlaybackController(
                PlayerUiState(bookId = BOOK_ID, title = "Ficciones", isPlaying = true, hasMedia = true),
            )
            val viewModel = viewModel(playback = playback)
            advanceUntilIdle()

            viewModel.onBorrarDatos()
            advanceUntilIdle()

            assertEquals(listOf(BOOK_ID), playback.librosDetenidos)
            assertNull("El mini-player debe quedar limpio", playback.state.value.bookId)
            assertFalse(playback.state.value.hasMedia)
        }

    @Test
    fun `borrar un libro que no suena no toca la reproduccion en curso`() =
        runTest(dispatcher) {
            bookDao.stored[BOOK_ID] = libro()
            val playback = FakePlaybackController(
                PlayerUiState(bookId = "otro-libro", isPlaying = true, hasMedia = true),
            )
            val viewModel = viewModel(playback = playback)
            advanceUntilIdle()

            viewModel.onBorrarDatos()
            advanceUntilIdle()

            assertEquals(listOf(BOOK_ID), playback.librosDetenidos)
            assertEquals("otro-libro", playback.state.value.bookId)
        }

    @Test
    fun `sin capitulos listos no se puede reproducir ni hay punto de reanudacion`() =
        runTest(dispatcher) {
            bookDao.stored[BOOK_ID] = libro()
            chapterDao.seed(listOf(ChapterEntity(BOOK_ID, 0, "Uno", 100)))

            val viewModel = viewModel()
            advanceUntilIdle()

            assertFalse(viewModel.uiState.value.puedeReproducir)
            assertNull(viewModel.uiState.value.puntoReanudacion)
            assertEquals("Reproducir", etiquetaReproducir(viewModel.uiState.value))
        }

    @Test
    fun `con un capitulo listo se puede reproducir y el progreso da capitulo y tiempo`() =
        runTest(dispatcher) {
            bookDao.stored[BOOK_ID] = libro()
            chapterDao.seed(
                listOf(
                    ChapterEntity(BOOK_ID, 0, "Uno", 100),
                    ChapterEntity(BOOK_ID, 1, "Dos", 200),
                ),
            )
            jobDao.seed(listOf(trabajo(0, JobState.DONE, progress = 100)))
            progressDao.upsert(progreso(chapterIndex = 0, positionMs = 65_000))

            val viewModel = viewModel()
            advanceUntilIdle()

            assertTrue(viewModel.uiState.value.puedeReproducir)
            assertEquals(
                PuntoReanudacion(chapterIndex = 0, positionMs = 65_000),
                viewModel.uiState.value.puntoReanudacion,
            )
            assertEquals(
                "Continuar en capítulo 1 · 1:05",
                etiquetaReproducir(viewModel.uiState.value),
            )
        }

    @Test
    fun `un progreso de un capitulo sin convertir no ofrece continuar`() = runTest(dispatcher) {
        bookDao.stored[BOOK_ID] = libro()
        chapterDao.seed(
            listOf(
                ChapterEntity(BOOK_ID, 0, "Uno", 100),
                ChapterEntity(BOOK_ID, 1, "Dos", 200),
            ),
        )
        jobDao.seed(listOf(trabajo(0, JobState.DONE, progress = 100)))
        progressDao.upsert(progreso(chapterIndex = 1, positionMs = 65_000))

        val viewModel = viewModel()
        advanceUntilIdle()

        assertTrue(viewModel.uiState.value.puedeReproducir)
        assertNull(viewModel.uiState.value.puntoReanudacion)
        assertEquals("Reproducir", etiquetaReproducir(viewModel.uiState.value))
    }

    @Test
    fun `un capitulo liberado por la cache se muestra y el resumen lo cuenta`() =
        runTest(dispatcher) {
            bookDao.stored[BOOK_ID] = libro()
            chapterDao.seed(
                listOf(
                    ChapterEntity(BOOK_ID, 0, "Uno", 100, durationMs = 60_000),
                    ChapterEntity(BOOK_ID, 1, "Dos", 200),
                ),
            )
            jobDao.seed(
                listOf(
                    trabajo(0, JobState.DONE, progress = 100),
                    trabajo(1, JobState.EVICTED),
                ),
            )

            val viewModel = viewModel()
            advanceUntilIdle()

            val filas = viewModel.uiState.value.chapters
            assertEquals(listOf(JobState.DONE, JobState.EVICTED), filas.map { it.state })
            assertEquals(1, viewModel.uiState.value.convertState.evicted)
            assertTrue(viewModel.uiState.value.convertState.hayEvictados)
        }

    @Test
    fun `reconvertir liberados los devuelve a pendiente y los encola`() =
        runTest(dispatcher) {
            bookDao.stored[BOOK_ID] = libro()
            chapterDao.seed(listOf(ChapterEntity(BOOK_ID, 0, "Uno", 100)))
            jobDao.seed(listOf(trabajo(0, JobState.EVICTED)))
            val viewModel = viewModel()
            advanceUntilIdle()

            viewModel.onReconvertirLiberados()
            advanceUntilIdle()

            assertEquals(JobState.PENDING, jobDao.find(BOOK_ID, 0)!!.state)
            assertEquals(0, jobDao.find(BOOK_ID, 0)!!.progress)
            assertTrue(scheduler.enqueuedNames.any { it.endsWith("-ch-0") })
        }

    @Test
    fun `convertir una fila liberada la reencola sin pisar los hechos`() =
        runTest(dispatcher) {
            bookDao.stored[BOOK_ID] = libro()
            chapterDao.seed(
                listOf(
                    ChapterEntity(BOOK_ID, 0, "Uno", 100),
                    ChapterEntity(BOOK_ID, 1, "Dos", 200),
                ),
            )
            jobDao.seed(
                listOf(
                    trabajo(0, JobState.DONE, progress = 100),
                    trabajo(1, JobState.EVICTED),
                ),
            )
            val viewModel = viewModel()
            advanceUntilIdle()

            viewModel.onConvertirCapitulo(1)
            advanceUntilIdle()

            assertEquals(JobState.DONE, jobDao.find(BOOK_ID, 0)!!.state)
            assertEquals(JobState.PENDING, jobDao.find(BOOK_ID, 1)!!.state)
        }

    private fun viewModel(playback: PlaybackController? = null): DetalleLibroViewModel =
        DetalleLibroViewModel(
            bookId = BOOK_ID,
            books = BookRepository(bookDao) { INSTANT },
            chapters = ChapterRepository(chapterDao),
            jobs = ConversionJobRepository(jobDao) { INSTANT },
            progress = ProgressRepository(progressDao) { INSTANT },
            queue = ConversionQueue(
                ConversionJobRepository(jobDao) { INSTANT },
                scheduler,
                CoroutineScope(dispatcher),
            ),
            voices = VoiceRepository(voiceDao),
            cleaner = BookDataCleaner(storage),
            playback = { playback },
            ioDispatcher = dispatcher,
        )

    private fun progreso(chapterIndex: Int, positionMs: Long) = ProgressEntity(
        bookId = BOOK_ID,
        chapterIndex = chapterIndex,
        sentenceIndex = 3,
        positionMs = positionMs,
        updatedAt = INSTANT,
    )

    private fun libro(
        status: BookStatus = BookStatus.IMPORTED,
        sourcePath: String = "sources/$BOOK_ID.epub",
        coverPath: String? = null,
    ) = BookEntity(
        id = BOOK_ID,
        title = "Ficciones",
        author = "Jorge Luis Borges",
        sourcePath = sourcePath,
        coverPath = coverPath,
        status = status,
        addedAt = INSTANT,
    )

    private fun trabajo(
        index: Int,
        state: JobState,
        progress: Int = 0,
        error: String? = null,
    ) = ConversionJobEntity(
        bookId = BOOK_ID,
        chapterIndex = index,
        state = state,
        progress = progress,
        error = error,
        attempts = 1,
        updatedAt = INSTANT,
    )

    private fun escribir(rutaRelativa: String, contenido: String): File =
        File(temporaryFolder.root, rutaRelativa).apply {
            parentFile?.mkdirs()
            writeText(contenido)
        }

    private companion object {
        const val BOOK_ID = "libro-detalle-test"
        const val VOZ_ID = "voz-helena"
        const val INSTANT = 1_700_000_000_000L
    }
}
