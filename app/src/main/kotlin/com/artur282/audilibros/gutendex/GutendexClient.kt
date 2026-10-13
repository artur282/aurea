package com.artur282.audilibros.gutendex

import com.artur282.audilibros.core.online.GutendexJson
import com.artur282.audilibros.core.online.PaginaGutendex
import com.artur282.audilibros.red.DescargadorHttp
import com.artur282.audilibros.red.RitmoDePeticiones
import java.net.URLEncoder
import java.util.concurrent.ConcurrentHashMap

/** Orden de resultados de Gutendex; [parametro] es el valor de `sort=`. */
enum class OrdenGutendex(val parametro: String) {
    POPULAR("popular"),
    TITULO_ASCENDENTE("ascending"),
    TITULO_DESCENDENTE("descending"),
    ALEATORIO("random"),
}

/** Filtros de una búsqueda: texto, idioma, tema y orden. */
data class ConsultaGutendex(
    val texto: String = "",
    val idioma: String? = ESPANOL,
    val tema: String = "",
    val orden: OrdenGutendex = OrdenGutendex.POPULAR,
) {
    companion object {
        /** Idioma por defecto de la pantalla (Gutendex usa códigos ISO 639-1). */
        const val ESPANOL = "es"
    }
}

/**
 * Puerta de red de Gutendex: búsqueda paginada. En JVM los tests la sustituyen
 * por dobles; en producción la implementa [ClienteGutendexHttp]. [siguiente]
 * sigue la URL `next` que devuelve el propio catálogo, sin recomponerla.
 */
interface ClienteGutendex {

    /** Primera página (o la que se pida) de resultados de [consulta]. */
    suspend fun buscar(consulta: ConsultaGutendex, pagina: Int = 1): PaginaGutendex

    /** Página apuntada por el `next` de una respuesta anterior. */
    suspend fun siguiente(url: String): PaginaGutendex
}

/**
 * [ClienteGutendex] sobre el [DescargadorHttp]: construye las URLs exactas de
 * `https://gutendex.com/books/`, impone el ritmo con [RitmoDePeticiones] y
 * cachea en memoria las páginas (las consultas repetidas al teclear no repiten
 * red).
 *
 * La descarga del EPUB no pasa por aquí: Gutendex ya da la URL directa en
 * `formats` y la baja [com.artur282.audilibros.descargas.BookDownloader].
 */
class ClienteGutendexHttp(
    private val http: DescargadorHttp,
    private val ritmo: RitmoDePeticiones = RitmoDePeticiones(),
    private val base: String = BASE_POR_DEFECTO,
) : ClienteGutendex {

    private val cachePaginas = ConcurrentHashMap<String, PaginaGutendex>()

    override suspend fun buscar(consulta: ConsultaGutendex, pagina: Int): PaginaGutendex =
        cargarPagina(urlDeBusqueda(consulta, pagina))

    override suspend fun siguiente(url: String): PaginaGutendex = cargarPagina(url)

    /**
     * URL exacta de la búsqueda: `search`, `languages`, `topic` y `sort` en ese
     * orden, con `page` sólo a partir de la segunda página. Los valores van
     * codificados para que los acentos y espacios viajen seguros.
     */
    internal fun urlDeBusqueda(consulta: ConsultaGutendex, pagina: Int = 1): String {
        val parametros = buildList {
            consulta.texto.trim().takeIf { it.isNotEmpty() }?.let {
                add("search=${codificar(it)}")
            }
            consulta.idioma?.takeIf { it.isNotBlank() }?.let {
                add("languages=${codificar(it)}")
            }
            consulta.tema.trim().takeIf { it.isNotEmpty() }?.let {
                add("topic=${codificar(it)}")
            }
            add("sort=${consulta.orden.parametro}")
            if (pagina > 1) add("page=$pagina")
        }
        return base + "?" + parametros.joinToString("&")
    }

    private suspend fun cargarPagina(url: String): PaginaGutendex {
        cachePaginas[url]?.let { return it }
        ritmo.esperarTurno()
        val pagina = GutendexJson.pagina(http.getTexto(url))
        cachePaginas[url] = pagina
        return pagina
    }

    private companion object {
        const val BASE_POR_DEFECTO = "https://gutendex.com/books/"

        fun codificar(valor: String): String =
            URLEncoder.encode(valor, Charsets.UTF_8.name()).replace("+", "%20")
    }
}
