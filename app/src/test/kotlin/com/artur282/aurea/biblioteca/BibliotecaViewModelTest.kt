package com.artur282.aurea.biblioteca

import android.net.Uri
import android.net.UriDePrueba
import com.artur282.aurea.conversion.ConversionQueue
import com.artur282.aurea.conversion.RecordingScheduler
import com.artur282.aurea.data.BookEntity
import com.artur282.aurea.data.BookRepository
import com.artur282.aurea.data.BookSort
import com.artur282.aurea.data.BookStatus
import com.artur282.aurea.data.ChapterEntity
import com.artur282.aurea.data.ChapterRepository
import com.artur282.aurea.data.ConversionJobEntity
import com.artur282.aurea.data.ConversionJobRepository
import com.artur282.aurea.data.FakeBookDao
import com.artur282.aurea.data.FakeChapterDao
import com.artur282.aurea.data.FakeConversionJobDao
import com.artur282.aurea.data.FakeListeningSessionDao
import com.artur282.aurea.data.JobState
import com.artur282.aurea.data.LibraryFilter
import com.artur282.aurea.data.LibraryQuery
import com.artur282.aurea.data.LibraryRow
import com.artur282.aurea.data.ListeningSessionRepository
import com.artur282.aurea.data.ProgressEntity
import com.artur282.aurea.data.settings.AjustesDeReproduccion
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flowOf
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
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/**
 * Contrato de [BibliotecaViewModel]: cada cambio de orden, filtro o búsqueda
 * cambia el SQL que se pide a Room (nunca reordena en memoria), la búsqueda
 * espera [BibliotecaViewModel.RETARDO_BUSQUEDA_MS] y la importación publica
 * «X de N», el informe y el error con reintento.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class BibliotecaViewModelTest {

    private val dispatcher = StandardTestDispatcher()

    @Before
    fun configurarMain() {
        Dispatchers.setMain(dispatcher)
    }

    @After
    fun restaurarMain() {
        Dispatchers.resetMain()
    }

    @Test
    fun `publica las filas que emite el repositorio`() = runTest(dispatcher) {
        val dao = FakeBookDao()
        val filas = listOf(fila("a", "Alfa"), fila("b", "Beta"))
        val viewModel = viewModel(dao)

        dao.library.value = filas
        advanceUntilIdle()

        assertEquals(filas, viewModel.uiState.value.books)
        assertFalse(viewModel.uiState.value.loading)
    }

    @Test
    fun `el orden cambia el SQL en vez de reordenar en memoria`() = runTest(dispatcher) {
        val dao = FakeBookDao()
        val viewModel = viewModel(dao)
        advanceUntilIdle()
        assertEquals(
            LibraryQuery.sql(BookSort.RECENT, LibraryFilter.TODOS, null),
            dao.ultimaConsulta(),
        )

        val publicadas = listOf(fila("a", "Zeta"), fila("b", "Alfa"))
        dao.library.value = publicadas
        viewModel.onSort(BookSort.TITLE)
        advanceUntilIdle()

        assertEquals(
            LibraryQuery.sql(BookSort.TITLE, LibraryFilter.TODOS, null),
            dao.ultimaConsulta(),
        )
        assertEquals(BookSort.TITLE, viewModel.uiState.value.sort)
        assertEquals(publicadas, viewModel.uiState.value.books)
    }

    @Test
    fun `el filtro se resuelve con un nuevo SQL`() = runTest(dispatcher) {
        val dao = FakeBookDao()
        val viewModel = viewModel(dao)
        advanceUntilIdle()

        viewModel.onFilter(LibraryFilter.FAVORITOS)
        advanceUntilIdle()

        assertEquals(
            LibraryQuery.sql(BookSort.RECENT, LibraryFilter.FAVORITOS, null),
            dao.ultimaConsulta(),
        )
        assertEquals(LibraryFilter.FAVORITOS, viewModel.uiState.value.filter)
    }

    @Test
    fun `la busqueda espera el debounce y consulta una sola vez`() = runTest(dispatcher) {
        val dao = FakeBookDao()
        val viewModel = viewModel(dao)
        advanceUntilIdle()
        val consultasIniciales = dao.queries.size

        viewModel.onQuery("d")
        viewModel.onQuery("du")
        viewModel.onQuery("dune")
        advanceTimeBy(BibliotecaViewModel.RETARDO_BUSQUEDA_MS - 1)
        runCurrent()

        assertEquals("Aún no debe consultarse", consultasIniciales, dao.queries.size)
        assertEquals("El texto se pinta al momento", "dune", viewModel.uiState.value.query)

        advanceTimeBy(1)
        runCurrent()

        assertEquals(consultasIniciales + 1, dao.queries.size)
        assertEquals(
            LibraryQuery.sql(BookSort.RECENT, LibraryFilter.TODOS, "dune"),
            dao.ultimaConsulta(),
        )
    }

    @Test
    fun `limpiar la busqueda vuelve a consultar sin filtro de texto`() = runTest(dispatcher) {
        val dao = FakeBookDao()
        val viewModel = viewModel(dao)
        advanceUntilIdle()

        viewModel.onQuery("dune")
        advanceUntilIdle()
        assertTrue(dao.ultimaConsulta().contains("LIKE '%dune%'"))

        viewModel.onQuery("")
        advanceUntilIdle()
        assertFalse(dao.ultimaConsulta().contains("LIKE"))
        assertEquals(
            LibraryQuery.sql(BookSort.RECENT, LibraryFilter.TODOS, null),
            dao.ultimaConsulta(),
        )
    }

    @Test
    fun `el estado distingue biblioteca vacia de busqueda sin resultados`() = runTest(dispatcher) {
        val viewModel = viewModel(FakeBookDao())
        advanceUntilIdle()

        assertTrue(viewModel.uiState.value.estaVacia)
        assertFalse(viewModel.uiState.value.sinResultados)

        viewModel.onQuery("dune")
        advanceUntilIdle()

        assertTrue(viewModel.uiState.value.sinResultados)
        assertFalse(viewModel.uiState.value.estaVacia)
    }

    @Test
    fun `continuar escuchando solo lista los libros con progreso y el mas reciente primero`() =
        runTest(dispatcher) {
            val dao = FakeBookDao()
            val viewModel = viewModel(dao)

            dao.library.value = listOf(
                fila("a", "Alfa"),
                fila("b", "Beta", progress = progreso("b", updatedAt = 10L)),
                fila("c", "Gamma", progress = progreso("c", updatedAt = 20L)),
            )
            advanceUntilIdle()

            assertEquals(
                listOf("c", "b"),
                viewModel.uiState.value.continuarEscuchando.map { it.book.id },
            )
        }

    @Test
    fun `continuar escuchando ignora un libro abierto sin progreso`() = runTest(dispatcher) {
        val dao = FakeBookDao()
        val viewModel = viewModel(dao)

        dao.library.value = listOf(fila("a", "Alfa", lastOpenedAt = 99L))
        advanceUntilIdle()

        assertTrue(viewModel.uiState.value.continuarEscuchando.isEmpty())
    }

    @Test
    fun `la pulsacion larga entra en seleccion y el toque alterna`() = runTest(dispatcher) {
        val viewModel = viewModel(FakeBookDao())
        advanceUntilIdle()

        viewModel.onPulsacionLarga("a")
        assertEquals(setOf("a"), viewModel.uiState.value.seleccion)
        assertTrue(viewModel.uiState.value.enModoSeleccion)

        viewModel.onToggleSeleccion("a")
        assertTrue(viewModel.uiState.value.seleccion.isEmpty())
        assertFalse(viewModel.uiState.value.enModoSeleccion)

        viewModel.onToggleSeleccion("b")
        assertEquals(setOf("b"), viewModel.uiState.value.seleccion)

        viewModel.onLimpiarSeleccion()
        assertTrue(viewModel.uiState.value.seleccion.isEmpty())
    }

    @Test
    fun `convertir seleccionados encola cada libro y limpia la seleccion`() = runTest(dispatcher) {
        val jobs = FakeConversionJobDao()
        val chapters = FakeChapterDao()
        chapters.seed(
            listOf(
                ChapterEntity("a", 0, "Uno"),
                ChapterEntity("a", 1, "Dos"),
                ChapterEntity("b", 0, "Uno"),
            ),
        )
        val viewModel = viewModel(FakeBookDao(), jobs = jobs, chapters = chapters)
        advanceUntilIdle()

        viewModel.onPulsacionLarga("a")
        viewModel.onToggleSeleccion("b")
        viewModel.onConvertirSeleccionados()
        advanceUntilIdle()

        assertTrue("La selección se limpia al encolar", viewModel.uiState.value.seleccion.isEmpty())
        assertEquals(setOf("a", "b"), jobs.jobs.map { it.bookId }.toSet())
        assertEquals(
            listOf(0, 1),
            jobs.jobs.filter { it.bookId == "a" }.map { it.chapterIndex }.sorted(),
        )
        assertEquals(listOf(0), jobs.jobs.filter { it.bookId == "b" }.map { it.chapterIndex })
        assertTrue(jobs.jobs.all { it.state == JobState.PENDING })
    }

    @Test
    fun `los capitulos ya hechos no se reencolan al convertir un libro`() = runTest(dispatcher) {
        val jobs = FakeConversionJobDao()
        jobs.seed(
            listOf(
                ConversionJobEntity(
                    bookId = "a",
                    chapterIndex = 0,
                    state = JobState.DONE,
                    progress = 100,
                    audioPath = "/audio/a-0.ogg",
                    sidecarPath = "/audio/a-0.json",
                    updatedAt = 1,
                ),
            ),
        )
        val chapters = FakeChapterDao()
        chapters.seed(listOf(ChapterEntity("a", 0, "Uno"), ChapterEntity("a", 1, "Dos")))
        val viewModel = viewModel(FakeBookDao(), jobs = jobs, chapters = chapters)
        advanceUntilIdle()

        viewModel.onPulsacionLarga("a")
        viewModel.onConvertirSeleccionados()
        advanceUntilIdle()

        val hecho = jobs.find("a", 0)!!
        assertEquals(JobState.DONE, hecho.state)
        assertEquals("/audio/a-0.ogg", hecho.audioPath)
        assertEquals(1L, hecho.updatedAt)
        assertEquals(JobState.PENDING, jobs.find("a", 1)!!.state)
    }

    @Test
    fun `importar publica el progreso X de N y el informe al terminar`() = runTest(dispatcher) {
        val importador = FakeImportador(
            informe = ImportReport(
                imported = listOf("Uno", "Dos"),
                duplicates = emptyList(),
                failed = emptyList(),
            ),
        )
        val viewModel = viewModel(FakeBookDao(), importador)
        advanceUntilIdle()
        val vistos = mutableListOf<ImportProgress?>()
        importador.alPublicarProgreso = { vistos += viewModel.uiState.value.importing }

        viewModel.onImport(listOf(UriDePrueba("content://uno"), UriDePrueba("content://dos")))
        advanceUntilIdle()

        assertEquals(
            listOf(
                ImportProgress(current = 1, total = 2, title = ""),
                ImportProgress(current = 2, total = 2, title = ""),
            ),
            vistos,
        )
        assertNull(viewModel.uiState.value.importing)
        assertEquals(listOf("Uno", "Dos"), viewModel.uiState.value.importReport?.imported)
        assertNull(viewModel.uiState.value.error)
        assertEquals(1, importador.llamadas)
    }

    @Test
    fun `un fallo de importacion se muestra y reintentar lo repite`() = runTest(dispatcher) {
        val importador = FakeImportador(
            informe = ImportReport(listOf("Uno"), emptyList(), emptyList()),
        )
        importador.fallo = IllegalStateException("EPUB ilegible")
        val viewModel = viewModel(FakeBookDao(), importador)
        advanceUntilIdle()

        viewModel.onImport(listOf(UriDePrueba("content://uno")))
        advanceUntilIdle()
        assertEquals("EPUB ilegible", viewModel.uiState.value.error)
        assertNull(viewModel.uiState.value.importing)

        importador.fallo = null
        viewModel.reintentar()
        advanceUntilIdle()

        assertNull(viewModel.uiState.value.error)
        assertEquals(2, importador.llamadas)
        assertNotNull(viewModel.uiState.value.importReport)
    }

    @Test
    fun `la velocidad por defecto de los ajustes llega al estado`() = runTest(dispatcher) {
        val velocidad = MutableStateFlow(1.25f)
        val viewModel = viewModel(FakeBookDao(), velocidadPorDefecto = velocidad)
        advanceUntilIdle()

        assertEquals(1.25f, viewModel.uiState.value.velocidad)

        velocidad.value = 1.5f
        advanceUntilIdle()

        assertEquals(1.5f, viewModel.uiState.value.velocidad)
    }

    private fun viewModel(
        dao: FakeBookDao,
        importador: ImportadorBiblioteca = FakeImportador(),
        jobs: FakeConversionJobDao = FakeConversionJobDao(),
        chapters: FakeChapterDao = FakeChapterDao(),
        velocidadPorDefecto: Flow<Float> = flowOf(AjustesDeReproduccion.VELOCIDAD_POR_DEFECTO),
    ) = BibliotecaViewModel(
        books = BookRepository(dao) { INSTANT },
        importador = importador,
        queue = ConversionQueue(
            ConversionJobRepository(jobs) { INSTANT },
            RecordingScheduler(),
            CoroutineScope(Job()),
        ),
        chapters = ChapterRepository(chapters),
        sesiones = ListeningSessionRepository(FakeListeningSessionDao()) { INSTANT },
        velocidadPorDefecto = velocidadPorDefecto,
    )

    private fun fila(
        id: String,
        title: String,
        lastOpenedAt: Long? = null,
        status: BookStatus = BookStatus.IMPORTED,
        runningProgress: Int? = null,
        doneChapters: Int = 0,
        totalChapters: Int = 1,
        progress: ProgressEntity? = null,
    ) = LibraryRow(
        book = BookEntity(
            id = id,
            title = title,
            sourcePath = "sources/$id.epub",
            status = status,
            addedAt = INSTANT,
            lastOpenedAt = lastOpenedAt,
        ),
        runningProgress = runningProgress,
        doneChapters = doneChapters,
        totalChapters = totalChapters,
        progress = progress,
    )

    private fun progreso(id: String, updatedAt: Long) = ProgressEntity(
        bookId = id,
        chapterIndex = 1,
        sentenceIndex = 2,
        positionMs = 30_000,
        updatedAt = updatedAt,
    )

    private class FakeImportador(
        var informe: ImportReport = ImportReport(emptyList(), emptyList(), emptyList()),
    ) : ImportadorBiblioteca {

        var fallo: Exception? = null
        var llamadas = 0

        /** Se invoca tras publicar cada progreso, para leer el estado del VM. */
        var alPublicarProgreso: ((ImportProgress) -> Unit)? = null

        override suspend fun importar(
            uris: List<Uri>,
            onProgress: (ImportProgress) -> Unit,
        ): ImportReport {
            llamadas++
            fallo?.let { throw it }
            uris.forEachIndexed { indice, _ ->
                val avance = ImportProgress(indice + 1, uris.size, "")
                onProgress(avance)
                alPublicarProgreso?.invoke(avance)
            }
            return informe
        }

        override suspend fun importarCarpeta(
            treeUri: Uri,
            onProgress: (ImportProgress) -> Unit,
        ): ImportReport {
            llamadas++
            fallo?.let { throw it }
            return informe
        }
    }

    private companion object {
        const val INSTANT = 1_700_000_000_000L
    }
}
