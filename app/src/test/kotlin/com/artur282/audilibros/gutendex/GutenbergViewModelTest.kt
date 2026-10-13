package com.artur282.audilibros.gutendex

import com.artur282.audilibros.core.online.LibroGutendex
import com.artur282.audilibros.core.online.PaginaGutendex
import com.artur282.audilibros.descargas.DescargadorDeLibros
import com.artur282.audilibros.descargas.EstadoDeDescarga
import com.artur282.audilibros.descargas.FaseDeDescarga
import com.artur282.audilibros.descargas.ProgresoDeDescarga
import com.artur282.audilibros.descargas.ResultadoDeDescarga
import com.artur282.audilibros.descargas.SinEpubException
import java.net.UnknownHostException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.yield
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.UnconfinedTestDispatcher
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
 * Contrato de [GutenbergViewModel]: debounce de 400 ms, búsqueda inmediata al
 * cambiar idioma u orden, informes de descarga (alta y duplicado), paginación
 * que sigue el `next`, error sin conexión y cancelación que no deja informe.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class GutenbergViewModelTest {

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
    fun `la busqueda espera los 400 ms del debounce`() = runTest(dispatcher) {
        val cliente = FakeCliente()
        val viewModel = viewModel(cliente)

        viewModel.onConsulta("quijote")
        advanceTimeBy(399)
        runCurrent()
        assertEquals(emptyList<ConsultaGutendex>(), cliente.busquedas)

        advanceTimeBy(1)
        runCurrent()
        assertEquals(listOf(ConsultaGutendex(texto = "quijote")), cliente.busquedas)
    }

    @Test
    fun `teclear otra vez cancela la busqueda anterior`() = runTest(dispatcher) {
        val cliente = FakeCliente()
        val viewModel = viewModel(cliente)

        viewModel.onConsulta("qui")
        advanceTimeBy(100)
        runCurrent()
        viewModel.onConsulta("quijote")
        advanceUntilIdle()

        assertEquals(listOf(ConsultaGutendex(texto = "quijote")), cliente.busquedas)
    }

    @Test
    fun `cambiar el idioma busca de inmediato con el filtro`() = runTest(dispatcher) {
        val cliente = FakeCliente()
        val viewModel = viewModel(cliente)

        viewModel.onConsulta("quijote")
        advanceUntilIdle()
        viewModel.onIdioma("en")
        advanceUntilIdle()

        assertEquals(
            listOf(
                ConsultaGutendex(texto = "quijote"),
                ConsultaGutendex(texto = "quijote", idioma = "en"),
            ),
            cliente.busquedas,
        )
        assertEquals("en", viewModel.uiState.value.idioma)
    }

    @Test
    fun `cambiar el orden busca de inmediato con el orden nuevo`() = runTest(dispatcher) {
        val cliente = FakeCliente()
        val viewModel = viewModel(cliente)

        viewModel.onTema("novela")
        advanceUntilIdle()
        viewModel.onOrden(OrdenGutendex.ALEATORIO)
        advanceUntilIdle()

        assertEquals(
            listOf(
                ConsultaGutendex(tema = "novela"),
                ConsultaGutendex(tema = "novela", orden = OrdenGutendex.ALEATORIO),
            ),
            cliente.busquedas,
        )
    }

    @Test
    fun `sin texto ni tema no se busca y se limpia la lista`() = runTest(dispatcher) {
        val cliente = FakeCliente(pagina = PaginaGutendex(listOf(LIBRO), SIGUIENTE))
        val viewModel = viewModel(cliente)

        viewModel.onConsulta("quijote")
        advanceUntilIdle()
        viewModel.onConsulta("")
        advanceUntilIdle()

        assertEquals(1, cliente.busquedas.size)
        assertEquals(emptyList<LibroGutendex>(), viewModel.uiState.value.resultados)
        assertNull(viewModel.uiState.value.siguiente)
    }

    @Test
    fun `publica los resultados y apaga el indicador de busqueda`() = runTest(dispatcher) {
        val cliente = FakeCliente(pagina = PaginaGutendex(listOf(LIBRO), SIGUIENTE))
        val viewModel = viewModel(cliente)

        viewModel.onConsulta("quijote")
        advanceUntilIdle()

        assertFalse(viewModel.uiState.value.buscando)
        assertEquals(listOf(LIBRO), viewModel.uiState.value.resultados)
        assertEquals(SIGUIENTE, viewModel.uiState.value.siguiente)
        assertTrue(viewModel.uiState.value.hayMas)
        assertNull(viewModel.uiState.value.error)
    }

    @Test
    fun `sin conexion se avisa en espanol`() = runTest(dispatcher) {
        val cliente = FakeCliente(fallo = UnknownHostException("sin dns"))
        val viewModel = viewModel(cliente)

        viewModel.onConsulta("quijote")
        advanceUntilIdle()

        assertEquals(
            "Sin conexión. Las descargas son manuales: vuelve a intentarlo cuando tengas red.",
            viewModel.uiState.value.error,
        )
        assertFalse(viewModel.uiState.value.buscando)
    }

    @Test
    fun `cargar mas pide el next y anade la pagina`() = runTest(dispatcher) {
        val cliente = FakeCliente(
            pagina = PaginaGutendex(listOf(LIBRO), SIGUIENTE),
            siguientePagina = PaginaGutendex(listOf(OTRO_LIBRO), null),
        )
        val viewModel = viewModel(cliente)
        viewModel.onConsulta("quijote")
        advanceUntilIdle()

        viewModel.onCargarMas()
        advanceUntilIdle()

        assertEquals(listOf(SIGUIENTE), cliente.siguientes)
        assertEquals(listOf(LIBRO, OTRO_LIBRO), viewModel.uiState.value.resultados)
        assertNull(viewModel.uiState.value.siguiente)
        assertFalse(viewModel.uiState.value.cargandoMas)
    }

    @Test
    fun `cargar mas con la lista ya terminada no toca la red`() = runTest(dispatcher) {
        val cliente = FakeCliente()
        val viewModel = viewModel(cliente)

        viewModel.onCargarMas()
        advanceUntilIdle()

        assertEquals(emptyList<String>(), cliente.siguientes)
    }

    @Test
    fun `la descarga publica el estado descargando importando y exito`() = runTest(dispatcher) {
        val descargador = FakeDescargador()
        val viewModel = viewModel(descargador = descargador)
        val fases = mutableListOf<FaseDeDescarga?>()
        val coleccion = launch(UnconfinedTestDispatcher(testScheduler)) {
            viewModel.uiState.collect { fases += it.descargando?.fase }
        }
        val progresosDeBytes = mutableListOf<Pair<Long, Long>>()
        val observador = launch(UnconfinedTestDispatcher(testScheduler)) {
            viewModel.uiState.collect { estado ->
                estado.descargando?.let { progresosDeBytes += it.bytes to it.totalBytes }
            }
        }

        viewModel.onDescargar(LIBRO)
        advanceUntilIdle()
        coleccion.cancel()
        observador.cancel()

        assertEquals(
            listOf(null, null, FaseDeDescarga.DESCARGANDO, FaseDeDescarga.IMPORTANDO, null),
            fases,
        )
        assertTrue(progresosDeBytes.contains(10L to 100L))
        assertNull(viewModel.uiState.value.descargando)
        assertNotNull(viewModel.uiState.value.informe)
    }

    @Test
    fun `un fallo de descarga se marca para reintentar la descarga`() = runTest(dispatcher) {
        val descargador = FakeDescargador(fallo = SinEpubException())
        val viewModel = viewModel(descargador = descargador)

        viewModel.onDescargar(LIBRO)
        advanceUntilIdle()

        assertEquals("Este libro no ofrece EPUB", viewModel.uiState.value.error)
        assertTrue(viewModel.uiState.value.errorDeDescarga)
        assertNull(viewModel.uiState.value.descargando)

        viewModel.onDescargarSeleccionado()
        advanceUntilIdle()

        assertEquals(2, descargador.llamadas)
    }

    @Test
    fun `una descarga importada informa del alta y de la copia`() = runTest(dispatcher) {
        val descargador = FakeDescargador()
        val viewModel = viewModel(descargador = descargador)

        viewModel.onDescargar(LIBRO)
        advanceUntilIdle()

        assertEquals(
            "Añadido a la biblioteca y guardado en Download/Audilibros",
            viewModel.uiState.value.informe,
        )
        assertNull(viewModel.uiState.value.descargando)
        assertEquals(
            ArchivoDescargado(
                nombre = "Don Quijote de la Mancha - Miguel de Cervantes Saavedra.epub",
                ruta = "/descargas/2000.epub",
            ),
            viewModel.uiState.value.archivoDescargado,
        )
    }

    @Test
    fun `un duplicado informa de que ya estaba`() = runTest(dispatcher) {
        val descargador = FakeDescargador(
            resultado = ResultadoDeDescarga(
                titulo = "Don Quijote de la Mancha",
                nombreFichero = "Don Quijote de la Mancha.epub",
                rutaLocal = "/descargas/2000.epub",
                estado = EstadoDeDescarga.DUPLICADO,
                copiaPublica = false,
            ),
        )
        val viewModel = viewModel(descargador = descargador)

        viewModel.onDescargar(LIBRO)
        advanceUntilIdle()

        assertEquals("Ya estaba en la biblioteca", viewModel.uiState.value.informe)
    }

    @Test
    fun `cancelar la descarga deja el estado en reposo sin informe`() = runTest(dispatcher) {
        val descargador = FakeDescargador(espera = CompletableDeferred())
        val viewModel = viewModel(descargador = descargador)

        viewModel.onDescargar(LIBRO)
        runCurrent()
        assertNotNull(viewModel.uiState.value.descargando)

        viewModel.onCancelarDescarga()
        advanceUntilIdle()

        assertNull(viewModel.uiState.value.descargando)
        assertNull(viewModel.uiState.value.informe)
        assertNull(viewModel.uiState.value.error)
    }

    @Test
    fun `el boton solo se habilita para libros con epub`() {
        val viewModel = viewModel()

        viewModel.onSeleccionar(LIBRO)
        assertTrue(viewModel.uiState.value.descargable)

        viewModel.onSeleccionar(LIBRO.copy(epubUrl = null))
        assertFalse(viewModel.uiState.value.descargable)
    }

    private fun viewModel(
        cliente: ClienteGutendex = FakeCliente(),
        descargador: DescargadorDeLibros = FakeDescargador(),
    ) = GutenbergViewModel(
        cliente = cliente,
        descargador = descargador,
        ioDispatcher = dispatcher,
    )

    private class FakeCliente(
        private val pagina: PaginaGutendex = PaginaGutendex(emptyList(), null),
        private val siguientePagina: PaginaGutendex = PaginaGutendex(emptyList(), null),
        private val fallo: Exception? = null,
    ) : ClienteGutendex {

        val busquedas = mutableListOf<ConsultaGutendex>()
        val siguientes = mutableListOf<String>()

        override suspend fun buscar(consulta: ConsultaGutendex, pagina: Int): PaginaGutendex {
            busquedas += consulta
            fallo?.let { throw it }
            return this.pagina
        }

        override suspend fun siguiente(url: String): PaginaGutendex {
            siguientes += url
            fallo?.let { throw it }
            return siguientePagina
        }
    }

    private class FakeDescargador(
        private val resultado: ResultadoDeDescarga = ResultadoDeDescarga(
            titulo = "Don Quijote de la Mancha",
            nombreFichero = "Don Quijote de la Mancha - Miguel de Cervantes Saavedra.epub",
            rutaLocal = "/descargas/2000.epub",
            estado = EstadoDeDescarga.IMPORTADO,
            copiaPublica = true,
        ),
        private val espera: CompletableDeferred<Unit>? = null,
        private val fallo: Exception? = null,
    ) : DescargadorDeLibros {

        var llamadas = 0
        val progresos = mutableListOf<ProgresoDeDescarga>()

        override suspend fun descargar(
            libro: LibroGutendex,
            onProgreso: (ProgresoDeDescarga) -> Unit,
        ): ResultadoDeDescarga {
            llamadas++
            listOf(
                ProgresoDeDescarga(libro.titulo, FaseDeDescarga.DESCARGANDO, 10, 100),
                ProgresoDeDescarga(libro.titulo, FaseDeDescarga.IMPORTANDO, 100, 100),
            ).forEach { progreso ->
                progresos += progreso
                onProgreso(progreso)
                yield()
            }
            fallo?.let { throw it }
            espera?.await()
            return resultado
        }
    }

    private companion object {
        const val SIGUIENTE = "https://gutendex.com/books/?languages=es&page=2"

        val LIBRO = LibroGutendex(
            id = 2000,
            titulo = "Don Quijote de la Mancha",
            autores = listOf("Miguel de Cervantes Saavedra"),
            temas = listOf("Novela"),
            idiomas = listOf("es"),
            descargas = 45678,
            epubUrl = "https://www.gutenberg.org/ebooks/2000.epub3.images",
            htmlUrl = null,
            txtUrl = null,
        )

        val OTRO_LIBRO = LIBRO.copy(id = 1524, titulo = "Hamlet, príncipe de Dinamarca")
    }
}
