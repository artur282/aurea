package com.artur282.audilibros.biblioteca

import android.net.Uri
import android.net.UriDePrueba
import com.artur282.audilibros.conversion.ConversionQueue
import com.artur282.audilibros.conversion.RecordingScheduler
import com.artur282.audilibros.data.BookRepository
import com.artur282.audilibros.data.ChapterRepository
import com.artur282.audilibros.data.ConversionJobRepository
import com.artur282.audilibros.data.FakeBookDao
import com.artur282.audilibros.data.FakeChapterDao
import com.artur282.audilibros.data.FakeConversionJobDao
import com.artur282.audilibros.data.FakeListeningSessionDao
import com.artur282.audilibros.data.ListeningSessionRepository
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/**
 * Contrato de la importación por carpeta en [BibliotecaViewModel]: el barrido
 * publica `total = 0` («Buscando EPUB y PDF…»), el informe llega al terminar,
 * cancelar deja el estado en reposo sin informe y un fallo se puede reintentar.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class BibliotecaViewModelCarpetaTest {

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
    fun `durante el barrido publica total cero`() = runTest(dispatcher) {
        val importador = FakeImportador()
        importador.esperaDeBarrido = CompletableDeferred()
        val viewModel = viewModel(importador)

        viewModel.onImportarCarpeta(ARBOL)
        runCurrent()

        assertEquals(1, importador.barridos)
        assertEquals(ImportProgress(current = 0, total = 0, title = ""), viewModel.uiState.value.importing)

        importador.esperaDeBarrido!!.complete(Unit)
        advanceUntilIdle()

        assertNull(viewModel.uiState.value.importing)
    }

    @Test
    fun `publica el progreso y el informe con importados duplicados y fallos`() = runTest(dispatcher) {
        val importador = FakeImportador(
            informe = ImportReport(
                imported = listOf("Uno", "Dos"),
                duplicates = listOf("Tres"),
                failed = listOf(ImportFailure("roto.epub", "No se pudo abrir")),
            ),
        )
        importador.progreso = listOf(
            ImportProgress(current = 1, total = 2, title = "Uno"),
            ImportProgress(current = 2, total = 2, title = "Dos"),
        )
        val viewModel = viewModel(importador)
        val vistos = mutableListOf<ImportProgress?>()
        importador.alPublicarProgreso = { vistos += viewModel.uiState.value.importing }

        viewModel.onImportarCarpeta(ARBOL)
        advanceUntilIdle()

        assertEquals(
            listOf(
                ImportProgress(current = 1, total = 2, title = "Uno"),
                ImportProgress(current = 2, total = 2, title = "Dos"),
            ),
            vistos,
        )
        assertNull(viewModel.uiState.value.importing)
        assertEquals(importador.informe, viewModel.uiState.value.importReport)
        assertNull(viewModel.uiState.value.error)
    }

    @Test
    fun `cancelar el barrido deja el estado en reposo y sin informe`() = runTest(dispatcher) {
        val importador = FakeImportador()
        importador.esperaDeBarrido = CompletableDeferred()
        val viewModel = viewModel(importador)

        viewModel.onImportarCarpeta(ARBOL)
        runCurrent()
        assertNotNull(viewModel.uiState.value.importing)

        viewModel.onCancelarImportacion()
        advanceUntilIdle()

        assertNull(viewModel.uiState.value.importing)
        assertNull(viewModel.uiState.value.importReport)
        assertNull(viewModel.uiState.value.error)
    }

    @Test
    fun `un fallo del importador se muestra y reintentar repite la carpeta`() = runTest(dispatcher) {
        val importador = FakeImportador()
        importador.fallo = IllegalStateException("Carpeta ilegible")
        val viewModel = viewModel(importador)

        viewModel.onImportarCarpeta(ARBOL)
        advanceUntilIdle()
        assertEquals("Carpeta ilegible", viewModel.uiState.value.error)
        assertNull(viewModel.uiState.value.importing)

        importador.fallo = null
        importador.informe = ImportReport(listOf("Uno"), emptyList(), emptyList())
        viewModel.reintentar()
        advanceUntilIdle()

        assertNull(viewModel.uiState.value.error)
        assertEquals(2, importador.barridos)
        assertEquals(listOf("Uno"), viewModel.uiState.value.importReport?.imported)
    }

    private fun viewModel(importador: ImportadorBiblioteca) = BibliotecaViewModel(
        books = BookRepository(FakeBookDao()) { INSTANT },
        importador = importador,
        queue = ConversionQueue(
            ConversionJobRepository(FakeConversionJobDao()) { INSTANT },
            RecordingScheduler(),
            CoroutineScope(Job()),
        ),
        chapters = ChapterRepository(FakeChapterDao()),
        sesiones = ListeningSessionRepository(FakeListeningSessionDao()) { INSTANT },
    )

    /**
     * Doble de [ImportadorBiblioteca]: la carpeta se queda «barriendo» hasta que
     * el test completa [esperaDeBarrido] (o cancela la importación).
     */
    private class FakeImportador(
        var informe: ImportReport = ImportReport(emptyList(), emptyList(), emptyList()),
    ) : ImportadorBiblioteca {

        var fallo: Exception? = null
        var progreso: List<ImportProgress> = emptyList()
        var esperaDeBarrido: CompletableDeferred<Unit>? = null
        var alPublicarProgreso: ((ImportProgress) -> Unit)? = null
        var barridos = 0

        override suspend fun importar(
            uris: List<Uri>,
            onProgress: (ImportProgress) -> Unit,
        ): ImportReport = informe

        override suspend fun importarCarpeta(
            treeUri: Uri,
            onProgress: (ImportProgress) -> Unit,
        ): ImportReport {
            barridos++
            fallo?.let { throw it }
            esperaDeBarrido?.await()
            progreso.forEach { avance ->
                onProgress(avance)
                alPublicarProgreso?.invoke(avance)
            }
            return informe
        }
    }

    private companion object {
        const val INSTANT = 1_700_000_000_000L
        val ARBOL: Uri = UriDePrueba("content://arbol")
    }
}
