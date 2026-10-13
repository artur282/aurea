package com.artur282.audilibros.core.json

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Contrato de [JsonLigero]: tipos anidados, literales, escapes con
 * `\uXXXX` (incluido par suplente), BOM y errores con línea y columna.
 */
class JsonLigeroTest {

    @Test
    fun `parsea objetos y listas anidadas conservando el orden`() {
        val valor = JsonLigero.parse(
            """
            {
              "titulo": "The Time Machine",
              "ia": ["timemachineinven00welluoft", "timemachineschcl00hgwe"],
              "obra": {"key": "/works/OL52267W", "anio": 1895},
              "nada": null
            }
            """.trimIndent(),
        )

        val objeto = valor.comoObjeto()!!
        assertEquals(
            listOf("titulo", "ia", "obra", "nada"),
            objeto.campos.keys.toList(),
        )
        assertEquals("The Time Machine", objeto["titulo"].comoTexto())
        assertEquals(
            listOf("timemachineinven00welluoft", "timemachineschcl00hgwe"),
            objeto["ia"].comoListaTextos(),
        )
        assertEquals("/works/OL52267W", objeto["obra"].comoObjeto()!!["key"].comoTexto())
        assertEquals(1895, objeto["obra"].comoObjeto()!!["anio"].comoEntero())
        assertEquals(JsonValor.Nulo, objeto["nada"])
    }

    @Test
    fun `parsea numeros con signo decimal y exponente`() {
        val lista = JsonLigero.parse("[-3, 0, 1.5, 2e3, -4.25e-2]").comoLista()

        assertEquals(-3.0, (lista[0] as JsonValor.Numero).valor, 0.0)
        assertEquals(0.0, (lista[1] as JsonValor.Numero).valor, 0.0)
        assertEquals(1.5, (lista[2] as JsonValor.Numero).valor, 0.0)
        assertEquals(2000.0, (lista[3] as JsonValor.Numero).valor, 0.0)
        assertEquals(-0.0425, (lista[4] as JsonValor.Numero).valor, 1e-9)
    }

    @Test
    fun `parsea booleanos y el valor null`() {
        val lista = JsonLigero.parse("[true, false, null]").comoLista()

        assertEquals(JsonValor.Booleano(true), lista[0])
        assertEquals(JsonValor.Booleano(false), lista[1])
        assertEquals(JsonValor.Nulo, lista[2])
    }

    @Test
    fun `decodifica escapes unicode comillas y barras`() {
        val valor = JsonLigero.parse(
            """{"texto": "caf\u00e9 «\"guillemets\"» \\ \/ \nFinal \uD83D\uDE00"}""",
        ).comoObjeto()!!["texto"].comoTexto()

        assertEquals("café «\"guillemets\"» \\ / \nFinal 😀", valor)
    }

    @Test
    fun `acepta un BOM al principio`() {
        val valor = JsonLigero.parse("\uFEFF{\"ok\": true}").comoObjeto()!!

        assertEquals(JsonValor.Booleano(true), valor["ok"])
    }

    @Test
    fun `un objeto o lista vacios son validos`() {
        assertEquals(emptyMap<String, JsonValor>(), JsonLigero.parse("{}").comoObjeto()!!.campos)
        assertEquals(emptyList<JsonValor>(), JsonLigero.parse("[]").comoLista())
    }

    @Test
    fun `un JSON truncado falla con linea y columna`() {
        val error = runCatching {
            JsonLigero.parse("{\n  \"ia\": [\"uno\",\n}")
        }.exceptionOrNull()

        assertTrue(error is JsonFormatException)
        val mensaje = error!!.message.orEmpty()
        assertTrue("Debe señalar la línea: $mensaje", mensaje.contains("línea"))
        assertTrue("Debe señalar la columna: $mensaje", mensaje.contains("columna"))
    }

    @Test
    fun `el contenido sobrante tras el valor falla`() {
        val error = runCatching { JsonLigero.parse("{} {}") }.exceptionOrNull()

        assertTrue(error is JsonFormatException)
        assertTrue(error!!.message.orEmpty().contains("sobrante"))
    }

    @Test
    fun `un documento vacio falla con contexto`() {
        val error = runCatching { JsonLigero.parse("   ") }.exceptionOrNull()

        assertTrue(error is JsonFormatException)
        assertTrue(error!!.message.orEmpty().contains("se esperaba un valor"))
    }

    @Test
    fun `las claves duplicadas se quedan con la ultima`() {
        val valor = JsonLigero.parse("""{"a": 1, "a": 2}""").comoObjeto()!!

        assertEquals(2, valor["a"].comoEntero())
    }

    @Test
    fun `los accesos tolerantes no revientan con tipos equivocados`() {
        val valor = JsonLigero.parse("""{"numero": "27", "texto": 5, "bool": "true"}""")
            .comoObjeto()!!

        assertEquals(27, valor["numero"].comoEntero())
        assertNull(valor["texto"].comoTexto())
        assertEquals(true, valor["bool"].comoBooleano())
        assertNull(valor["ausente"].comoTexto())
        assertEquals(emptyList<String>(), valor["ausente"].comoListaTextos())
    }
}
