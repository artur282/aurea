package com.artur282.audilibros.core.text

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * Tests del segmentador. Este módulo no necesita Android: `./gradlew :core:test`
 * corre en el PC en segundos. Es el patrón de trabajo de la fase 1.
 */
class SentenceSegmenterTest {

    @Test
    fun `corta en los tres signos de cierre`() {
        val r = SentenceSegmenter.split("Hola. ¿Qué tal? ¡Bien!")
        assertEquals(3, r.size)
        assertEquals("Hola.", r[0])
        assertEquals("¿Qué tal?", r[1])
        assertEquals("¡Bien!", r[2])
    }

    @Test
    fun `no corta tras abreviatura de tratamiento`() {
        val r = SentenceSegmenter.split("El Sr. García llegó. Luego se fue.")
        assertEquals(2, r.size)
        assertEquals("El Sr. García llegó.", r[0])
    }

    @Test
    fun `p ej y etc no cortan cuando la frase sigue en minuscula`() {
        val r = SentenceSegmenter.split("Usa abreviaturas, p. ej. ésta, y etc. también. Fin.")
        assertEquals(2, r.size)
        assertEquals("Usa abreviaturas, p. ej. ésta, y etc. también.", r[0])
    }

    @Test
    fun `etc si cierra frase ante mayuscula`() {
        val r = SentenceSegmenter.split("Compra pan, leche, etc. Luego vuelve.")
        assertEquals(2, r.size)
        assertEquals("Compra pan, leche, etc.", r[0])
        assertEquals("Luego vuelve.", r[1])
    }

    @Test
    fun `no corta en decimales ni en millares`() {
        val r = SentenceSegmenter.split("Costaba 3.5 euros. Eran 1.000 personas.")
        assertEquals(2, r.size)
        assertEquals("Costaba 3.5 euros.", r[0])
    }

    @Test
    fun `no corta en iniciales de nombre`() {
        val r = SentenceSegmenter.split("J. R. R. Tolkien escribió. Bien.")
        assertEquals(2, r.size)
        assertEquals("J. R. R. Tolkien escribió.", r[0])
    }

    @Test
    fun `no corta si la frase sigue en minuscula`() {
        val r = SentenceSegmenter.split("Iba a ir. y no fue.")
        assertEquals(1, r.size)
    }

    @Test
    fun `respeta comillas de cierre`() {
        val r = SentenceSegmenter.split("«Vete.» —No. Adiós.")
        assertEquals(3, r.size)
        assertEquals("«Vete.»", r[0])
    }

    @Test
    fun `texto sin puntuacion final es una sola frase`() {
        val r = SentenceSegmenter.split("Texto sin punto final")
        assertEquals(1, r.size)
        assertEquals("Texto sin punto final", r[0])
    }

    @Test
    fun `texto vacio o de espacios no produce frases`() {
        assertTrue(SentenceSegmenter.split("").isEmpty())
        assertTrue(SentenceSegmenter.split("   \n\t  ").isEmpty())
    }

    @Test
    fun `nunca devuelve frases vacias`() {
        val r = SentenceSegmenter.split("Uno.   \n\n  Dos...   Tres.")
        assertTrue(r.all { it.isNotBlank() })
        assertEquals(3, r.size)
    }

    @Test
    fun `devuelve rangos sobre el texto original`() {
        val r = SentenceSegmenter.splitWithRanges("Hola. Adiós.")
        assertEquals(listOf(SentenceRange("Hola.", 0, 5), SentenceRange("Adiós.", 6, 12)), r)
    }

    @Test
    fun `los rangos ignoran espacios de los extremos`() {
        val r = SentenceSegmenter.splitWithRanges("  Uno.  Dos.")
        assertEquals(2, r.size)
        assertEquals(2, r[0].start)
        assertEquals("Uno.", r[0].text)
    }

    @Test
    fun `texto vacio o de espacios no produce rangos`() {
        assertTrue(SentenceSegmenter.splitWithRanges("").isEmpty())
        assertTrue(SentenceSegmenter.splitWithRanges("   ").isEmpty())
    }

    @Test
    fun `cada rango coincide con su frase en el texto`() {
        val text = "Hola. ¿Qué tal? ¡Bien!"
        val r = SentenceSegmenter.splitWithRanges(text)
        assertEquals(3, r.size)
        r.forEach { assertEquals(it.text, text.substring(it.start, it.end)) }
    }

    @Test
    fun `absorbe comillas tipograficas dobles de cierre`() {
        val r = SentenceSegmenter.split("Dijo “Hola.” Luego se fue.")
        assertEquals(2, r.size)
        assertEquals("Dijo “Hola.”", r[0])
    }

    @Test
    fun `absorbe comillas tipograficas simples de cierre`() {
        val r = SentenceSegmenter.split("Ella dijo ‘Ven.’ Luego se fue.")
        assertEquals(2, r.size)
        assertEquals("Ella dijo ‘Ven.’", r[0])
    }

    @Test
    fun `no corta entre signos de apertura y cierre`() {
        val r = SentenceSegmenter.split("¡Hola! ¿Qué tal?")
        assertEquals(2, r.size)
        assertEquals("¡Hola!", r[0])
        assertEquals("¿Qué tal?", r[1])
    }

    @Test
    fun `respeta comillas angulares antes de mayuscula`() {
        val r = SentenceSegmenter.split("Dijo: «Ven.» Luego se fue.")
        assertEquals(2, r.size)
        assertEquals("Dijo: «Ven.»", r[0])
        assertEquals("Luego se fue.", r[1])
    }

    @Test
    fun `los numeros romanos no se confunden con iniciales`() {
        val r = SentenceSegmenter.split("El siglo XIX. Después XX.")
        assertEquals(2, r.size)
        assertEquals("El siglo XIX.", r[0])
        assertEquals("Después XX.", r[1])
    }
}
