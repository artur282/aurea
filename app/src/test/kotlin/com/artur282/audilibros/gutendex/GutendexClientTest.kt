package com.artur282.audilibros.gutendex

import com.artur282.audilibros.red.DescargadorHttp
import com.artur282.audilibros.red.ErrorHttp
import com.artur282.audilibros.red.RespuestaDeDescarga
import java.io.File
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Contrato de [ClienteGutendexHttp] con un `DescargadorHttp` falso: URLs
 * exactas (búsqueda, idioma, tema, orden y página), acentos codificados,
 * seguimiento del `next` del catálogo y caché en memoria.
 */
class GutendexClientTest {

    @Test
    fun `la busqueda usa la url exacta con search idioma y orden popular`() = runTest {
        val url = "https://gutendex.com/books/?search=quijote&languages=es&sort=popular"
        val http = FakeDescargador(textos = mapOf(url to PAGINA))
        val cliente = cliente(http)

        val pagina = cliente.buscar(ConsultaGutendex(texto = "quijote"))

        assertEquals(1, pagina.libros.size)
        assertEquals("Don Quijote de la Mancha", pagina.libros.first().titulo)
        assertEquals(listOf(url), http.peticiones)
    }

    @Test
    fun `los acentos y espacios del termino viajan codificados`() = runTest {
        val url = "https://gutendex.com/books/" +
            "?search=la%20m%C3%A1quina%20del%20tiempo&languages=es&sort=popular"
        val http = FakeDescargador(textos = mapOf(url to PAGINA))
        val cliente = cliente(http)

        cliente.buscar(ConsultaGutendex(texto = "la máquina del tiempo"))

        assertEquals(listOf(url), http.peticiones)
    }

    @Test
    fun `el tema y el orden cambian la url y todos quita languages`() = runTest {
        val url = "https://gutendex.com/books/?topic=novela%20policiaca&sort=random"
        val http = FakeDescargador(textos = mapOf(url to PAGINA))
        val cliente = cliente(http)

        cliente.buscar(
            ConsultaGutendex(
                idioma = null,
                tema = "novela policiaca",
                orden = OrdenGutendex.ALEATORIO,
            ),
        )

        assertEquals(listOf(url), http.peticiones)
    }

    @Test
    fun `la pagina se anade solo a partir de la segunda`() = runTest {
        val pagina1 = "https://gutendex.com/books/?search=quijote&languages=es&sort=popular"
        val pagina3 = "$pagina1&page=3"
        val http = FakeDescargador(textos = mapOf(pagina3 to PAGINA))
        val cliente = cliente(http)

        cliente.buscar(ConsultaGutendex(texto = "quijote"), pagina = 3)

        assertEquals(listOf(pagina3), http.peticiones)
    }

    @Test
    fun `siguiente pide exactamente la url next del catalogo`() = runTest {
        val siguiente = "https://gutendex.com/books/?languages=es&page=2"
        val http = FakeDescargador(textos = mapOf(siguiente to PAGINA_SIN_NEXT))
        val cliente = cliente(http)

        val pagina = cliente.siguiente(siguiente)

        assertEquals(listOf(siguiente), http.peticiones)
        assertNull(pagina.siguiente)
    }

    @Test
    fun `la busqueda repetida sale de la cache sin tocar la red`() = runTest {
        val url = "https://gutendex.com/books/?search=quijote&languages=es&sort=popular"
        val http = FakeDescargador(textos = mapOf(url to PAGINA))
        val cliente = cliente(http)

        cliente.buscar(ConsultaGutendex(texto = "quijote"))
        cliente.buscar(ConsultaGutendex(texto = "quijote"))

        assertEquals(1, http.peticiones.size)
    }

    @Test
    fun `un error http se propaga con su codigo`() = runTest {
        val url = "https://gutendex.com/books/?search=caido&languages=es&sort=popular"
        val http = FakeDescargador(errores = mapOf(url to 503))
        val cliente = cliente(http)

        val error = runCatching {
            cliente.buscar(ConsultaGutendex(texto = "caido"))
        }.exceptionOrNull()

        assertTrue(error is ErrorHttp)
        assertEquals(503, (error as ErrorHttp).codigo)
    }

    private fun cliente(http: DescargadorHttp) = ClienteGutendexHttp(
        http = http,
        ritmo = com.artur282.audilibros.red.RitmoDePeticiones(intervaloMs = 0),
    )

    private class FakeDescargador(
        val textos: Map<String, String> = emptyMap(),
        val errores: Map<String, Int> = emptyMap(),
    ) : DescargadorHttp {

        val peticiones = mutableListOf<String>()

        override suspend fun descargar(
            url: String,
            destino: File,
            onProgress: (Long, Long) -> Unit,
        ): RespuestaDeDescarga = error("El cliente de Gutendex no descarga EPUB")

        override suspend fun getTexto(url: String): String {
            peticiones += url
            errores[url]?.let { throw ErrorHttp(it, url) }
            return textos[url] ?: throw AssertionError("URL no preparada: $url")
        }
    }

    private companion object {
        const val PAGINA = """
            {
              "count": 4,
              "next": "https://gutendex.com/books/?languages=es&page=2",
              "previous": null,
              "results": [
                {
                  "id": 2000,
                  "title": "Don Quijote de la Mancha",
                  "authors": [{"name": "Miguel de Cervantes Saavedra"}],
                  "subjects": ["Novela"],
                  "languages": ["es"],
                  "formats": {
                    "application/epub+zip": "https://www.gutenberg.org/ebooks/2000.epub3.images"
                  },
                  "download_count": 45678
                }
              ]
            }
        """

        const val PAGINA_SIN_NEXT = """
            {
              "count": 1,
              "next": null,
              "previous": "https://gutendex.com/books/?languages=es",
              "results": []
            }
        """
    }
}
