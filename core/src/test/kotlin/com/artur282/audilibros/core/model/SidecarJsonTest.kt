package com.artur282.audilibros.core.model

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

/**
 * Tests del parser del sidecar (ARQUITECTURA.md §9).
 *
 * El contrato es [ChapterSidecar.toJson]; aquí se verifica que la vuelta
 * devuelve exactamente los mismos valores y que un JSON corrupto no se
 * traga en silencio: siempre sale [SidecarFormatException] con contexto.
 */
class SidecarJsonTest {

    @Test
    fun `ida y vuelta conserva todos los valores`() {
        val original = ChapterSidecar(
            chapter = 12,
            durationMs = 1_234_567,
            voice = "es_ES-davefx-medium \"voz\"",
            utterances = listOf(
                SidecarUtterance(
                    index = 0,
                    paragraphIndex = 0,
                    startMs = 0,
                    endMs = 2140,
                    text = "Comillas \"dobles\", barra \\ y salto\ncon acentos: ñ, á, ü.",
                    charStart = 0,
                    charEnd = 54,
                ),
                SidecarUtterance(
                    index = 1,
                    paragraphIndex = 0,
                    startMs = 2140,
                    endMs = 5310,
                    text = "Control \u0001 y fin \u001F, emoji 😀.",
                    charStart = 55,
                    charEnd = 84,
                ),
                SidecarUtterance(
                    index = 2,
                    paragraphIndex = 1,
                    startMs = 5310,
                    endMs = 7800,
                    text = "Tabulador\ty retorno\r.",
                    charStart = 86,
                    charEnd = 104,
                ),
            ),
        )

        assertEquals(original, SidecarJson.parse(original.toJson()))
    }

    @Test
    fun `ida y vuelta con lista vacia y cadenas vacias`() {
        val original = ChapterSidecar(
            chapter = 0,
            durationMs = 0,
            voice = "",
            utterances = emptyList(),
        )

        assertEquals(original, SidecarJson.parse(original.toJson()))
    }

    @Test
    fun `tolera claves en cualquier orden y espacios`() {
        val json = """
            {
              "voice" : "voz",
              "utterances" : [ {
                  "charEnd": 14,
                  "text": "Primera frase.",
                  "i": 0,
                  "endMs": 1200,
                  "para": 0,
                  "startMs": 0,
                  "charStart": 0
                } ],
              "durationMs" : 1200,
              "chapter" : 7
            }
        """.trimIndent()

        val esperado = ChapterSidecar(
            chapter = 7,
            durationMs = 1200,
            voice = "voz",
            utterances = listOf(
                SidecarUtterance(
                    index = 0,
                    paragraphIndex = 0,
                    startMs = 0,
                    endMs = 1200,
                    text = "Primera frase.",
                    charStart = 0,
                    charEnd = 14,
                ),
            ),
        )

        assertEquals(esperado, SidecarJson.parse(json))
    }

    @Test
    fun `ignora campos desconocidos a cualquier profundidad`() {
        val json = """
            {
              "generator": "audilibros",
              "chapter": 1,
              "durationMs": 1200,
              "meta": { "cualquiera": [1, 2.5, true, null, { "x": "y" }] },
              "voice": "v",
              "utterances": [
                {
                  "i": 0, "para": 0, "startMs": 0, "endMs": 1200,
                  "text": "Frase.", "charStart": 0, "charEnd": 6,
                  "confidence": 0.93, "extra": []
                }
              ],
              "otro": null
            }
        """.trimIndent()

        assertEquals("Frase.", SidecarJson.parse(json).utterances.single().text)
    }

    @Test
    fun `deshace escapes cortos y unicode`() {
        val json = """{"chapter":1,"durationMs":10,"voice":"v","utterances":[""" +
            """{"i":0,"para":0,"startMs":0,"endMs":10,"text":"A\u00e1 \uD83D\uDE00 \/ \\ \" \b\f\n\r\t",""" +
            """"charStart":0,"charEnd":20}]}"""
        val esperado = "A\u00E1 \uD83D\uDE00 / \\ \" \b\u000C\n\r\t"

        assertEquals(esperado, SidecarJson.parse(json).utterances.single().text)
    }

    @Test
    fun `acepta un bom de utf-8 al principio`() {
        val json = "\uFEFF" + """{"chapter":1,"durationMs":10,"voice":"v","utterances":[]}"""

        assertEquals(1, SidecarJson.parse(json).chapter)
    }

    @Test
    fun `json sintacticamente corrupto lanza SidecarFormatException con contexto`() {
        val corruptos = listOf(
            "",
            "   ",
            "{",
            """{"chapter":1,"durationMs":1,"voice":"v","utterances":[]} sobra""",
            """{"chapter":1,"durationMs":1,"voice":"v","utterances":[],}""",
            """{"chapter":1,"durationMs":1,"voice":"v" "utterances":[]}""",
            """{"chapter":1,"durationMs":1,"voice":"sin cerrar,"utterances":[]}""",
            """{"chapter":1,"durationMs":1,"voice":"\x","utterances":[]}""",
            """{"chapter":1,"durationMs":1,"voice":"v\u00G1","utterances":[]}""",
            "{\"chapter\":1,\"durationMs\":1,\"voice\":\"control\u0001\",\"utterances\":[]}",
            """{"chapter":1,"durationMs":1,"voice":"v","utterances":[{"i":0,"para":0,"startMs":0,"endMs":1,"text":"x","charStart":0,"charEnd":1},""",
            """[{"chapter":1}]""",
        )

        corruptos.forEach(::assertCorrupt)
    }

    @Test
    fun `campo obligatorio ausente lo nombra en el error`() {
        val error = assertFailsWith<SidecarFormatException> {
            SidecarJson.parse("""{"durationMs":1,"voice":"v","utterances":[]}""")
        }

        assertTrue(error.message.orEmpty().contains("chapter"), "mensaje: ${error.message}")
    }

    @Test
    fun `campo obligatorio duplicado se rechaza`() {
        val error = assertFailsWith<SidecarFormatException> {
            SidecarJson.parse("""{"chapter":1,"chapter":2,"durationMs":1,"voice":"v","utterances":[]}""")
        }

        assertTrue(error.message.orEmpty().contains("chapter"), "mensaje: ${error.message}")
    }

    @Test
    fun `tipo equivocado se rechaza`() {
        assertCorrupt("""{"chapter":"1","durationMs":1,"voice":"v","utterances":[]}""")
        assertCorrupt("""{"chapter":1,"durationMs":1,"voice":"v","utterances":{}}""")
        assertCorrupt("""{"chapter":1,"durationMs":1,"voice":"v","utterances":[42]}""")
    }

    @Test
    fun `numero no entero o fuera de rango se rechaza`() {
        assertCorrupt("""{"chapter":3.5,"durationMs":1,"voice":"v","utterances":[]}""")
        assertCorrupt("""{"chapter":01,"durationMs":1,"voice":"v","utterances":[]}""")
        assertCorrupt("""{"chapter":3000000000,"durationMs":1,"voice":"v","utterances":[]}""")
        assertCorrupt("""{"chapter":1,"durationMs":99999999999999999999,"voice":"v","utterances":[]}""")
    }

    @Test
    fun `utterance incompleta lo nombra en el error`() {
        val error = assertFailsWith<SidecarFormatException> {
            SidecarJson.parse(
                """{"chapter":1,"durationMs":1,"voice":"v","utterances":[""" +
                    """{"i":0,"para":0,"startMs":0,"endMs":1,"charStart":0,"charEnd":1}]}""",
            )
        }

        assertTrue(error.message.orEmpty().contains("text"), "mensaje: ${error.message}")
    }

    private fun assertCorrupt(json: String) {
        val error = assertFailsWith<SidecarFormatException>("debería rechazar: $json") {
            SidecarJson.parse(json)
        }
        assertTrue(error.message.orEmpty().isNotBlank(), "sin contexto: $json")
    }
}
