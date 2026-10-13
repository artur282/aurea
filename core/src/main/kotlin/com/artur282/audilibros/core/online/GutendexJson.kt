package com.artur282.audilibros.core.online

import com.artur282.audilibros.core.json.JsonFormatException
import com.artur282.audilibros.core.json.JsonLigero
import com.artur282.audilibros.core.json.JsonValor
import com.artur282.audilibros.core.json.comoEntero
import com.artur282.audilibros.core.json.comoLargo
import com.artur282.audilibros.core.json.comoLista
import com.artur282.audilibros.core.json.comoListaTextos
import com.artur282.audilibros.core.json.comoObjeto
import com.artur282.audilibros.core.json.comoTexto

/**
 * Un resultado de Gutendex (Project Gutenberg), con lo que necesita la pantalla
 * de búsqueda: metadatos para pintar la fila y las URLs de los formatos que
 * publica el catálogo. Sólo el EPUB se puede importar en la biblioteca; HTML y
 * texto quedan disponibles por si la UI quiere enlazarlos.
 *
 * [epubUrl] es `null` cuando el libro no ofrece EPUB: la pantalla lo pinta como
 * «sin EPUB» y no permite descargarlo.
 */
data class LibroGutendex(
    val id: Long,
    val titulo: String,
    val autores: List<String>,
    val temas: List<String>,
    val idiomas: List<String>,
    val descargas: Int?,
    val epubUrl: String?,
    val htmlUrl: String?,
    val txtUrl: String?,
)

/** Página de Gutendex: resultados y URL de la página siguiente (`next`). */
data class PaginaGutendex(
    val libros: List<LibroGutendex>,
    val siguiente: String?,
)

/**
 * Parser de la respuesta de `https://gutendex.com/books/`. Es tolerante con lo
 * que la API omite: los resultados sin `id` o `title` se descartan y los campos
 * ausentes o `null` quedan a `null`/listas vacías. Sólo los primeros
 * [TEMAS_MAXIMOS] `subjects` llegan al modelo (la ficha enseña un par y el
 * resto sería ruido). Un JSON que no sea un objeto se rechaza con
 * [JsonFormatException].
 */
object GutendexJson {

    /** Temas que se conservan por libro (el resto se descarta). */
    const val TEMAS_MAXIMOS = 3

    private const val EPUB = "application/epub+zip"
    private const val HTML = "text/html"
    private const val TEXTO_UTF8 = "text/plain; charset=utf-8"
    private const val TEXTO_PREFIJO = "text/plain"

    /** Página útil de la respuesta, con su `next` si lo hay. */
    fun pagina(json: String): PaginaGutendex {
        val raiz = JsonLigero.parse(json).comoObjeto()
            ?: throw JsonFormatException("La página de Gutendex no es un objeto JSON")
        return PaginaGutendex(
            libros = raiz["results"].comoLista().mapNotNull { it.aLibro() },
            siguiente = raiz["next"].comoTexto()?.takeIf { it.isNotBlank() },
        )
    }

    private fun JsonValor.aLibro(): LibroGutendex? {
        val libro = comoObjeto() ?: return null
        val id = libro["id"].comoLargo() ?: return null
        val titulo = libro["title"].comoTexto()?.takeIf { it.isNotBlank() } ?: return null
        val formatos = libro["formats"].comoObjeto()
        return LibroGutendex(
            id = id,
            titulo = titulo,
            autores = libro["authors"].comoLista().mapNotNull { it.nombreDeAutor() },
            temas = libro["subjects"].comoListaTextos().take(TEMAS_MAXIMOS),
            idiomas = libro["languages"].comoListaTextos(),
            descargas = libro["download_count"].comoEntero(),
            epubUrl = formatos?.get(EPUB).comoTexto()?.takeIf { it.isNotBlank() },
            htmlUrl = formatos?.get(HTML).comoTexto()?.takeIf { it.isNotBlank() },
            txtUrl = formatos?.urlDeTexto(),
        )
    }

    private fun JsonValor.nombreDeAutor(): String? =
        comoObjeto()?.get("name")?.comoTexto()?.takeIf { it.isNotBlank() }

    private fun JsonValor.Objeto.urlDeTexto(): String? {
        get(TEXTO_UTF8).comoTexto()?.takeIf { it.isNotBlank() }?.let { return it }
        return campos.entries
            .firstOrNull { (clave, _) -> clave.startsWith(TEXTO_PREFIJO) }
            ?.value
            ?.comoTexto()
            ?.takeIf { it.isNotBlank() }
    }
}
