package com.artur282.audilibros.biblioteca

import com.artur282.audilibros.data.BookEntity
import com.artur282.audilibros.data.BookRepository
import com.artur282.audilibros.data.CollectionRepository
import com.artur282.audilibros.data.FakeBookDao
import com.artur282.audilibros.data.FakeCollectionDao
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
import org.junit.Test

/**
 * Contrato de [EditarMetadatosViewModel]: carga los campos del libro, valida
 * título y número de serie antes de escribir y gestiona etiquetas y
 * colecciones como chips que se asignan al momento.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class EditarMetadatosViewModelTest {

    private val dispatcher = StandardTestDispatcher()

    private lateinit var bookDao: FakeBookDao
    private lateinit var collectionDao: FakeCollectionDao

    @Before
    fun configurar() {
        Dispatchers.setMain(dispatcher)
        bookDao = FakeBookDao()
        collectionDao = FakeCollectionDao()
    }

    @After
    fun restaurar() {
        Dispatchers.resetMain()
    }

    @Test
    fun `carga los campos del libro al abrir`() = runTest(dispatcher) {
        bookDao.stored[BOOK_ID] = libro()

        val viewModel = viewModel()
        advanceUntilIdle()

        val campos = viewModel.uiState.value.campos
        assertEquals("Ficciones", campos.titulo)
        assertEquals("Jorge Luis Borges", campos.autor)
        assertEquals("Clásicos", campos.serie)
        assertEquals("2", campos.numeroSerie)
        assertEquals("es", campos.idioma)
        assertFalse(viewModel.uiState.value.cargando)
    }

    @Test
    fun `un titulo vacio no guarda y explica el error`() = runTest(dispatcher) {
        bookDao.stored[BOOK_ID] = libro()
        val viewModel = viewModel()
        advanceUntilIdle()

        viewModel.onTituloChange("   ")
        viewModel.onGuardar()
        advanceUntilIdle()

        assertTrue(viewModel.uiState.value.tituloObligatorio)
        assertEquals("El título es obligatorio", viewModel.uiState.value.error)
        assertFalse(viewModel.uiState.value.guardado)
        assertEquals("Ficciones", bookDao.stored[BOOK_ID]!!.title)
    }

    @Test
    fun `un numero de serie no numerico no guarda`() = runTest(dispatcher) {
        bookDao.stored[BOOK_ID] = libro()
        val viewModel = viewModel()
        advanceUntilIdle()

        viewModel.onNumeroSerieChange("dos")
        viewModel.onGuardar()
        advanceUntilIdle()

        assertTrue(viewModel.uiState.value.error!!.contains("número"))
        assertFalse(viewModel.uiState.value.guardado)
        assertEquals(2, bookDao.stored[BOOK_ID]!!.seriesIndex)
    }

    @Test
    fun `guardar recorta el titulo y limpia los campos opcionales`() = runTest(dispatcher) {
        bookDao.stored[BOOK_ID] = libro()
        val viewModel = viewModel()
        advanceUntilIdle()

        viewModel.onTituloChange("  Nuevo título  ")
        viewModel.onAutorChange(" ")
        viewModel.onSerieChange("")
        viewModel.onNumeroSerieChange("")
        viewModel.onIdiomaChange("  ")
        viewModel.onGuardar()
        advanceUntilIdle()

        val guardado = bookDao.stored[BOOK_ID]!!
        assertEquals("Nuevo título", guardado.title)
        assertNull(guardado.author)
        assertNull(guardado.series)
        assertNull(guardado.seriesIndex)
        assertNull(guardado.language)
        assertTrue(viewModel.uiState.value.guardado)
    }

    @Test
    fun `agregar una etiqueta existente no la duplica`() = runTest(dispatcher) {
        bookDao.stored[BOOK_ID] = libro()
        val etiqueta = collectionDao.seedTag("Ficción")
        val viewModel = viewModel()
        advanceUntilIdle()

        viewModel.onAgregarEtiqueta("ficción")
        advanceUntilIdle()

        assertEquals(1, collectionDao.catalogoEtiquetas.size)
        assertEquals(listOf(etiqueta.id), viewModel.uiState.value.etiquetas.map { it.id })
    }

    @Test
    fun `agregar una etiqueta nueva la crea y la asigna`() = runTest(dispatcher) {
        bookDao.stored[BOOK_ID] = libro()
        val viewModel = viewModel()
        advanceUntilIdle()

        viewModel.onAgregarEtiqueta("Ensayo")
        advanceUntilIdle()

        assertEquals(listOf("Ensayo"), collectionDao.catalogoEtiquetas.map { it.name })
        assertEquals(listOf("Ensayo"), viewModel.uiState.value.etiquetas.map { it.name })
    }

    @Test
    fun `quitar una etiqueta la desasigna sin borrarla del catalogo`() = runTest(dispatcher) {
        bookDao.stored[BOOK_ID] = libro()
        val etiqueta = collectionDao.seedTag("Ensayo")
        val viewModel = viewModel()
        advanceUntilIdle()
        viewModel.onAgregarEtiqueta("Ensayo")
        advanceUntilIdle()

        viewModel.onQuitarEtiqueta(etiqueta.id)
        advanceUntilIdle()

        assertTrue(viewModel.uiState.value.etiquetas.isEmpty())
        assertEquals(1, collectionDao.catalogoEtiquetas.size)
    }

    @Test
    fun `las colecciones se asignan y se quitan igual que las etiquetas`() = runTest(dispatcher) {
        bookDao.stored[BOOK_ID] = libro()
        val viewModel = viewModel()
        advanceUntilIdle()

        viewModel.onAgregarColeccion("Clásicos del siglo XX")
        advanceUntilIdle()
        assertEquals(
            listOf("Clásicos del siglo XX"),
            viewModel.uiState.value.colecciones.map { it.name },
        )

        viewModel.onQuitarColeccion(viewModel.uiState.value.colecciones.single().id)
        advanceUntilIdle()
        assertTrue(viewModel.uiState.value.colecciones.isEmpty())
    }

    @Test
    fun `cerrar la edicion limpia el aviso de guardado`() = runTest(dispatcher) {
        bookDao.stored[BOOK_ID] = libro()
        val viewModel = viewModel()
        advanceUntilIdle()

        viewModel.onGuardar()
        advanceUntilIdle()
        assertTrue(viewModel.uiState.value.guardado)

        viewModel.onEdicionCerrada()

        assertFalse(viewModel.uiState.value.guardado)
        assertNull(viewModel.uiState.value.error)
    }

    private fun viewModel(): EditarMetadatosViewModel = EditarMetadatosViewModel(
        bookId = BOOK_ID,
        books = BookRepository(bookDao) { INSTANT },
        collections = CollectionRepository(collectionDao) { INSTANT },
    )

    private fun libro() = BookEntity(
        id = BOOK_ID,
        title = "Ficciones",
        author = "Jorge Luis Borges",
        series = "Clásicos",
        seriesIndex = 2,
        language = "es",
        sourcePath = "sources/$BOOK_ID.epub",
        addedAt = INSTANT,
    )

    private companion object {
        const val BOOK_ID = "libro-editar-test"
        const val INSTANT = 1_700_000_000_000L
    }
}
