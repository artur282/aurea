package com.artur282.audilibros.player

import com.artur282.audilibros.core.model.SidecarUtterance
import com.artur282.audilibros.core.readalong.ReadAlongParagraph
import com.artur282.audilibros.data.BookmarkEntity
import com.artur282.audilibros.data.BookmarkRepository
import com.artur282.audilibros.data.FakeBookmarkDao
import com.artur282.audilibros.playback.PlayerUiState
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
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/**
 * Contrato de [MarcadoresViewModel]: creación sellando capítulo, frase,
 * posición y nota (con validación y recorte), orden de la lista (más reciente
 * primero), edición de la nota, borrado por id y salto al punto marcado, más
 * el mapeo de posición a frase que usa la hoja al ajustar el tiempo.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class MarcadoresViewModelTest {

    private val dispatcher = StandardTestDispatcher()
    private val playback = FakePlaybackController(
        PlayerUiState(bookId = BOOK_ID, chapterIndex = 3, hasMedia = true),
    )
    private lateinit var dao: FakeBookmarkDao
    private var reloj = INSTANT

    @Before
    fun configurar() {
        Dispatchers.setMain(dispatcher)
        dao = FakeBookmarkDao()
        reloj = INSTANT
    }

    @After
    fun restaurar() {
        Dispatchers.resetMain()
    }

    @Test
    fun `crear sella el capitulo activo la frase la posicion y la nota`() = runTest(dispatcher) {
        val viewModel = viewModel()
        advanceUntilIdle()

        viewModel.onCrear(sentenceIndex = 5, positionMs = 12_345, nota = "Idea clave")
        advanceUntilIdle()

        val marcador = dao.bookmarks.single()
        assertEquals(BOOK_ID, marcador.bookId)
        assertEquals(3, marcador.chapterIndex)
        assertEquals(5, marcador.sentenceIndex)
        assertEquals(12_345L, marcador.positionMs)
        assertEquals("Idea clave", marcador.note)
        assertEquals(INSTANT, marcador.createdAt)
    }

    @Test
    fun `la nota se recorta y una nota en blanco deja el marcador sin nota`() =
        runTest(dispatcher) {
            val viewModel = viewModel()
            viewModel.onCrear(0, 1_000, "   ")
            viewModel.onCrear(1, 2_000, "  con espacios  ")
            viewModel.onCrear(
                2,
                3_000,
                "a".repeat(MarcadoresViewModel.MAX_CARACTERES_NOTA + 50),
            )
            advanceUntilIdle()

            assertNull(dao.bookmarks[0].note)
            assertEquals("con espacios", dao.bookmarks[1].note)
            assertEquals(
                MarcadoresViewModel.MAX_CARACTERES_NOTA,
                dao.bookmarks[2].note?.length,
            )
        }

    @Test
    fun `una frase o posicion negativas no crean marcador`() = runTest(dispatcher) {
        val viewModel = viewModel()
        viewModel.onCrear(-1, 1_000, "frase inválida")
        viewModel.onCrear(0, -1, "posición inválida")
        advanceUntilIdle()

        assertTrue(dao.bookmarks.isEmpty())
        assertTrue(viewModel.marcadores.value.isEmpty())
    }

    @Test
    fun `la lista va de la mas reciente a la mas antigua`() = runTest(dispatcher) {
        val viewModel = viewModel()
        reloj = 1_000
        viewModel.onCrear(0, 1_000, "primera")
        advanceUntilIdle()
        reloj = 2_000
        viewModel.onCrear(1, 2_000, "segunda")
        advanceUntilIdle()

        assertEquals(listOf("segunda", "primera"), viewModel.marcadores.value.map { it.note })
    }

    @Test
    fun `borrar quita el marcador por id`() = runTest(dispatcher) {
        val viewModel = viewModel()
        viewModel.onCrear(0, 1_000, null)
        advanceUntilIdle()
        val id = dao.bookmarks.single().id

        viewModel.onBorrar(id)
        advanceUntilIdle()

        assertTrue(dao.bookmarks.isEmpty())
        assertTrue(viewModel.marcadores.value.isEmpty())
    }

    @Test
    fun `editar la nota cambia solo la nota`() = runTest(dispatcher) {
        val viewModel = viewModel()
        viewModel.onCrear(4, 7_000, "vieja")
        advanceUntilIdle()
        val original = dao.bookmarks.single()

        viewModel.onActualizarNota(original.id, "nueva")
        advanceUntilIdle()

        assertEquals(original.copy(note = "nueva"), dao.bookmarks.single())
    }

    @Test
    fun `onIrA en otro capitulo carga el capitulo y busca la posicion`() = runTest(dispatcher) {
        val viewModel = viewModel()
        advanceUntilIdle()

        viewModel.onIrA(marcadorDe(chapterIndex = 9, positionMs = 45_678))
        advanceUntilIdle()

        assertEquals(listOf(9), playback.capitulosBuscados)
        assertEquals(listOf(45_678L), playback.seeks)
    }

    @Test
    fun `onIrA en el capitulo actual solo busca la posicion`() = runTest(dispatcher) {
        val viewModel = viewModel()
        advanceUntilIdle()

        viewModel.onIrA(marcadorDe(chapterIndex = 3, positionMs = 1_234))
        advanceUntilIdle()

        assertTrue(playback.capitulosBuscados.isEmpty())
        assertEquals(listOf(1_234L), playback.seeks)
    }

    @Test
    fun `la posicion mapea a la frase que suena`() {
        val paragraphs = listOf(
            parrafo(
                frase(0, parrafo = 0, startMs = 1_000),
                frase(1, parrafo = 0, startMs = 3_000),
            ),
            parrafo(
                frase(2, parrafo = 1, startMs = 6_000),
            ),
        )

        assertNull(fraseEn(paragraphs, -1))
        assertNull(fraseEn(paragraphs, 999))
        assertEquals(0, fraseEn(paragraphs, 1_000))
        assertEquals(0, fraseEn(paragraphs, 2_999))
        assertEquals(1, fraseEn(paragraphs, 5_000))
        assertEquals(1, fraseEn(paragraphs, 5_999))
        assertEquals(2, fraseEn(paragraphs, 6_000))
        assertEquals(2, fraseEn(paragraphs, 99_000))
        assertNull(fraseEn(emptyList(), 0))
    }

    private fun viewModel(): MarcadoresViewModel = MarcadoresViewModel(
        bookId = BOOK_ID,
        bookmarks = BookmarkRepository(dao) { reloj },
        playback = playback,
    )

    private fun marcadorDe(chapterIndex: Int, positionMs: Long) = BookmarkEntity(
        id = 1,
        bookId = BOOK_ID,
        chapterIndex = chapterIndex,
        sentenceIndex = 0,
        positionMs = positionMs,
        note = null,
        createdAt = INSTANT,
    )

    private fun parrafo(vararg frases: SidecarUtterance) =
        ReadAlongParagraph(index = frases.first().paragraphIndex, utterances = frases.toList())

    private fun frase(index: Int, parrafo: Int, startMs: Long) = SidecarUtterance(
        index = index,
        paragraphIndex = parrafo,
        startMs = startMs,
        endMs = startMs + 1_000,
        text = "Frase $index",
        charStart = 0,
        charEnd = 10,
    )

    private companion object {
        const val BOOK_ID = "libro-marcadores-test"
        const val INSTANT = 1_700_000_000_000L
    }
}
