package com.artur282.audilibros.core.online

import com.artur282.audilibros.core.json.JsonFormatException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Contrato de [HuggingFaceTreeJson] con el árbol recursivo real de
 * `csukuangfj/vits-piper-es_ES-carlfm-x_low` (399 entradas capturadas el
 * 2026-09-13): el `onnx` es LFS con `lfs.oid`, `tokens.txt` no es LFS,
 * `espeak-ng-data/` viene incluido y los directorios se descartan.
 */
class HuggingFaceTreeJsonTest {

    @Test
    fun `el arbol real solo devuelve ficheros con su lfs oid`() {
        val archivos = HuggingFaceTreeJson.archivos(recurso("/hf-tree-carlfm.json"))

        assertEquals(362, archivos.size)
        assertTrue(archivos.none { it.ruta.endsWith("/") })

        val modelo = archivos.single { it.ruta.endsWith(".onnx") }
        assertEquals("es_ES-carlfm-x_low.onnx", modelo.ruta)
        assertEquals(28_130_919L, modelo.sizeBytes)
        assertEquals(
            "8a68b21d6133886129f057d0c568d342db4890113495f84d2e25bbcb7b1a37ce",
            modelo.sha256,
        )

        val tokens = archivos.single { it.ruta == "tokens.txt" }
        assertEquals(763L, tokens.sizeBytes)
        assertNull(tokens.sha256)
    }

    @Test
    fun `el arbol real incluye espeak-ng-data y descarta directorios`() {
        val archivos = HuggingFaceTreeJson.archivos(recurso("/hf-tree-carlfm.json"))

        assertTrue(archivos.any { it.ruta.startsWith("espeak-ng-data/lang/") })
        assertTrue(archivos.none { it.ruta == "espeak-ng-data" })
        assertTrue(archivos.all { it.sha256 == null || it.sha256!!.length == 64 })
    }

    @Test
    fun `un oid que no es sha256 no se toma como checksum`() {
        val json = """
            [
              {"type":"file","path":"a.bin","size":3,"lfs":{"oid":"no-es-un-sha"}},
              {"type":"file","path":"b.bin","size":4,"lfs":{"oid":"ABC"}},
              {"type":"directory","path":"carpeta","size":0,"oid":"deadbeef"}
            ]
        """.trimIndent()

        val archivos = HuggingFaceTreeJson.archivos(json)

        assertEquals(listOf("a.bin", "b.bin"), archivos.map { it.ruta })
        assertTrue(archivos.all { it.sha256 == null })
    }

    @Test
    fun `los ficheros sin tamano o sin ruta se descartan`() {
        val json = """
            [
              {"type":"file","path":"","size":3},
              {"type":"file","path":"sin-tamano"},
              {"type":"file","path":"tamano-texto","size":"7","oid":"x"},
              {"type":"file","size":3}
            ]
        """.trimIndent()

        val archivos = HuggingFaceTreeJson.archivos(json)

        assertEquals(listOf("tamano-texto"), archivos.map { it.ruta })
        assertEquals(7L, archivos.single().sizeBytes)
    }

    @Test
    fun `una raiz que no es lista falla con contexto`() {
        val error = runCatching { HuggingFaceTreeJson.archivos("""{"error":"not found"}""") }
            .exceptionOrNull()

        assertTrue(error is JsonFormatException)
        assertTrue(error!!.message.orEmpty().contains("lista JSON"))
    }

    private fun recurso(nombre: String): String =
        checkNotNull(javaClass.getResourceAsStream(nombre)) { "Falta el recurso $nombre" }
            .bufferedReader(Charsets.UTF_8)
            .use { it.readText() }
}
