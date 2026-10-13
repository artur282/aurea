package com.artur282.audilibros.core.epub

import org.jsoup.Jsoup
import org.jsoup.nodes.Element
import org.jsoup.nodes.Node
import org.jsoup.nodes.TextNode

/**
 * Extrae el texto legible de un XHTML de EPUB como lista de párrafos.
 *
 * Usa el parser HTML de jsoup, tolerante con XHTML mal formado y con las
 * entidades HTML. Cada bloque produce un párrafo propio; el texto en línea se
 * une con espacios simples.
 */
object XhtmlTextExtractor {

    private val BLOCK_TAGS = setOf(
        "p", "div", "li", "blockquote",
        "h1", "h2", "h3", "h4", "h5", "h6",
        "section", "article", "aside", "header", "footer",
        "figcaption", "td", "dd", "dt", "pre",
    )

    private val SKIPPED_TAGS = setOf("script", "style", "head")

    /**
     * Devuelve los párrafos con contenido alfanumérico de [xhtml]; descarta
     * los vacíos y los separadores sin letras ni dígitos (`***`, `—`).
     */
    fun paragraphs(xhtml: String): List<String> {
        val accumulator = ParagraphAccumulator()
        walkElement(Jsoup.parse(xhtml).body(), accumulator)
        accumulator.flush()
        return accumulator.paragraphs
    }

    private fun walk(node: Node, accumulator: ParagraphAccumulator) {
        when (node) {
            is TextNode -> accumulator.append(node.wholeText)
            is Element -> walkElement(node, accumulator)
        }
    }

    private fun walkElement(element: Element, accumulator: ParagraphAccumulator) {
        val tag = element.tagName()
        if (tag in SKIPPED_TAGS) return
        if (tag == "br") {
            accumulator.append(" ")
            return
        }
        val isBlock = tag in BLOCK_TAGS
        if (isBlock) accumulator.flush()
        element.childNodes().forEach { walk(it, accumulator) }
        if (isBlock) accumulator.flush()
    }
}

private val WHITESPACE = Regex("[\\s\\p{Z}\\u200B]+")

private class ParagraphAccumulator {

    private val pending = StringBuilder()
    val paragraphs = mutableListOf<String>()

    fun append(text: String) {
        pending.append(text)
    }

    fun flush() {
        val paragraph = pending.toString().replace(WHITESPACE, " ").trim()
        if (paragraph.any { it.isLetterOrDigit() }) paragraphs += paragraph
        pending.clear()
    }
}
