package com.artur282.aurea.conversion

import com.artur282.aurea.data.BookEntity
import com.artur282.aurea.data.BookRepository
import com.artur282.aurea.data.ConversionJobEntity
import com.artur282.aurea.data.ConversionJobRepository
import com.artur282.aurea.data.FakeBookDao
import com.artur282.aurea.data.FakeConversionJobDao
import com.artur282.aurea.data.JobState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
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
 * Contrato de [ColaGlobalViewModel]: la cola activa se ordena RUNNING primero y
 * después PENDING por antigüedad, el resumen por libro cuenta cada estado, y
 * pausar/reanudar/reintentar/vaciar actúan sobre la [ConversionQueue] real con
 * dobles del DAO y el planificador.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class ColaGlobalViewModelTest {

    private val dispatcher = StandardTestDispatcher()
    private val dao = FakeConversionJobDao()
    private val repository = ConversionJobRepository(dao) { INSTANT }
    private val scheduler = RecordingScheduler()
    private val queue = ConversionQueue(repository, scheduler, CoroutineScope(Job()))

    @Before
    fun configurarMain() {
        Dispatchers.setMain(dispatcher)
    }

    @After
    fun restaurarMain() {
        Dispatchers.resetMain()
    }

    @Test
    fun `la cola global ordena running primero y luego pendientes por antiguedad`() =
        runTest(dispatcher) {
            dao.seed(
                listOf(
                    job("b", 0, updatedAt = 20),
                    job("a", 0, updatedAt = 10),
                    job("a", 1, updatedAt = 30, state = JobState.RUNNING),
                    job("a", 2, updatedAt = 5, state = JobState.DONE),
                    job("b", 1, updatedAt = 15, state = JobState.FAILED),
                ),
            )
            val viewModel = viewModel()
            advanceUntilIdle()

            val cola = viewModel.uiState.value.colaActiva
            assertEquals(
                listOf(JobState.RUNNING, JobState.PENDING, JobState.PENDING),
                cola.map { it.state },
            )
            assertEquals(
                listOf("a" to 1, "a" to 0, "b" to 0),
                cola.map { it.bookId to it.chapterIndex },
            )
        }

    @Test
    fun `los títulos del join y el porcentaje llegan al estado`() = runTest(dispatcher) {
        dao.seedBookTitle("a", "Rayuela")
        dao.seedChapterTitle("a", 1, "El tablero")
        dao.seed(listOf(job("a", 1, updatedAt = 1, state = JobState.RUNNING).copy(progress = 64)))
        val viewModel = viewModel()
        advanceUntilIdle()

        val fila = viewModel.uiState.value.colaActiva.single()
        assertEquals("Rayuela", fila.bookTitle)
        assertEquals("El tablero", fila.chapterTitle)
        assertEquals(64, fila.progress)
    }

    @Test
    fun `el resumen cuenta cada estado y pone los activos primero`() = runTest(dispatcher) {
        dao.seed(
            listOf(
                job("a", 0, updatedAt = 1, state = JobState.DONE),
                job("a", 1, updatedAt = 2, state = JobState.DONE),
                job("a", 2, updatedAt = 3, state = JobState.FAILED),
                job("b", 0, updatedAt = 4, state = JobState.PENDING),
                job("b", 1, updatedAt = 5, state = JobState.EVICTED),
                job("c", 0, updatedAt = 6, state = JobState.DONE),
            ),
        )
        val viewModel = viewModel()
        advanceUntilIdle()

        val resumenes = viewModel.uiState.value.libros
        assertEquals(listOf("b", "a", "c"), resumenes.map { it.bookId })

        val conFallo = resumenes.first { it.bookId == "a" }
        assertEquals(0, conFallo.pending)
        assertEquals(0, conFallo.running)
        assertEquals(2, conFallo.done)
        assertEquals(1, conFallo.failed)
        assertEquals(0, conFallo.evicted)
        assertEquals(3, conFallo.total)
        assertEquals(0, conFallo.activos)
        assertEquals(66, conFallo.porcentaje)
        assertFalse(conFallo.completado)

        val activo = resumenes.first { it.bookId == "b" }
        assertEquals(1, activo.pending)
        assertEquals(1, activo.evicted)
        assertEquals(1, activo.activos)

        val terminado = resumenes.first { it.bookId == "c" }
        assertEquals(100, terminado.porcentaje)
        assertTrue(terminado.completado)
    }

    @Test
    fun `cancelar pausa el libro y reanudar lo devuelve a la cola`() = runTest(dispatcher) {
        dao.seed(listOf(job("a", 0, updatedAt = 1)))
        val viewModel = viewModel()
        advanceUntilIdle()

        viewModel.onCancelar("a")
        advanceUntilIdle()

        assertTrue(viewModel.uiState.value.pausados.contains("a"))
        assertEquals(listOf(ChapterWorker.bookTag("a")), scheduler.cancelledTags)
        assertTrue("Pausar no debe encolar nada", scheduler.enqueuedNames.isEmpty())

        viewModel.onReanudar("a")
        advanceUntilIdle()

        assertFalse(viewModel.uiState.value.pausados.contains("a"))
        assertEquals(listOf("book-a-ch-0"), scheduler.enqueuedNames)
    }

    @Test
    fun `reintentar devuelve a pendiente los fallidos y los liberados`() = runTest(dispatcher) {
        dao.seed(
            listOf(
                job("a", 0, updatedAt = 1, state = JobState.FAILED),
                job("a", 1, updatedAt = 2, state = JobState.EVICTED),
            ),
        )
        val viewModel = viewModel()
        advanceUntilIdle()

        viewModel.onReintentar("a")
        advanceUntilIdle()

        val fallido = dao.find("a", 0)!!
        assertEquals(JobState.PENDING, fallido.state)
        assertEquals(INSTANT, fallido.updatedAt)
        val liberado = dao.find("a", 1)!!
        assertEquals(JobState.PENDING, liberado.state)
        assertEquals(INSTANT, liberado.updatedAt)
        assertEquals(listOf("book-a-ch-0"), scheduler.enqueuedNames)
    }

    @Test
    fun `vaciar completados los aparta de la lista sin tocar sus trabajos`() =
        runTest(dispatcher) {
            dao.seed(
                listOf(
                    job("a", 0, updatedAt = 1, state = JobState.DONE),
                    job("b", 0, updatedAt = 2, state = JobState.PENDING),
                ),
            )
            val viewModel = viewModel()
            advanceUntilIdle()
            assertTrue(viewModel.uiState.value.hayCompletados)

            viewModel.onVaciarCompletados()

            assertEquals(listOf("b"), viewModel.uiState.value.librosVisibles.map { it.bookId })
            assertFalse("El botón desaparece cuando no queda nada que vaciar", viewModel.uiState.value.hayCompletados)
            val apartado = viewModel.uiState.value.libros.first { it.bookId == "a" }
            assertTrue(apartado.completado)
            assertEquals(
                "El trabajo terminado sigue en la fila",
                JobState.DONE,
                dao.find("a", 0)!!.state,
            )
        }

    @Test
    fun `un libro apartado vuelve si recibe trabajo nuevo`() = runTest(dispatcher) {
        dao.seed(listOf(job("a", 0, updatedAt = 1, state = JobState.DONE)))
        val viewModel = viewModel()
        advanceUntilIdle()

        viewModel.onVaciarCompletados()
        assertTrue(viewModel.uiState.value.vacia)

        dao.seed(listOf(job("a", 1, updatedAt = 2)))
        advanceUntilIdle()

        assertEquals(listOf("a"), viewModel.uiState.value.librosVisibles.map { it.bookId })
        assertFalse(viewModel.uiState.value.vacia)
    }

    @Test
    fun `la ficha del libro llega al estado con autor y portada`() = runTest(dispatcher) {
        val bookDao = FakeBookDao()
        bookDao.insert(
            BookEntity(
                id = "a",
                title = "Rayuela",
                author = "Julio Cortázar",
                coverPath = "/covers/rayuela.jpg",
                sourcePath = "sources/rayuela.epub",
                addedAt = 0,
            ),
        )
        dao.seed(listOf(job("a", 0, updatedAt = 1)))

        val viewModel = ColaGlobalViewModel(
            repository = repository,
            queue = queue,
            books = BookRepository(bookDao) { INSTANT },
        )
        advanceUntilIdle()

        assertEquals(
            LibroEnColaUi(autor = "Julio Cortázar", portada = "/covers/rayuela.jpg"),
            viewModel.uiState.value.fichas["a"],
        )
    }

    private fun viewModel() = ColaGlobalViewModel(repository, queue)

    private fun job(
        bookId: String,
        chapterIndex: Int,
        updatedAt: Long,
        state: JobState = JobState.PENDING,
    ) = ConversionJobEntity(
        bookId = bookId,
        chapterIndex = chapterIndex,
        state = state,
        updatedAt = updatedAt,
    )

    private companion object {
        const val INSTANT = 1_700_000_000_000L
    }
}
