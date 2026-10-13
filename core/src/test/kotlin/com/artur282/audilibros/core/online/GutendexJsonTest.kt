package com.artur282.audilibros.core.online

import com.artur282.audilibros.core.json.JsonFormatException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Contrato de [GutendexJson] con una respuesta real mínima de
 * `https://gutendex.com/books/?languages=es` (recorte del «Don Quijote», id
 * 2000) más un resultado sin EPUB, otro sin `id` y los casos de `next`.
 */
class GutendexJsonTest {

    @Test
    fun `extrae los resultados utiles de la pagina real`() {
        val pagina = GutendexJson.pagina(RESPUESTA_REAL)

        assertEquals(3, pagina.libros.size)
        val quijote = pagina.libros.first()
        assertEquals(2000L, quijote.id)
        assertEquals("Don Quijote de la Mancha", quijote.titulo)
        assertEquals(listOf("Miguel de Cervantes Saavedra"), quijote.autores)
        assertEquals(
            listOf("Novela", "Aventuras", "España -- Siglo XVII"),
            quijote.temas,
        )
        assertEquals(listOf("es"), quijote.idiomas)
        assertEquals(45678, quijote.descargas)
        assertEquals(
            "https://www.gutenberg.org/ebooks/2000.epub3.images",
            quijote.epubUrl,
        )
        assertEquals(
            "https://www.gutenberg.org/ebooks/2000.html.images",
            quijote.htmlUrl,
        )
        assertEquals(
            "https://www.gutenberg.org/ebooks/2000.txt.utf-8",
            quijote.txtUrl,
        )
    }

    @Test
    fun `solo conserva los primeros temas`() {
        val pagina = GutendexJson.pagina(RESPUESTA_REAL)

        assertEquals(GutendexJson.TEMAS_MAXIMOS, pagina.libros.first().temas.size)
    }

    @Test
    fun `un libro sin epub queda sin epub y con html y texto`() {
        val pagina = GutendexJson.pagina(RESPUESTA_REAL)

        val sinEpub = pagina.libros[1]
        assertNull(sinEpub.epubUrl)
        assertEquals("https://www.gutenberg.org/files/1524/1524-h/1524-h.htm", sinEpub.htmlUrl)
        assertEquals("https://www.gutenberg.org/files/1524/1524-0.txt", sinEpub.txtUrl)
        assertNull(sinEpub.descargas)
        assertEquals(listOf("William Shakespeare"), sinEpub.autores)
    }

    @Test
    fun `los acentos viajan enteros y los campos ausentes quedan vacios`() {
        val pagina = GutendexJson.pagina(RESPUESTA_REAL)

        val sinEpub = pagina.libros[1]
        assertEquals("Hamlet, príncipe de Dinamarca", sinEpub.titulo)
        assertEquals(listOf("Teatro", "Tragedias"), sinEpub.temas)
    }

    @Test
    fun `next nulo se traduce a null y la URL de la siguiente se conserva`() {
        val sinSiguiente = GutendexJson.pagina(RESPUESTA_REAL)
        assertNull(sinSiguiente.siguiente)

        val conSiguiente = GutendexJson.pagina(RESPUESTA_CON_NEXT)
        assertEquals(
            "https://gutendex.com/books/?languages=es&page=2",
            conSiguiente.siguiente,
        )
    }

    @Test
    fun `los resultados sin id o sin titulo se descartan`() {
        val pagina = GutendexJson.pagina(RESPUESTA_REAL)

        assertTrue(pagina.libros.none { it.titulo == "Sin id" })
        assertTrue(pagina.libros.none { it.titulo.isBlank() })
    }

    @Test
    fun `una respuesta sin results devuelve una pagina vacia`() {
        val pagina = GutendexJson.pagina("""{"count": 0, "next": null, "results": []}""")

        assertEquals(emptyList<LibroGutendex>(), pagina.libros)
        assertNull(pagina.siguiente)
    }

    @Test
    fun `una raiz que no es objeto falla con contexto`() {
        val error = runCatching { GutendexJson.pagina("[1, 2]") }.exceptionOrNull()

        assertTrue(error is JsonFormatException)
        assertTrue(error!!.message.orEmpty().contains("objeto JSON"))
    }

    private companion object {
        /**
         * Recorte fiel de `?languages=es&search=quijote` (capturado el
         * 2026-09-13), con un resultado sin EPUB y otro sin `id` añadidos para
         * cubrir ambos descartes, y un cuarto tema para probar el recorte.
         */
        val RESPUESTA_REAL = """
            {
              "count": 4,
              "next": null,
              "previous": null,
              "results": [
                {
                  "id": 2000,
                  "title": "Don Quijote de la Mancha",
                  "authors": [
                    {"name": "Miguel de Cervantes Saavedra", "birth_year": 1547, "death_year": 1616}
                  ],
                  "translators": [],
                  "subjects": [
                    "Novela",
                    "Aventuras",
                    "España -- Siglo XVII",
                    "Caballeros y caballería -- Novela"
                  ],
                  "bookshelves": ["Best Books Ever Listings"],
                  "languages": ["es"],
                  "copyright": false,
                  "media_type": "Text",
                  "formats": {
                    "text/html": "https://www.gutenberg.org/ebooks/2000.html.images",
                    "application/epub+zip": "https://www.gutenberg.org/ebooks/2000.epub3.images",
                    "text/plain; charset=utf-8": "https://www.gutenberg.org/ebooks/2000.txt.utf-8"
                  },
                  "download_count": 45678
                },
                {
                  "id": 1524,
                  "title": "Hamlet, pr\u00edncipe de Dinamarca",
                  "authors": [{"name": "William Shakespeare", "birth_year": 1564, "death_year": 1616}],
                  "subjects": ["Teatro", "Tragedias"],
                  "languages": ["es"],
                  "copyright": false,
                  "media_type": "Text",
                  "formats": {
                    "text/html": "https://www.gutenberg.org/files/1524/1524-h/1524-h.htm",
                    "text/plain; charset=utf-8": "https://www.gutenberg.org/files/1524/1524-0.txt"
                  }
                },
                {"title": "Sin id", "authors": []},
                {
                  "id": 99999,
                  "title": "Sin formatos",
                  "authors": [],
                  "subjects": [],
                  "languages": ["es"],
                  "formats": {}
                }
              ]
            }
        """.trimIndent()

        const val RESPUESTA_CON_NEXT = """
            {
              "count": 40,
              "next": "https://gutendex.com/books/?languages=es&page=2",
              "previous": null,
              "results": []
            }
        """
    }
}
