package com.artur282.audilibros.core.model

import kotlin.test.Test
import kotlin.test.assertEquals

/**
 * Tests del escritor del sidecar (ARQUITECTURA.md §9).
 *
 * Se compara el JSON completo carácter a carácter porque el formato es un
 * contrato entre la conversión (`:tts`) y el read-along (fase 4): orden de
 * campos, enteros sin decimales, UTF-8 tal cual y escapado JSON correcto.
 */
class ChapterSidecarTest {

    @Test
    fun `escribe el json exacto del esquema con orden de campos`() {
        val sidecar = ChapterSidecar(
            chapter = 3,
            durationMs = 623145,
            voice = "es_ES-davefx-medium",
            utterances = listOf(
                SidecarUtterance(
                    index = 0,
                    paragraphIndex = 0,
                    startMs = 0,
                    endMs = 2140,
                    text = "La nave salió del warp en silencio.",
                    charStart = 0,
                    charEnd = 35,
                ),
                SidecarUtterance(
                    index = 1,
                    paragraphIndex = 1,
                    startMs = 2140,
                    endMs = 5310,
                    text = "Nadie dijo una palabra.",
                    charStart = 40,
                    charEnd = 63,
                ),
            ),
        )

        val esperado = """
            {
              "chapter": 3,
              "durationMs": 623145,
              "voice": "es_ES-davefx-medium",
              "utterances": [
                {
                  "i": 0,
                  "para": 0,
                  "startMs": 0,
                  "endMs": 2140,
                  "text": "La nave salió del warp en silencio.",
                  "charStart": 0,
                  "charEnd": 35
                },
                {
                  "i": 1,
                  "para": 1,
                  "startMs": 2140,
                  "endMs": 5310,
                  "text": "Nadie dijo una palabra.",
                  "charStart": 40,
                  "charEnd": 63
                }
              ]
            }
        """.trimIndent()

        assertEquals(esperado, sidecar.toJson())
    }

    @Test
    fun `escapa comillas barras y caracteres de control`() {
        val texto = "Comillas \"dobles\" y \\ barra, tabulador:\t, salto:\n, " +
            "retorno:\r, retroceso:\b, avance:\u000C, control:\u0001 y \u001F."
        val sidecar = ChapterSidecar(
            chapter = 0,
            durationMs = 20,
            voice = "voz \"con\" comillas",
            utterances = listOf(
                SidecarUtterance(
                    index = 0,
                    paragraphIndex = 0,
                    startMs = 10,
                    endMs = 20,
                    text = texto,
                    charStart = 1,
                    charEnd = 2,
                ),
            ),
        )

        val esperado = """
            {
              "chapter": 0,
              "durationMs": 20,
              "voice": "voz \"con\" comillas",
              "utterances": [
                {
                  "i": 0,
                  "para": 0,
                  "startMs": 10,
                  "endMs": 20,
                  "text": "Comillas \"dobles\" y \\ barra, tabulador:\t, salto:\n, retorno:\r, retroceso:\b, avance:\f, control:\u0001 y \u001F.",
                  "charStart": 1,
                  "charEnd": 2
                }
              ]
            }
        """.trimIndent()

        assertEquals(esperado, sidecar.toJson())
    }

    @Test
    fun `sin utterances escribe una lista vacia`() {
        val sidecar = ChapterSidecar(
            chapter = 0,
            durationMs = 0,
            voice = "v",
            utterances = emptyList(),
        )

        val esperado = """
            {
              "chapter": 0,
              "durationMs": 0,
              "voice": "v",
              "utterances": []
            }
        """.trimIndent()

        assertEquals(esperado, sidecar.toJson())
    }
}
