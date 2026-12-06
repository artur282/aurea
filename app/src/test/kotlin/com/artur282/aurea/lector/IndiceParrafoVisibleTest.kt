package com.artur282.aurea.lector

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * Contrato de `indiceDelPrimerParrafoVisible`: el acceso fijo «Escuchar desde
 * aquí» del lector apunta al párrafo que se ve arriba y nunca a un índice que
 * no exista, aunque un capítulo nuevo herede el scroll del anterior.
 */
class IndiceParrafoVisibleTest {

    @Test
    fun `el indice visible es el primer parrafo de la lista`() {
        assertEquals(0, indiceDelPrimerParrafoVisible(firstVisibleItemIndex = 0, total = 5))
        assertEquals(3, indiceDelPrimerParrafoVisible(firstVisibleItemIndex = 3, total = 5))
    }

    @Test
    fun `sin parrafos no hay parrafo visible`() {
        assertNull(indiceDelPrimerParrafoVisible(firstVisibleItemIndex = 0, total = 0))
    }

    @Test
    fun `un indice por encima del total se acota al ultimo parrafo`() {
        assertEquals(4, indiceDelPrimerParrafoVisible(firstVisibleItemIndex = 9, total = 5))
    }

    @Test
    fun `un indice negativo se acota al primer parrafo`() {
        assertEquals(0, indiceDelPrimerParrafoVisible(firstVisibleItemIndex = -1, total = 5))
    }
}
