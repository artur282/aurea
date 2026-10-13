package com.artur282.audilibros.core.text

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * Contrato del códec JSON del diccionario: ida y vuelta con acentos, comillas,
 * backslashes y caracteres de control; errores de formato con contexto; y
 * validación de la regex de cada regla con el patrón ofensor en el mensaje.
 */
class PronunciationDictionaryJsonTest {

    @Test
    fun `ida y vuelta conserva acentos comillas backslashes y controles`() {
        val rules = listOf(
            PronunciationRule("Fulgrim", "Fúlgrim"),
            PronunciationRule("dijo \"hola\"", "dijo «hola»"),
            PronunciationRule("""C:\\ruta\.""", "ruta\nnueva\ttabulada"),
            PronunciationRule("control\u0001", "fin\u007F"),
        )

        assertEquals(
            rules,
            PronunciationDictionaryJson.parse(PronunciationDictionaryJson.toJson(rules)),
        )
    }

    @Test
    fun `parse acepta el json plano que escribe la ui`() {
        val json = """[{"pattern":"Fulgrim","replacement":"Fúlgrim"}]"""

        assertEquals(
            listOf(PronunciationRule("Fulgrim", "Fúlgrim")),
            PronunciationDictionaryJson.parse(json),
        )
    }

    @Test
    fun `parse acepta espacios y saltos entre campos`() {
        val json = """
            [
              { "pattern": "a", "replacement": "b" },
              { "pattern": "c", "replacement": "d" }
            ]
        """.trimIndent()

        assertEquals(
            listOf(PronunciationRule("a", "b"), PronunciationRule("c", "d")),
            PronunciationDictionaryJson.parse(json),
        )
    }

    @Test
    fun `parse de un array vacio devuelve la lista vacia`() {
        assertEquals(emptyList(), PronunciationDictionaryJson.parse("[]"))
        assertEquals(emptyList(), PronunciationDictionaryJson.parse("[ ]"))
    }

    @Test
    fun `los campos desconocidos se ignoran`() {
        val json = """[{"pattern":"Fulgrim","replacement":"Fúlgrim","nota":"ignorada"}]"""

        assertEquals(
            listOf(PronunciationRule("Fulgrim", "Fúlgrim")),
            PronunciationDictionaryJson.parse(json),
        )
    }

    @Test
    fun `un json corrupto falla con contexto`() {
        val error = assertFailsWith<PronunciationDictionaryFormatException> {
            PronunciationDictionaryJson.parse("""[{"pattern":]""")
        }

        assertTrue(
            error.message!!.contains("línea"),
            "El error debe decir dónde falló: ${error.message}",
        )
    }

    @Test
    fun `un texto que no es un array falla`() {
        assertFailsWith<PronunciationDictionaryFormatException> {
            PronunciationDictionaryJson.parse("""{"pattern":"a","replacement":"b"}""")
        }
    }

    @Test
    fun `un objeto sin replacement falla nombrando el campo`() {
        val error = assertFailsWith<PronunciationDictionaryFormatException> {
            PronunciationDictionaryJson.parse("""[{"pattern":"a"}]""")
        }

        assertTrue(
            error.message!!.contains("replacement"),
            "El error debe nombrar el campo ausente: ${error.message}",
        )
    }

    @Test
    fun `una regex invalida nombra el patron ofensor`() {
        val error = assertFailsWith<PronunciationDictionaryFormatException> {
            PronunciationDictionaryJson.parse("""[{"pattern":"(","replacement":"x"}]""")
        }

        assertTrue(
            error.message!!.contains("("),
            "El error debe nombrar el patrón ofensor: ${error.message}",
        )
    }

    @Test
    fun `un patron vacio se rechaza`() {
        assertFailsWith<PronunciationDictionaryFormatException> {
            PronunciationDictionaryJson.parse("""[{"pattern":"","replacement":"x"}]""")
        }
    }

    @Test
    fun `patternError devuelve null para una regex valida`() {
        assertNull(PronunciationDictionaryJson.patternError("Fulgrim"))
    }

    @Test
    fun `patternError explica el patron vacio y la regex invalida`() {
        val vacio = PronunciationDictionaryJson.patternError("   ")
        val invalido = PronunciationDictionaryJson.patternError("(")

        assertTrue(!vacio.isNullOrBlank(), "El patrón vacío debe tener mensaje: $vacio")
        assertTrue(
            invalido!!.contains("("),
            "El error debe incluir el patrón: $invalido",
        )
    }

    @Test
    fun `of convierte las reglas en un diccionario aplicable`() {
        val dictionary = PronunciationDictionary.of(
            listOf(PronunciationRule("Fulgrim", "Fúlgrim")),
        )

        assertEquals("Fúlgrim", dictionary.apply("Fulgrim"))
    }
}
