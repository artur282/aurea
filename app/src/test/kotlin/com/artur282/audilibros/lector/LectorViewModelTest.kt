package com.artur282.audilibros.lector

import com.artur282.audilibros.core.model.ChapterSidecar
import com.artur282.audilibros.core.model.SidecarUtterance
import com.artur282.audilibros.data.BookEntity
import com.artur282.audilibros.data.BookFormat
import com.artur282.audilibros.data.BookRepository
import com.artur282.audilibros.data.ChapterEntity
import com.artur282.audilibros.data.ChapterRepository
import com.artur282.audilibros.data.ConversionJobEntity
import com.artur282.audilibros.data.ConversionJobRepository
import com.artur282.audilibros.data.FakeBookDao
import com.artur282.audilibros.data.FakeChapterDao
import com.artur282.audilibros.data.FakeConversionJobDao
import com.artur282.audilibros.data.FakeProgressDao
import com.artur282.audilibros.data.JobState
import com.artur282.audilibros.data.ProgressEntity
import com.artur282.audilibros.data.ProgressRepository
import com.artur282.audilibros.data.settings.AjustesDeLectura
import com.artur282.audilibros.player.FakePlaybackController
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
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

/**
 * Contrato de [LectorViewModel]: una extracción por libro que llena la caché,
 * lectura preferente de la caché, capítulo inicial del progreso, navegación
 * por capítulos, aviso honesto de PDF sin capa de texto, `audioDisponible`
 * según sidecar y salto al audio por párrafo con `playFrom`.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class LectorViewModelTest {

    @get:Rule
    val temporal = TemporaryFolder()

    private val dispatcher = StandardTestDispatcher()
    private val bookDao = FakeBookDao()
    private val chapterDao = FakeChapterDao()
    private val jobDao = FakeConversionJobDao()
    private val progressDao = FakeProgressDao()
    private val playback = FakePlaybackController()
    private lateinit var cache: LectorTextCache

    @Before
    fun configurar() {
        Dispatchers.setMain(dispatcher)
        cache = LectorTextCache(temporal.root)
        bookDao.stored[BOOK_ID] = libro()
        chapterDao.seed(
            listOf(
                ChapterEntity(bookId = BOOK_ID, index = 0, title = "Capítulo 1"),
                ChapterEntity(bookId = BOOK_ID, index = 1, title = "Capítulo 2"),
            ),
        )
    }

    @After
    fun restaurar() {
        Dispatchers.resetMain()
    }

    @Test
    fun `sin cache extrae una vez y escribe todos los capitulos`() = runTest(dispatcher) {
        val fuente = FuenteFalsa(
            capitulo(0, "Uno", "Dos"),
            capitulo(1, "Tres"),
        )

        val viewModel = viewModel(fuente)
        advanceUntilIdle()

        assertEquals(listOf("Uno", "Dos"), viewModel.uiState.value.parrafos)
        assertEquals(1, fuente.llamadas)
        assertEquals(listOf("Tres"), cache.leer(BOOK_ID, 1))
        assertEquals(2, viewModel.uiState.value.capitulos.size)
    }

    @Test
    fun `con cache no vuelve a extraer el libro`() = runTest(dispatcher) {
        cache.escribir(BOOK_ID, 0, listOf("De caché"))

        val viewModel = viewModel(FuenteQueFalla())
        advanceUntilIdle()

        assertEquals(listOf("De caché"), viewModel.uiState.value.parrafos)
    }

    @Test
    fun `el capitulo inicial es el del progreso`() = runTest(dispatcher) {
        progressDao.upsert(
            ProgressEntity(
                bookId = BOOK_ID,
                chapterIndex = 1,
                sentenceIndex = 4,
                positionMs = 12_000,
                updatedAt = 1,
            ),
        )
        cache.escribir(BOOK_ID, 1, listOf("Capítulo dos"))

        val viewModel = viewModel(FuenteQueFalla())
        advanceUntilIdle()

        assertEquals(1, viewModel.uiState.value.chapterIndex)
        assertEquals(listOf("Capítulo dos"), viewModel.uiState.value.parrafos)
    }

    @Test
    fun `la navegacion carga el capitulo anterior y el siguiente`() = runTest(dispatcher) {
        cache.escribir(BOOK_ID, 0, listOf("Cero"))
        cache.escribir(BOOK_ID, 1, listOf("Uno"))
        val viewModel = viewModel(FuenteQueFalla())
        advanceUntilIdle()

        viewModel.onSiguiente()
        advanceUntilIdle()
        assertEquals(1, viewModel.uiState.value.chapterIndex)
        assertEquals(listOf("Uno"), viewModel.uiState.value.parrafos)

        viewModel.onAnterior()
        advanceUntilIdle()
        assertEquals(0, viewModel.uiState.value.chapterIndex)
        assertEquals(listOf("Cero"), viewModel.uiState.value.parrafos)
    }

    @Test
    fun `un pdf sin capa de texto avisa y no inventa parrafos`() = runTest(dispatcher) {
        bookDao.stored[BOOK_ID] = libro(format = BookFormat.PDF)
        chapterDao.deleteForBook(BOOK_ID)

        val viewModel = viewModel(FuenteFalsa())
        advanceUntilIdle()

        val state = viewModel.uiState.value
        assertTrue(state.parrafos.isEmpty())
        assertTrue(
            "El aviso debe nombrar la capa de texto: ${state.error}",
            state.error.orEmpty().contains("capa de texto"),
        )
    }

    @Test
    fun `el audio esta disponible cuando el capitulo tiene sidecar`() = runTest(dispatcher) {
        cache.escribir(BOOK_ID, 0, listOf("Párrafo cero", "Párrafo uno"))
        jobDao.seed(
            listOf(
                ConversionJobEntity(
                    bookId = BOOK_ID,
                    chapterIndex = 0,
                    state = JobState.DONE,
                    audioPath = "/audio/0.ogg",
                    sidecarPath = sidecarDe().absolutePath,
                    updatedAt = 0,
                ),
            ),
        )

        val viewModel = viewModel(FuenteQueFalla())
        advanceUntilIdle()

        assertTrue(viewModel.uiState.value.audioDisponible)
    }

    @Test
    fun `tocar un parrafo con sidecar reproduce desde su primera frase`() = runTest(dispatcher) {
        cache.escribir(BOOK_ID, 0, listOf("Párrafo cero", "Párrafo uno"))
        jobDao.seed(
            listOf(
                ConversionJobEntity(
                    bookId = BOOK_ID,
                    chapterIndex = 0,
                    state = JobState.DONE,
                    audioPath = "/audio/0.ogg",
                    sidecarPath = sidecarDe().absolutePath,
                    updatedAt = 0,
                ),
            ),
        )
        val viewModel = viewModel(FuenteQueFalla())
        advanceUntilIdle()

        viewModel.onParrafoTap(1)
        advanceUntilIdle()

        assertEquals(
            listOf(Triple(BOOK_ID, 0, 3_000L)),
            playback.iniciosDesde,
        )
    }

    @Test
    fun `sin sidecar tocar un parrafo no reproduce nada`() = runTest(dispatcher) {
        cache.escribir(BOOK_ID, 0, listOf("Párrafo cero"))
        val viewModel = viewModel(FuenteQueFalla())
        advanceUntilIdle()

        assertFalse(viewModel.uiState.value.audioDisponible)
        viewModel.onParrafoTap(0)
        advanceUntilIdle()

        assertTrue(playback.iniciosDesde.isEmpty())
    }

    @Test
    fun `los ajustes de lectura llegan al estado y los cambios se persisten`() =
        runTest(dispatcher) {
            cache.escribir(BOOK_ID, 0, listOf("Texto"))
            val ajustes = FakeAjustesDeLectura(tamano = 24, interlineado = 1.8f)

            val viewModel = viewModel(FuenteQueFalla(), ajustes = ajustes)
            advanceUntilIdle()
            assertEquals(24, viewModel.uiState.value.tamanoSp)
            assertEquals(1.8f, viewModel.uiState.value.interlineado)

            viewModel.onTamanoTexto(20)
            viewModel.onInterlineado(1.5f)
            advanceUntilIdle()

            assertEquals(20, viewModel.uiState.value.tamanoSp)
            assertEquals(1.5f, viewModel.uiState.value.interlineado)
        }

    @Test
    fun `el startMs del parrafo es el de su primera frase`() {
        val json = sidecarJson()

        assertEquals(3_000L, startMsDelParrafo(json, 1))
        assertNull(startMsDelParrafo(json, 7))
    }

    private fun viewModel(
        fuente: FuenteDeTextoDeLibro,
        ajustes: FakeAjustesDeLectura = FakeAjustesDeLectura(),
        capituloInicial: Int? = null,
    ): LectorViewModel = LectorViewModel(
        bookId = BOOK_ID,
        books = BookRepository(bookDao),
        chapters = ChapterRepository(chapterDao),
        jobs = ConversionJobRepository(jobDao),
        progress = ProgressRepository(progressDao),
        settings = ajustes,
        fuente = fuente,
        cache = cache,
        playback = { playback },
        capituloInicial = capituloInicial,
        ioDispatcher = dispatcher,
    )

    private fun libro(format: BookFormat = BookFormat.EPUB) = BookEntity(
        id = BOOK_ID,
        title = "Ficciones",
        format = format,
        sourcePath = "sources/$BOOK_ID.epub",
        addedAt = 0,
    )

    private fun capitulo(index: Int, vararg paragraphs: String) =
        CapituloDeLectura(index = index, title = "Capítulo ${index + 1}", paragraphs = paragraphs.toList())

    private fun sidecarDe(): java.io.File =
        temporal.newFile("cap0-sidecar.json").apply { writeText(sidecarJson()) }

    private fun sidecarJson(): String = ChapterSidecar(
        chapter = 0,
        durationMs = 5_000,
        voice = "voz",
        utterances = listOf(
            SidecarUtterance(0, 0, 0, 2_000, "Hola", 0, 4),
            SidecarUtterance(1, 1, 3_000, 5_000, "Adiós", 6, 11),
        ),
    ).toJson()

    private class FuenteFalsa(vararg capitulos: CapituloDeLectura) : FuenteDeTextoDeLibro {

        var llamadas = 0

        private val lista = capitulos.toList()

        override suspend fun capitulosDe(book: BookEntity): List<CapituloDeLectura> {
            llamadas += 1
            return lista
        }
    }

    private class FuenteQueFalla : FuenteDeTextoDeLibro {
        override suspend fun capitulosDe(book: BookEntity): List<CapituloDeLectura> =
            error("no debía extraer el libro")
    }

    private class FakeAjustesDeLectura(
        tamano: Int = AjustesDeLectura.TAMANO_POR_DEFECTO,
        interlineado: Float = AjustesDeLectura.INTERLINEADO_POR_DEFECTO,
    ) : AjustesDeLectura {

        private val tamanoState = MutableStateFlow(tamano)
        private val interlineadoState = MutableStateFlow(interlineado)

        override val tamanoTextoSp: Flow<Int> = tamanoState
        override val interlineado: Flow<Float> = interlineadoState

        override suspend fun setTamanoTextoSp(sp: Int) {
            tamanoState.value = sp
        }

        override suspend fun setInterlineado(valor: Float) {
            interlineadoState.value = valor
        }
    }

    private companion object {
        const val BOOK_ID = "lector01"
    }
}
