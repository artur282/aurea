package com.artur282.audilibros.core.text

import kotlin.test.Test
import kotlin.test.assertEquals

/**
 * Tests del diccionario de pronunciación: aplica las sustituciones en orden
 * sobre el texto que le llega, ya normalizado.
 */
class PronunciationDictionaryTest {

    @Test
    fun `aplica las sustituciones`() {
        val dictionary = PronunciationDictionary(listOf(Regex("Fulgrim") to "Fúlgrim"))
        assertEquals("Fúlgrim y Fúlgrim", dictionary.apply("Fulgrim y Fulgrim"))
    }

    @Test
    fun `aplica las sustituciones en el orden dado`() {
        val dictionary = PronunciationDictionary(
            listOf(Regex("a") to "b", Regex("b") to "c"),
        )
        assertEquals("c", dictionary.apply("a"))
    }

    @Test
    fun `el diccionario vacio no cambia el texto`() {
        assertEquals("Fulgrim", PronunciationDictionary.EMPTY.apply("Fulgrim"))
    }

    @Test
    fun `no interpreta el dolar del reemplazo como referencia de grupo`() {
        val dictionary = PronunciationDictionary(listOf(Regex("X") to "\$5"))
        assertEquals("cuesta \$5", dictionary.apply("cuesta X"))
    }
}
