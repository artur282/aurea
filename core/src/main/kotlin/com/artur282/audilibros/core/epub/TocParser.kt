package com.artur282.audilibros.core.epub

import org.jsoup.Jsoup
import org.jsoup.nodes.Element as JsoupElement
import org.w3c.dom.Element as DomElement

/** Una entrada del índice del EPUB. */
data class TocEntry(
    val title: String,
    val href: String,
    val level: Int,
)

/**
 * Parsea los índices del EPUB: el NCX de EPUB2 y el documento `nav` de EPUB3.
 *
 * Devuelve los `href` literales del libro; resolverlos contra la carpeta del
 * documento y descartar el fragmento es responsabilidad de [EpubReader].
 */
object TocParser {

    private const val NAVPOINT_TAG = "navPoint"
    private const val NAVLABEL_TAG = "navLabel"
    private const val CONTENT_TAG = "content"
    private const val SRC_ATTRIBUTE = "src"
    private const val NAV_TAG = "nav"
    private const val NAV_TYPE_ATTRIBUTE = "epub:type"
    private const val NAV_TOC_TYPE = "toc"
    private const val LINK_SELECTOR = "a[href]"
    private val LIST_TAGS = setOf("ol", "ul")
    private val WHITESPACE = Regex("[\\s\\p{Z}\\u200B]+")

    /** Entradas del `navMap` del NCX, en orden de lectura. */
    fun parseNcx(bytes: ByteArray): List<TocEntry> {
        val navPoints = parseSecureXml(bytes).getElementsByTagName(NAVPOINT_TAG)
        return (0 until navPoints.length)
            .mapNotNull { navPoints.item(it) as? DomElement }
            .mapNotNull { it.toNcxEntry() }
    }

    /**
     * Entradas del `nav` de un documento de navegación EPUB3. Si ningún `nav`
     * declara `epub:type="toc"` solo se acepta el único `nav` del documento,
     * para no mezclar índices con listas de puntos de referencia o de páginas.
     */
    fun parseNav(html: String): List<TocEntry> {
        val navs = Jsoup.parse(html).select(NAV_TAG)
        val tocNavs = navs.filter { it.attr(NAV_TYPE_ATTRIBUTE).equals(NAV_TOC_TYPE, ignoreCase = true) }
        val usable = when {
            tocNavs.isNotEmpty() -> tocNavs
            navs.size == 1 -> navs
            else -> return emptyList()
        }
        return usable.flatMap { nav -> nav.select(LINK_SELECTOR).mapNotNull { it.toNavEntry() } }
    }

    private fun DomElement.toNcxEntry(): TocEntry? {
        val title = firstDescendantText(NAVLABEL_TAG)
        val href = firstDescendantAttribute(CONTENT_TAG, SRC_ATTRIBUTE)
        if (title.isEmpty() || href.isEmpty()) return null
        return TocEntry(title = title, href = href, level = navPointLevel())
    }

    private fun DomElement.firstDescendantText(tagName: String): String =
        (getElementsByTagName(tagName).item(0)?.textContent ?: "").collapseWhitespace()

    private fun DomElement.firstDescendantAttribute(tagName: String, attribute: String): String =
        ((getElementsByTagName(tagName).item(0) as? DomElement)?.getAttribute(attribute) ?: "").trim()

    private fun DomElement.navPointLevel(): Int {
        var level = 1
        var ancestor = parentNode
        while (ancestor != null) {
            if (ancestor is DomElement && ancestor.tagName == NAVPOINT_TAG) level++
            ancestor = ancestor.parentNode
        }
        return level
    }

    private fun JsoupElement.toNavEntry(): TocEntry? {
        val title = text().trim()
        val href = attr("href").trim()
        if (title.isEmpty() || href.isEmpty()) return null
        return TocEntry(title = title, href = href, level = navLevel())
    }

    private fun JsoupElement.navLevel(): Int {
        var level = 0
        var ancestor = parent()
        while (ancestor != null && !ancestor.tagName().equals(NAV_TAG, ignoreCase = true)) {
            if (ancestor.tagName() in LIST_TAGS) level++
            ancestor = ancestor.parent()
        }
        return maxOf(level, 1)
    }

    private fun String.collapseWhitespace(): String = replace(WHITESPACE, " ").trim()
}
