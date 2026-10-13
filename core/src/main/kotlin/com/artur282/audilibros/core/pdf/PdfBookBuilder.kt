package com.artur282.audilibros.core.pdf

import com.artur282.audilibros.core.model.ExtractedBook
import com.artur282.audilibros.core.model.ExtractedChapter
import kotlin.math.ceil

/**
 * Resultado de armar un PDF: o el libro extraído, o el aviso de que no hay
 * capa de texto y haría falta OCR.
 */
sealed interface PdfExtractionResult {

    /** El PDF tenía capa de texto y produjo [book]. */
    data class Extracted(val book: ExtractedBook) : PdfExtractionResult

    /** Ninguna página tiene caracteres alfanuméricos: sin OCR no hay texto. */
    data object NeedsOcr : PdfExtractionResult
}

/**
 * Arma el libro de un PDF a partir del texto por páginas y el outline que
 * devuelve un [PdfTextProvider].
 */
object PdfBookBuilder {

    /** Proporción de la mediana por debajo de la cual una línea cierra párrafo. */
    private const val SHORT_LINE_RATIO = 0.75

    /** Mínimo de páginas en las que debe aparecer una cabecera o pie para eliminarse. */
    private const val MIN_REPEATED_EDGE_PAGES = 3

    /** Proporción de páginas en las que debe aparecer una cabecera o pie para eliminarse. */
    private const val REPEATED_EDGE_PAGE_RATIO = 0.3

    private val DIGITS = Regex("""\d+""")

    /**
     * Arma el libro a partir de [document]. El contrato no lleva metadatos,
     * así que el libro sale sin título, autor ni idioma; solo con capítulos.
     */
    fun build(document: PdfTextDocument): PdfExtractionResult {
        if (!hasAlphanumeric(document)) return PdfExtractionResult.NeedsOcr
        val pages = document.pages.sortedBy { it.index }
        val repeatedEdges = repeatedEdgeTexts(pages)
        val contentByIndex = pages.associate { it.index to contentLines(it, repeatedEdges) }
        val shortThreshold = medianLength(contentByIndex.values.flatten()) * SHORT_LINE_RATIO
        return PdfExtractionResult.Extracted(
            ExtractedBook(
                title = "",
                author = null,
                language = null,
                chapters = chaptersOf(document.outline, pages, contentByIndex, shortThreshold),
            ),
        )
    }

    private fun hasAlphanumeric(document: PdfTextDocument): Boolean =
        document.pages.any { page -> page.lines.any { line -> line.any { it.isLetterOrDigit() } } }

    /**
     * Textos de cabecera/pie (primera y última línea de cada página) que
     * aparecen en al menos `max(3, 30 %)` de las páginas. Los dígitos se
     * enmascaran para que solo cambie el número de página.
     */
    private fun repeatedEdgeTexts(pages: List<PdfPage>): Set<String> {
        val pagesByText = mutableMapOf<String, MutableSet<Int>>()
        pages.forEach { page ->
            val lines = rawContentLines(page)
            if (lines.isEmpty()) return@forEach
            setOf(normalizeEdge(lines.first()), normalizeEdge(lines.last())).forEach { text ->
                pagesByText.getOrPut(text) { mutableSetOf() }.add(page.index)
            }
        }
        val threshold = maxOf(
            MIN_REPEATED_EDGE_PAGES,
            ceil(pages.size * REPEATED_EDGE_PAGE_RATIO).toInt(),
        )
        return pagesByText.filterValues { it.size >= threshold }.keys
    }

    private fun normalizeEdge(line: String): String = line.trim().replace(DIGITS, "#")

    private fun contentLines(page: PdfPage, repeatedEdges: Set<String>): List<String> {
        val lines = rawContentLines(page)
        if (lines.isEmpty()) return emptyList()
        val dropFirst = normalizeEdge(lines.first()) in repeatedEdges
        val dropLast = normalizeEdge(lines.last()) in repeatedEdges
        return lines.filterIndexed { index, _ ->
            val isEdge = (index == 0 && dropFirst) || (index == lines.lastIndex && dropLast)
            !isEdge
        }
    }

    private fun rawContentLines(page: PdfPage): List<String> =
        page.lines.map { it.trim() }.filter { it.isNotEmpty() }

    private fun medianLength(lines: List<String>): Double {
        if (lines.isEmpty()) return 0.0
        val lengths = lines.map { it.length }.sorted()
        val middle = lengths.size / 2
        return if (lengths.size % 2 == 0) {
            (lengths[middle - 1] + lengths[middle]) / 2.0
        } else {
            lengths[middle].toDouble()
        }
    }

    private fun assembleParagraphs(lines: List<String>, shortThreshold: Double): List<String> {
        val paragraphs = mutableListOf<String>()
        val current = StringBuilder()
        var joinsPreviousWord = false
        lines.forEachIndexed { index, line ->
            val next = lines.getOrNull(index + 1)
            val continuesWord = line.endsWith('-') && next?.firstOrNull()?.isLowerCase() == true
            val text = if (continuesWord) line.dropLast(1) else line
            if (joinsPreviousWord) {
                current.append(text)
            } else {
                if (current.isNotEmpty()) current.append(' ')
                current.append(text)
            }
            if (!continuesWord && (next == null || line.length < shortThreshold)) {
                paragraphs += current.toString()
                current.clear()
            }
            joinsPreviousWord = continuesWord
        }
        return paragraphs
    }

    /**
     * Abre capítulos con las entradas del outline, ordenadas por página y sin
     * repetir página (la primera entrada de cada página manda). Las páginas
     * previas a la primera entrada forman un capítulo inicial sin título; sin
     * outline, todo el documento es un único capítulo. Los capítulos sin
     * párrafos se descartan y se reindexan.
     */
    private fun chaptersOf(
        outline: List<PdfOutlineEntry>,
        pages: List<PdfPage>,
        contentByIndex: Map<Int, List<String>>,
        shortThreshold: Double,
    ): List<ExtractedChapter> {
        val entries = outline.sortedBy { it.pageIndex }.distinctBy { it.pageIndex }
        return chapterRanges(entries, pages)
            .map { (title, chapterPages) ->
                val lines = chapterPages.flatMap { contentByIndex.getValue(it.index) }
                title to assembleParagraphs(lines, shortThreshold)
            }
            .filter { (_, paragraphs) -> paragraphs.isNotEmpty() }
            .mapIndexed { index, (title, paragraphs) ->
                ExtractedChapter(index = index, title = title, paragraphs = paragraphs)
            }
    }

    private fun chapterRanges(
        entries: List<PdfOutlineEntry>,
        pages: List<PdfPage>,
    ): List<Pair<String?, List<PdfPage>>> {
        if (entries.isEmpty()) return listOf(null to pages)
        val ranges = mutableListOf<Pair<String?, List<PdfPage>>>()
        val beforeFirst = pages.filter { it.index < entries.first().pageIndex }
        if (beforeFirst.isNotEmpty()) ranges += null to beforeFirst
        entries.forEachIndexed { index, entry ->
            val nextPage = entries.getOrNull(index + 1)?.pageIndex
            val chapterPages = pages.filter { page ->
                page.index >= entry.pageIndex && (nextPage == null || page.index < nextPage)
            }
            ranges += entry.title to chapterPages
        }
        return ranges
    }
}
