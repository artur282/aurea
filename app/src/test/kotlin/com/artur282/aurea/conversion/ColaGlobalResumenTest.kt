package com.artur282.aurea.conversion

import com.artur282.aurea.data.BookQueueSummary
import com.artur282.aurea.data.JobState
import com.artur282.aurea.data.QueueRow
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Reglas puras del gestor de conversión: el resumen de la cabecera, el estado
 * y la acción de cada tarjeta y las etiquetas del capítulo activo. Se prueban
 * sin Compose ni Room.
 */
class ColaGlobalResumenTest {

    @Test
    fun `el resumen suma todos los estados de los libros visibles`() {
        val resumen = resumenDeCola(
            cola = emptyList(),
            libros = listOf(
                libro("a", pending = 2, running = 1, done = 3),
                libro("b", done = 4, failed = 1, evicted = 1),
            ),
            pausados = emptySet(),
        )

        assertEquals(12, resumen.total)
        assertEquals(7, resumen.listos)
        assertEquals(1, resumen.enCurso)
        assertEquals(2, resumen.enCola)
        assertEquals(1, resumen.fallidos)
        assertEquals(1, resumen.liberados)
        assertEquals(58, resumen.porcentaje)
    }

    @Test
    fun `el porcentaje global es cero sin trabajo y redondea hacia abajo`() {
        assertEquals(0, resumenDeCola(emptyList(), emptyList(), emptySet()).porcentaje)

        val unTercio = resumenDeCola(
            cola = emptyList(),
            libros = listOf(libro("a", pending = 2, done = 1)),
            pausados = emptySet(),
        )

        assertEquals(33, unTercio.porcentaje)
    }

    @Test
    fun `el libro activo es el que convierte y lleva el porcentaje del libro`() {
        val resumen = resumenDeCola(
            cola = listOf(
                fila("b", 2, JobState.RUNNING, progress = 64, titulo = "Arrakis"),
                fila("a", 0, JobState.PENDING),
            ),
            libros = listOf(
                libro("a", pending = 1, done = 1),
                libro("b", pending = 2, done = 1),
            ),
            pausados = emptySet(),
        )

        val activo = resumen.libroActivo
        assertEquals("b", activo?.bookId)
        assertEquals("Libro b", activo?.titulo)
        assertEquals(EstadoLibroActivo.CONVIRTIENDO, activo?.estado)
        assertEquals(33, activo?.porcentaje)
    }

    @Test
    fun `sin nada convirtiendo el libro activo es el primero en cola`() {
        val resumen = resumenDeCola(
            cola = listOf(fila("a", 0, JobState.PENDING)),
            libros = listOf(libro("a", pending = 1)),
            pausados = emptySet(),
        )

        assertEquals("a", resumen.libroActivo?.bookId)
        assertEquals(EstadoLibroActivo.EN_ESPERA, resumen.libroActivo?.estado)
    }

    @Test
    fun `un libro pausado con pendientes figura como pausado`() {
        val resumen = resumenDeCola(
            cola = listOf(fila("a", 0, JobState.PENDING)),
            libros = listOf(libro("a", pending = 1)),
            pausados = setOf("a"),
        )

        assertEquals(EstadoLibroActivo.PAUSADO, resumen.libroActivo?.estado)
    }

    @Test
    fun `sin filas de cola no hay libro activo`() {
        val resumen = resumenDeCola(
            cola = emptyList(),
            libros = listOf(libro("a", done = 2)),
            pausados = emptySet(),
        )

        assertNull(resumen.libroActivo)
        assertEquals(2, resumen.listos)
    }

    @Test
    fun `sin filas de cola el resumen propone el primer libro con pendientes`() {
        val resumen = resumenDeCola(
            cola = emptyList(),
            libros = listOf(libro("a", done = 2), libro("b", pending = 1)),
            pausados = setOf("b"),
        )

        assertEquals("b", resumen.libroActivo?.bookId)
        assertEquals(EstadoLibroActivo.PAUSADO, resumen.libroActivo?.estado)
    }

    @Test
    fun `la tarjeta marca convirtiendo aunque haya fallos`() {
        assertEquals(
            EstadoTarjetaCola.CONVIRTIENDO,
            estadoDeTarjeta(libro("a", running = 1, failed = 1), pausado = false),
        )
    }

    @Test
    fun `la tarjeta pausada gana al fallo y mantiene reintentar`() {
        val libro = libro("a", pending = 1, failed = 1)

        assertEquals(EstadoTarjetaCola.PAUSADO, estadoDeTarjeta(libro, pausado = true))
        assertEquals(AccionTarjetaCola.REINTENTAR, accionDeTarjeta(libro, pausado = true))
    }

    @Test
    fun `la tarjeta distingue fallido liberado terminado y en cola`() {
        assertEquals(
            EstadoTarjetaCola.FALLIDO,
            estadoDeTarjeta(libro("a", done = 2, failed = 1), pausado = false),
        )
        assertEquals(
            EstadoTarjetaCola.LIBERADO,
            estadoDeTarjeta(libro("a", done = 2, evicted = 1), pausado = false),
        )
        assertEquals(
            EstadoTarjetaCola.TERMINADO,
            estadoDeTarjeta(libro("a", done = 3), pausado = false),
        )
        assertEquals(
            EstadoTarjetaCola.EN_COLA,
            estadoDeTarjeta(libro("a", pending = 3), pausado = false),
        )
    }

    @Test
    fun `la accion de la tarjeta prioriza reintentar y distingue reanudar de pausar`() {
        assertEquals(
            AccionTarjetaCola.REINTENTAR,
            accionDeTarjeta(libro("a", pending = 1, failed = 1), pausado = false),
        )
        assertEquals(
            AccionTarjetaCola.REINTENTAR,
            accionDeTarjeta(libro("a", done = 1, evicted = 1), pausado = true),
        )
        assertEquals(
            AccionTarjetaCola.REANUDAR,
            accionDeTarjeta(libro("a", pending = 1), pausado = true),
        )
        assertEquals(
            AccionTarjetaCola.PAUSAR,
            accionDeTarjeta(libro("a", running = 1), pausado = false),
        )
        assertNull(accionDeTarjeta(libro("a", done = 2), pausado = false))
    }

    @Test
    fun `el texto de capitulos concuerda en singular y plural`() {
        assertEquals("1 de 1 capítulo", textoDeCapitulos(1, 1))
        assertEquals("0 de 3 capítulos", textoDeCapitulos(0, 3))
    }

    @Test
    fun `la etiqueta del capitulo usa el indice base uno y omite el titulo vacio`() {
        assertEquals("Cap. 1 — El tablero", etiquetaDeCapitulo(0, "El tablero"))
        assertEquals("Cap. 12", etiquetaDeCapitulo(11, null))
        assertEquals("Cap. 3", etiquetaDeCapitulo(2, "   "))
    }

    @Test
    fun `el estado del capitulo muestra el porcentaje solo cuando convierte`() {
        assertEquals(
            "Convirtiendo 64 %",
            etiquetaDeEstadoCapitulo(fila("a", 0, JobState.RUNNING, progress = 64), pausado = false),
        )
        assertEquals(
            "En cola",
            etiquetaDeEstadoCapitulo(fila("a", 0, JobState.PENDING), pausado = false),
        )
        assertEquals(
            "En espera",
            etiquetaDeEstadoCapitulo(fila("a", 0, JobState.PENDING), pausado = true),
        )
    }

    @Test
    fun `el capitulo en cola de un libro prefiere el que convierte`() {
        val convirtiendo = fila("a", 2, JobState.RUNNING)
        val pendiente = fila("a", 0, JobState.PENDING)

        assertEquals(convirtiendo, capituloEnCola(listOf(pendiente, convirtiendo), "a"))
        assertEquals(pendiente, capituloEnCola(listOf(pendiente), "a"))
        assertNull(capituloEnCola(listOf(pendiente), "b"))
    }

    @Test
    fun `hay trabajo pendiente aunque no quede nada en la cola activa`() {
        assertFalse(
            ColaGlobalUiState(libros = listOf(libro("a", done = 2))).hayTrabajoPendiente,
        )
        assertTrue(
            ColaGlobalUiState(libros = listOf(libro("a", failed = 1))).hayTrabajoPendiente,
        )
        assertTrue(
            ColaGlobalUiState(libros = listOf(libro("a", pending = 1))).hayTrabajoPendiente,
        )
        assertTrue(
            ColaGlobalUiState(libros = listOf(libro("a", evicted = 1))).hayTrabajoPendiente,
        )
        assertFalse(ColaGlobalUiState().hayTrabajoPendiente)
    }

    @Test
    fun `el resumen ignora los completados que el usuario aparto`() {
        val state = ColaGlobalUiState(
            libros = listOf(libro("a", done = 2), libro("b", pending = 1)),
            completadosOcultos = setOf("a"),
        )

        assertEquals(1, state.resumen.total)
        assertEquals(0, state.resumen.listos)
        assertEquals(1, state.resumen.enCola)
    }

    private fun libro(
        bookId: String,
        pending: Int = 0,
        running: Int = 0,
        done: Int = 0,
        failed: Int = 0,
        evicted: Int = 0,
    ): BookQueueSummary = BookQueueSummary(
        bookId = bookId,
        bookTitle = "Libro $bookId",
        pending = pending,
        running = running,
        done = done,
        failed = failed,
        evicted = evicted,
    )

    private fun fila(
        bookId: String,
        chapterIndex: Int,
        state: JobState,
        progress: Int = 0,
        titulo: String? = null,
    ): QueueRow = QueueRow(
        bookId = bookId,
        bookTitle = "Libro $bookId",
        chapterIndex = chapterIndex,
        chapterTitle = titulo,
        state = state,
        progress = progress,
    )
}