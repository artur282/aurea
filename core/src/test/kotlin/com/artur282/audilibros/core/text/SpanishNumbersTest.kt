package com.artur282.audilibros.core.text

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

/**
 * Tests directos del helper de números: cardenales, apócope, millares y
 * millones en castellano.
 */
class SpanishNumbersTest {

    @Test
    fun `convierte unidades y decenas`() {
        assertEquals("cero", SpanishNumbers.toWords(0))
        assertEquals("siete", SpanishNumbers.toWords(7))
        assertEquals("diez", SpanishNumbers.toWords(10))
        assertEquals("dieciséis", SpanishNumbers.toWords(16))
        assertEquals("veinte", SpanishNumbers.toWords(20))
        assertEquals("veintiuno", SpanishNumbers.toWords(21))
        assertEquals("veintidós", SpanishNumbers.toWords(22))
        assertEquals("veintinueve", SpanishNumbers.toWords(29))
        assertEquals("treinta y uno", SpanishNumbers.toWords(31))
        assertEquals("noventa y nueve", SpanishNumbers.toWords(99))
    }

    @Test
    fun `convierte centenas`() {
        assertEquals("cien", SpanishNumbers.toWords(100))
        assertEquals("ciento uno", SpanishNumbers.toWords(101))
        assertEquals("doscientos", SpanishNumbers.toWords(200))
        assertEquals("quinientos", SpanishNumbers.toWords(500))
        assertEquals("novecientos noventa y nueve", SpanishNumbers.toWords(999))
    }

    @Test
    fun `convierte millares con apocope`() {
        assertEquals("mil", SpanishNumbers.toWords(1_000))
        assertEquals("dos mil", SpanishNumbers.toWords(2_000))
        assertEquals("veintiún mil", SpanishNumbers.toWords(21_000))
        assertEquals("ciento un mil", SpanishNumbers.toWords(101_000))
        assertEquals("cien mil", SpanishNumbers.toWords(100_000))
    }

    @Test
    fun `convierte millones`() {
        assertEquals("un millón", SpanishNumbers.toWords(1_000_000))
        assertEquals("dos millones", SpanishNumbers.toWords(2_000_000))
        assertEquals("veintiún millones", SpanishNumbers.toWords(21_000_000))
        assertEquals(
            "un millón ciento cincuenta mil",
            SpanishNumbers.toWords(1_150_000),
        )
    }

    @Test
    fun `fuera de rango devuelve null`() {
        assertNull(SpanishNumbers.toWords(-1))
        assertNull(SpanishNumbers.toWords(1_000_000_000))
    }
}
