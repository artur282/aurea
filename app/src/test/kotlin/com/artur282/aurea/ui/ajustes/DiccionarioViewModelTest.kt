package com.artur282.aurea.ui.ajustes

import com.artur282.aurea.core.text.PronunciationDictionaryJson
import com.artur282.aurea.core.text.PronunciationRule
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
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/**
 * Contrato de [DiccionarioViewModel]: carga las reglas guardadas, alta/edición/
 * borrado con validación por regla, guardado que sólo persiste patrones válidos
 * y «Probar» con la normalización completa ([com.artur282.aurea.core.text.TextNormalizer]).
 */
@OptIn(ExperimentalCoroutinesApi::class)
class DiccionarioViewModelTest {

    private val dispatcher = StandardTestDispatcher()

    @Before
    fun configurar() {
        Dispatchers.setMain(dispatcher)
    }

    @After
    fun restaurar() {
        Dispatchers.resetMain()
    }

    @Test
    fun `carga las reglas guardadas y no marca cambios`() = runTest(dispatcher) {
        val viewModel = viewModel(
            """[{"pattern":"Fulgrim","replacement":"Fúlgrim"}]""",
        )
        advanceUntilIdle()

        val state = viewModel.uiState.value
        assertFalse(state.cargando)
        assertEquals(
            listOf("Fulgrim" to "Fúlgrim"),
            state.reglas.map { it.patron to it.reemplazo },
        )
        assertFalse(state.hayCambios)
    }

    @Test
    fun `sin diccionario guardado arranca vacio`() = runTest(dispatcher) {
        val viewModel = viewModel()
        advanceUntilIdle()

        val state = viewModel.uiState.value
        assertFalse(state.cargando)
        assertTrue(state.reglas.isEmpty())
        assertFalse(state.hayCambios)
        assertNull(state.error)
    }

    @Test
    fun `alta edicion y borrado marcan cambios`() = runTest(dispatcher) {
        val viewModel = viewModel()
        advanceUntilIdle()

        viewModel.onAgregarRegla()
        assertEquals(1, viewModel.uiState.value.reglas.size)
        assertTrue(viewModel.uiState.value.hayCambios)
        assertNotNull(
            "Una regla recién añadida nace sin patrón: debe avisar",
            viewModel.uiState.value.reglas.single().errorPatron,
        )

        viewModel.onCambiarPatron(0, "Fulgrim")
        viewModel.onCambiarReemplazo(0, "Fúlgrim")
        assertNull(viewModel.uiState.value.reglas.single().errorPatron)
        assertEquals("Fúlgrim", viewModel.uiState.value.reglas.single().reemplazo)

        viewModel.onEliminarRegla(0)
        assertTrue(viewModel.uiState.value.reglas.isEmpty())
    }

    @Test
    fun `un patron invalido se marca en su regla`() = runTest(dispatcher) {
        val viewModel = viewModel()
        advanceUntilIdle()
        viewModel.onAgregarRegla()

        viewModel.onCambiarPatron(0, "(")

        val error = viewModel.uiState.value.reglas.single().errorPatron
        assertTrue(
            "El error debe incluir el patrón: $error",
            error!!.contains("("),
        )
    }

    @Test
    fun `guardar con patrones invalidos no persiste`() = runTest(dispatcher) {
        val ajustes = FakeAjustesDeDiccionario()
        val viewModel = DiccionarioViewModel(ajustes)
        advanceUntilIdle()
        viewModel.onAgregarRegla()
        viewModel.onCambiarPatron(0, "(")

        viewModel.onGuardar()
        advanceUntilIdle()

        assertTrue("No debió persistir nada: ${ajustes.guardados}", ajustes.guardados.isEmpty())
        assertNotNull(viewModel.uiState.value.error)
        assertTrue(viewModel.uiState.value.hayCambios)
    }

    @Test
    fun `guardar serializa y persiste las reglas`() = runTest(dispatcher) {
        val ajustes = FakeAjustesDeDiccionario()
        val viewModel = DiccionarioViewModel(ajustes)
        advanceUntilIdle()
        viewModel.onAgregarRegla()
        viewModel.onCambiarPatron(0, "Fulgrim")
        viewModel.onCambiarReemplazo(0, "Fúlgrim")

        viewModel.onGuardar()
        advanceUntilIdle()

        val guardado = ajustes.guardados.single()
        assertEquals(
            listOf(PronunciationRule("Fulgrim", "Fúlgrim")),
            PronunciationDictionaryJson.parse(guardado),
        )
        assertFalse(viewModel.uiState.value.hayCambios)
        assertFalse(viewModel.uiState.value.guardando)
    }

    @Test
    fun `probar aplica el diccionario sobre la normalizacion completa`() = runTest(dispatcher) {
        val viewModel = viewModel(
            """[{"pattern":"Fulgrim","replacement":"Fúlgrim"}]""",
        )
        advanceUntilIdle()

        viewModel.onCambiarProbarEntrada("Fulgrim y el año 1984")
        viewModel.onProbar()

        assertEquals(
            "Fúlgrim y el año mil novecientos ochenta y cuatro",
            viewModel.uiState.value.probarSalida,
        )
    }

    @Test
    fun `probar ignora las reglas con el patron invalido`() = runTest(dispatcher) {
        val viewModel = viewModel(
            """[{"pattern":"Fulgrim","replacement":"Fúlgrim"}]""",
        )
        advanceUntilIdle()
        viewModel.onAgregarRegla()
        viewModel.onCambiarPatron(1, "(")
        viewModel.onCambiarProbarEntrada("Fulgrim")

        viewModel.onProbar()

        assertEquals("Fúlgrim", viewModel.uiState.value.probarSalida)
    }

    @Test
    fun `un diccionario guardado corrupto avisa sin reventar`() = runTest(dispatcher) {
        val viewModel = viewModel("[{roto")
        advanceUntilIdle()

        val state = viewModel.uiState.value
        assertFalse(state.cargando)
        assertNotNull(state.error)
        assertTrue(state.reglas.isEmpty())
    }

    @Test
    fun `importar json reemplaza el borrador y marca cambios`() = runTest(dispatcher) {
        val viewModel = viewModel()
        advanceUntilIdle()

        viewModel.onImportarJson("""[{"pattern":"Fulgrim","replacement":"Fúlgrim"}]""")

        val state = viewModel.uiState.value
        assertEquals(
            listOf("Fulgrim" to "Fúlgrim"),
            state.reglas.map { it.patron to it.reemplazo },
        )
        assertTrue(state.hayCambios)
        assertNull(state.error)
    }

    @Test
    fun `importar json invalido avisa y no pisa las reglas`() = runTest(dispatcher) {
        val viewModel = viewModel(
            """[{"pattern":"Fulgrim","replacement":"Fúlgrim"}]""",
        )
        advanceUntilIdle()

        viewModel.onImportarJson("""[{"pattern":"(","replacement":"x"}]""")

        val state = viewModel.uiState.value
        assertEquals(1, state.reglas.size)
        assertEquals("Fulgrim", state.reglas.single().patron)
        assertNotNull(state.error)
        assertFalse(state.hayCambios)
    }

    @Test
    fun `exportar json omite las reglas invalidas`() = runTest(dispatcher) {
        val viewModel = viewModel(
            """[{"pattern":"Fulgrim","replacement":"Fúlgrim"}]""",
        )
        advanceUntilIdle()
        viewModel.onAgregarRegla()
        viewModel.onCambiarPatron(1, "(")

        val json = viewModel.jsonParaExportar()

        assertEquals(
            listOf(PronunciationRule("Fulgrim", "Fúlgrim")),
            PronunciationDictionaryJson.parse(json),
        )
    }

    private fun viewModel(inicial: String = EMPTY_JSON): DiccionarioViewModel =
        DiccionarioViewModel(FakeAjustesDeDiccionario(inicial))

    private companion object {
        const val EMPTY_JSON = "[]"
    }
}
