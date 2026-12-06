package com.artur282.aurea.player

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Contrato de [HistorialDeSaltos]: pila acotada de saltos manuales. El más
 * reciente se apila al final, [HistorialDeSaltos.anterior] lo devuelve y lo
 * quita, y el tope descarta siempre el más viejo.
 */
class HistorialDeSaltosTest {

    @Test
    fun `empieza vacio y anterior no devuelve nada`() {
        val historial = HistorialDeSaltos()

        assertTrue(historial.vacio)
        assertTrue(historial.saltos.isEmpty())
        assertNull(historial.ultimo)
        assertNull(historial.anterior())
    }

    @Test
    fun `anterior devuelve el ultimo salto apilado y lo quita`() {
        val historial = HistorialDeSaltos()
        historial.registrar(salto(1L))
        historial.registrar(salto(2L))

        assertEquals(salto(2L), historial.ultimo)
        assertEquals(salto(2L), historial.anterior())
        assertEquals(salto(1L), historial.anterior())
        assertNull(historial.anterior())
        assertTrue(historial.vacio)
    }

    @Test
    fun `los saltos se publican del mas reciente al mas viejo`() {
        val historial = HistorialDeSaltos()
        historial.registrar(salto(1L))
        historial.registrar(salto(2L))
        historial.registrar(salto(3L))

        assertEquals(listOf(salto(3L), salto(2L), salto(1L)), historial.saltos)
    }

    @Test
    fun `el tope descarta los saltos mas viejos`() {
        val historial = HistorialDeSaltos(tope = 3)
        (1L..5L).forEach { historial.registrar(salto(it)) }

        assertEquals(listOf(5L, 4L, 3L), historial.saltos.map { it.positionMs })
        assertEquals(salto(5L), historial.anterior())
        assertEquals(salto(4L), historial.anterior())
        assertEquals(salto(3L), historial.anterior())
        assertNull(historial.anterior())
    }

    @Test
    fun `limpiar olvida todos los saltos`() {
        val historial = HistorialDeSaltos()
        historial.registrar(salto(1L))
        historial.registrar(salto(2L))

        historial.limpiar()

        assertTrue(historial.vacio)
        assertTrue(historial.saltos.isEmpty())
        assertNull(historial.ultimo)
    }

    @Test
    fun `un tope no positivo no es un historial valido`() {
        assertThrows(IllegalArgumentException::class.java) { HistorialDeSaltos(tope = 0) }
        assertThrows(IllegalArgumentException::class.java) { HistorialDeSaltos(tope = -1) }
    }

    private fun salto(positionMs: Long) = Salto(
        chapterIndex = 2,
        positionMs = positionMs,
        etiqueta = EtiquetasDeSalto.SALTO_MANUAL,
    )
}
