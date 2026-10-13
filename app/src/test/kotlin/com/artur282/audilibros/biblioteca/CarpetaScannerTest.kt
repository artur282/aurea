package com.artur282.audilibros.biblioteca

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Contrato de [CarpetaScanner]: el filtro de extensiones (sin distinguir
 * mayúsculas y sin nombres ocultos) y el barrido recursivo de un árbol con un
 * [ListadorDeCarpeta] falso, sin ciclos por URI y saltando directorios vacíos.
 */
class CarpetaScannerTest {

    @Test
    fun `reconoce epub y pdf sin distinguir mayusculas`() {
        assertTrue(CarpetaScanner.esDocumentoDeLibro("libro.epub"))
        assertTrue(CarpetaScanner.esDocumentoDeLibro("LIBRO.EPUB"))
        assertTrue(CarpetaScanner.esDocumentoDeLibro("Manual.PdF"))
        assertTrue(CarpetaScanner.esDocumentoDeLibro("mi libro.pdf"))
    }

    @Test
    fun `rechaza otros formatos y nombres sin extension`() {
        assertFalse(CarpetaScanner.esDocumentoDeLibro("notas.txt"))
        assertFalse(CarpetaScanner.esDocumentoDeLibro("libro"))
        assertFalse(CarpetaScanner.esDocumentoDeLibro("respaldo.epub.bak"))
        assertFalse(CarpetaScanner.esDocumentoDeLibro(""))
    }

    @Test
    fun `ignora los nombres que empiezan por punto`() {
        assertFalse(CarpetaScanner.esDocumentoDeLibro(".oculto.epub"))
        assertFalse(CarpetaScanner.esDocumentoDeLibro(".PDF"))
        assertFalse(CarpetaScanner.esDocumentoDeLibro(".config.pdf"))
    }

    @Test
    fun `recorre el arbol anidado y solo devuelve documentos`() {
        val listador = listadorDe(
            "raiz" to listOf(
                entrada("carpeta", "raiz/carpeta", esDirectorio = true),
                entrada("suelto.epub", "raiz/suelto.epub"),
                entrada("notas.txt", "raiz/notas.txt"),
                entrada(".oculto.pdf", "raiz/.oculto.pdf"),
            ),
            "raiz/carpeta" to listOf(
                entrada("novela.EPUB", "raiz/carpeta/novela.EPUB"),
                entrada("manual.pdf", "raiz/carpeta/manual.pdf"),
                entrada("sub", "raiz/carpeta/sub", esDirectorio = true),
            ),
            "raiz/carpeta/sub" to listOf(
                entrada("fondo.PDF", "raiz/carpeta/sub/fondo.PDF"),
            ),
        )

        val documentos = CarpetaScanner.documentosDe("raiz", listador)

        assertEquals(
            listOf(
                "raiz/suelto.epub",
                "raiz/carpeta/novela.EPUB",
                "raiz/carpeta/manual.pdf",
                "raiz/carpeta/sub/fondo.PDF",
            ),
            documentos.map { it.ruta },
        )
        assertTrue(documentos.none { it.esDirectorio })
    }

    @Test
    fun `no se atrapa en ciclos por uri`() {
        val listador = listadorDe(
            "raiz" to listOf(
                entrada("a", "raiz/a", esDirectorio = true),
                entrada("libro.epub", "raiz/libro.epub"),
            ),
            "raiz/a" to listOf(
                entrada("vuelve-a-raiz", "raiz", esDirectorio = true),
                entrada("b", "raiz/a/b", esDirectorio = true),
            ),
            "raiz/a/b" to listOf(entrada("otra-vez-a", "raiz/a", esDirectorio = true)),
        )

        val documentos = CarpetaScanner.documentosDe("raiz", listador)

        assertEquals(listOf("raiz/libro.epub"), documentos.map { it.ruta })
    }

    @Test
    fun `un directorio vacio no aporta nada`() {
        val listador = listadorDe(
            "raiz" to listOf(entrada("vacia", "raiz/vacia", esDirectorio = true)),
            "raiz/vacia" to emptyList(),
        )

        assertTrue(CarpetaScanner.documentosDe("raiz", listador).isEmpty())
    }

    @Test
    fun `la raiz vacia no aporta nada`() {
        assertTrue(CarpetaScanner.documentosDe("raiz", listadorDe("raiz" to emptyList())).isEmpty())
    }

    private fun listadorDe(vararg arbol: Pair<String, List<EntradaDeCarpeta>>) =
        ListadorDeCarpeta { uri -> arbol.toMap()[uri].orEmpty() }

    private fun entrada(nombre: String, ruta: String, esDirectorio: Boolean = false) =
        EntradaDeCarpeta(nombre = nombre, ruta = ruta, esDirectorio = esDirectorio, uri = ruta)
}
