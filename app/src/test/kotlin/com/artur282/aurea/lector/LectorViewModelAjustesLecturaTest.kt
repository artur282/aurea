package com.artur282.aurea.lector

import com.artur282.aurea.data.BookEntity
import com.artur282.aurea.data.BookFormat
import com.artur282.aurea.data.BookRepository
import com.artur282.aurea.data.ChapterRepository
import com.artur282.aurea.data.ConversionJobRepository
import com.artur282.aurea.data.FakeBookDao
import com.artur282.aurea.data.FakeChapterDao
import com.artur282.aurea.data.FakeConversionJobDao
import com.artur282.aurea.data.FakeProgressDao
import com.artur282.aurea.data.ProgressRepository
import com.artur282.aurea.data.settings.AjustesDeLectura
import com.artur282.aurea.data.settings.PaletaLectura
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
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

/**
 * Contrato de los ajustes de lectura nuevos en [LectorViewModel]: el margen
 * lateral y la paleta guardados llegan al estado del lector y cada cambio de
 * la hoja se persiste en el contrato de ajustes.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class LectorViewModelAjustesLecturaTest {

    @get:Rule
    val temporal = TemporaryFolder()

    private val dispatcher = StandardTestDispatcher()
    private val bookDao = FakeBookDao()
    private val chapterDao = FakeChapterDao()
    private val jobDao = FakeConversionJobDao()
    private val progressDao = FakeProgressDao()

    @Before
    fun configurar() {
        Dispatchers.setMain(dispatcher)
        bookDao.stored[BOOK_ID] = BookEntity(
            id = BOOK_ID,
            title = "Ficciones",
            format = BookFormat.EPUB,
            sourcePath = "sources/$BOOK_ID.epub",
            addedAt = 0,
        )
    }

    @After
    fun restaurar() {
        Dispatchers.resetMain()
    }

    @Test
    fun `el margen y la paleta guardados llegan al estado`() = runTest(dispatcher) {
        val ajustes = FakeAjustes(margen = 24, paleta = PaletaLectura.SEPIA)

        val viewModel = viewModel(ajustes)
        advanceUntilIdle()

        assertEquals(24, viewModel.uiState.value.margenLateralDp)
        assertEquals(PaletaLectura.SEPIA, viewModel.uiState.value.paleta)
    }

    @Test
    fun `los cambios de margen y paleta se persisten y vuelven al estado`() =
        runTest(dispatcher) {
            val ajustes = FakeAjustes()
            val viewModel = viewModel(ajustes)
            advanceUntilIdle()

            viewModel.onMargenLateral(8)
            viewModel.onPaleta(PaletaLectura.OLED)
            advanceUntilIdle()

            assertEquals(8, ajustes.margenGuardado)
            assertEquals(PaletaLectura.OLED, ajustes.paletaGuardada)
            assertEquals(8, viewModel.uiState.value.margenLateralDp)
            assertEquals(PaletaLectura.OLED, viewModel.uiState.value.paleta)
        }

    private fun viewModel(ajustes: FakeAjustes): LectorViewModel {
        val cache = LectorTextCache(temporal.root)
        cache.escribir(BOOK_ID, 0, listOf("Texto"))
        return LectorViewModel(
            bookId = BOOK_ID,
            books = BookRepository(bookDao),
            chapters = ChapterRepository(chapterDao),
            jobs = ConversionJobRepository(jobDao),
            progress = ProgressRepository(progressDao),
            settings = ajustes,
            fuente = FuenteFalsa(),
            cache = cache,
            ioDispatcher = dispatcher,
        )
    }

    private class FuenteFalsa : FuenteDeTextoDeLibro {
        override suspend fun capitulosDe(book: BookEntity): List<CapituloDeLectura> =
            listOf(CapituloDeLectura(0, "Capítulo 1", listOf("Texto")))
    }

    private class FakeAjustes(
        tamano: Int = AjustesDeLectura.TAMANO_POR_DEFECTO,
        interlineado: Float = AjustesDeLectura.INTERLINEADO_POR_DEFECTO,
        margen: Int = AjustesDeLectura.MARGEN_POR_DEFECTO,
        paleta: PaletaLectura = AjustesDeLectura.PALETA_POR_DEFECTO,
    ) : AjustesDeLectura {

        private val tamanoState = MutableStateFlow(tamano)
        private val interlineadoState = MutableStateFlow(interlineado)
        private val margenState = MutableStateFlow(margen)
        private val paletaState = MutableStateFlow(paleta)

        var margenGuardado: Int? = null
        var paletaGuardada: PaletaLectura? = null

        override val tamanoTextoSp: Flow<Int> = tamanoState
        override val interlineado: Flow<Float> = interlineadoState
        override val margenLateralDp: Flow<Int> = margenState
        override val paletaLectura: Flow<PaletaLectura> = paletaState

        override suspend fun setTamanoTextoSp(sp: Int) {
            tamanoState.value = sp
        }

        override suspend fun setInterlineado(valor: Float) {
            interlineadoState.value = valor
        }

        override suspend fun setMargenLateral(dp: Int) {
            margenGuardado = dp
            margenState.value = dp
        }

        override suspend fun setPaletaLectura(paleta: PaletaLectura) {
            paletaGuardada = paleta
            paletaState.value = paleta
        }
    }

    private companion object {
        const val BOOK_ID = "lector-ajustes"
    }
}
