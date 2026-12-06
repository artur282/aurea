package com.artur282.aurea.core.pdf

import com.artur282.aurea.core.model.ExtractedBook
import com.artur282.aurea.core.model.ExtractedChapter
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
 *
 * Cuando el proveedor informa la geometría de cada línea ([PdfLine.y],
 * [PdfLine.height] y [PdfPage.height]), el armado descarta cabeceras, pies,
 * números de página y títulos repetidos por su posición, y abre párrafos por
 * huecos verticales. Sin geometría conserva las heurísticas de texto: primera
 * y última línea repetidas entre páginas y cortes por longitud de línea.
 */
object PdfBookBuilder {

    /** Proporción de la mediana por debajo de la cual una línea cierra párrafo. */
    private const val SHORT_LINE_RATIO = 0.75

    /** Mínimo de páginas en las que debe aparecer una cabecera o pie para eliminarse. */
    private const val MIN_REPEATED_EDGE_PAGES = 3

    /** Proporción de páginas en las que debe aparecer una cabecera o pie para eliminarse. */
    private const val REPEATED_EDGE_PAGE_RATIO = 0.3

    /** Porción del alto de página que ocupan las bandas de cabecera y pie. */
    private const val EDGE_BAND_RATIO = 0.08f

    /** Páginas en las que debe repetirse una línea de banda para descartarse. */
    private const val MIN_REPEATED_BAND_PAGES = 2

    /** Hueco vertical, en múltiplos del alto de línea, que abre párrafo nuevo. */
    private const val PARAGRAPH_GAP_RATIO = 1.8f

    /** Caracteres que acompañan a un número de página suelto ("- 12 -", "· 12 ·"). */
    private const val PAGE_NUMBER_PUNCTUATION = "-–—·•.,;:|/()[]"

    private val DIGITS = Regex("""\d+""")

    /**
     * Arma el libro a partir de [document]. El contrato no lleva metadatos,
     * así que el libro sale sin título, autor ni idioma; solo con capítulos.
     */
    fun build(document: PdfTextDocument): PdfExtractionResult {
        if (!hasAlphanumeric(document)) return PdfExtractionResult.NeedsOcr
        val pages = document.pages.sortedBy { it.index }
        val repeatedEdges = repeatedEdgeTexts(pages)
        val repeatedBands = repeatedBandTexts(pages)
        val contentByIndex = pages.associate { page ->
            page.index to contentLines(page, repeatedEdges, repeatedBands)
        }
        val shortThreshold = medianLength(contentByIndex.values.flatten().map { it.text }) * SHORT_LINE_RATIO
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
        document.pages.any { page -> page.content.any { line -> line.text.any { it.isLetterOrDigit() } } }

    /** Líneas de [page] con el texto recortado y sin las vacías. */
    private fun rawLines(page: PdfPage): List<PdfLine> =
        page.content.mapNotNull { line ->
            val text = line.text.trim()
            if (text.isEmpty()) null else PdfLine(text = text, y = line.y, height = line.height)
        }

    /**
     * Textos de cabecera/pie (primera y última línea de cada página) que
     * aparecen en al menos `max(3, 30 %)` de las páginas. Los dígitos se
     * enmascaran para que solo cambie el número de página. Es la heurística de
     * texto de respaldo: se aplica siempre, también cuando hay geometría.
     */
    private fun repeatedEdgeTexts(pages: List<PdfPage>): Set<String> {
        val pagesByText = mutableMapOf<String, MutableSet<Int>>()
        pages.forEach { page ->
            val lines = rawLines(page)
            if (lines.isEmpty()) return@forEach
            setOf(normalizeEdge(lines.first().text), normalizeEdge(lines.last().text)).forEach { text ->
                pagesByText.getOrPut(text) { mutableSetOf() }.add(page.index)
            }
        }
        val threshold = maxOf(
            MIN_REPEATED_EDGE_PAGES,
            ceil(pages.size * REPEATED_EDGE_PAGE_RATIO).toInt(),
        )
        return pagesByText.filterValues { it.size >= threshold }.keys
    }

    /**
     * Textos que aparecen al menos en [MIN_REPEATED_BAND_PAGES] páginas dentro
     * de la banda superior o inferior (8 % del alto). Es el mecanismo que
     * detecta títulos repetidos y cabeceras que no son la primera línea de la
     * página en el orden de extracción.
     */
    private fun repeatedBandTexts(pages: List<PdfPage>): Set<String> {
        if (pages.none { it.height != null }) return emptySet()
        val pagesByText = mutableMapOf<String, MutableSet<Int>>()
        for (page in pages) {
            val pageHeight = page.height ?: continue
            for (line in rawLines(page)) {
                if (!isInEdgeBand(line, pageHeight)) continue
                pagesByText.getOrPut(normalizeEdge(line.text)) { mutableSetOf() }.add(page.index)
            }
        }
        return pagesByText.filterValues { it.size >= MIN_REPEATED_BAND_PAGES }.keys
    }

    /** Indica si [line] cae en la banda superior o inferior de una página de alto [pageHeight]. */
    private fun isInEdgeBand(line: PdfLine, pageHeight: Float): Boolean {
        val y = line.y ?: return false
        if (!y.isFinite() || !pageHeight.isFinite() || pageHeight <= 0f) return false
        return y <= pageHeight * EDGE_BAND_RATIO || y >= pageHeight * (1f - EDGE_BAND_RATIO)
    }

    /** Línea de banda que es un número de página suelto o un texto repetido entre páginas. */
    private fun isPositionalEdge(
        line: PdfLine,
        pageHeight: Float?,
        repeatedBands: Set<String>,
    ): Boolean {
        if (pageHeight == null || !isInEdgeBand(line, pageHeight)) return false
        return isPageNumber(line.text) || normalizeEdge(line.text) in repeatedBands
    }

    /** "12", "- 12 -" o "· 12 ·": solo dígitos y puntuación de folio. */
    private fun isPageNumber(line: String): Boolean {
        val text = line.trim()
        if (text.isEmpty() || text.none { it.isDigit() }) return false
        return text.all { character ->
            character.isDigit() || character.isWhitespace() || character in PAGE_NUMBER_PUNCTUATION
        }
    }

    private fun normalizeEdge(line: String): String = line.trim().replace(DIGITS, "#")

    /**
     * Líneas de contenido de [page]: descarta la geometría de cabecera y pie
     * (por posición y por la heurística de texto) y deja cada línea lista para
     * el armado de párrafos.
     */
    private fun contentLines(
        page: PdfPage,
        repeatedEdges: Set<String>,
        repeatedBands: Set<String>,
    ): List<ContentLine> {
        val raw = rawLines(page)
        if (raw.isEmpty()) return emptyList()
        val dropFirst = normalizeEdge(raw.first().text) in repeatedEdges
        val dropLast = normalizeEdge(raw.last().text) in repeatedEdges
        val kept = raw.filterIndexed { index, line ->
            val legacyEdge = (index == 0 && dropFirst) || (index == raw.lastIndex && dropLast)
            !legacyEdge && !isPositionalEdge(line, page.height, repeatedBands)
        }
        val fallbackHeight = pageLineHeight(kept)
        return kept.map { line ->
            ContentLine(
                text = line.text,
                pageIndex = page.index,
                y = line.y,
                height = line.height?.takeIf { height -> height.isFinite() && height > 0f } ?: fallbackHeight,
            )
        }
    }

    /**
     * Alto de línea de referencia de una página: la mediana de los altos
     * informados o, si no hay, la mediana del interlineado entre líneas.
     */
    private fun pageLineHeight(lines: List<PdfLine>): Float? {
        val heights = lines.mapNotNull { line ->
            line.height?.takeIf { height -> height.isFinite() && height > 0f }
        }.sorted()
        if (heights.isNotEmpty()) return medianOf(heights)
        val positions = lines.mapNotNull { line -> line.y?.takeIf { y -> y.isFinite() } }.sorted()
        if (positions.size < 2) return null
        val gaps = positions.zipWithNext { previous, next -> next - previous }
            .filter { gap -> gap.isFinite() && gap > 0f }
            .sorted()
        if (gaps.isEmpty()) return null
        return medianOf(gaps)
    }

    /** Mediana de [sortedValues], que debe venir ordenada. */
    private fun medianOf(sortedValues: List<Float>): Float {
        val middle = sortedValues.size / 2
        return if (sortedValues.size % 2 == 0) {
            (sortedValues[middle - 1] + sortedValues[middle]) / 2f
        } else {
            sortedValues[middle]
        }
    }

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

    /**
     * Une las líneas en párrafos: respeta las palabras cortadas por guion,
     * cierra el párrafo tras una línea corta y, si hay geometría, también
     * cuando el hueco vertical con la línea siguiente supera 1,8 veces el alto
     * de línea. El salto de página nunca separa párrafos por sí solo.
     */
    private fun assembleParagraphs(lines: List<ContentLine>, shortThreshold: Double): List<String> {
        val paragraphs = mutableListOf<String>()
        val current = StringBuilder()
        var joinsPreviousWord = false
        lines.forEachIndexed { index, line ->
            val next = lines.getOrNull(index + 1)
            val continuesWord = line.text.endsWith('-') && next?.text?.firstOrNull()?.isLowerCase() == true
            val text = if (continuesWord) line.text.dropLast(1) else line.text
            if (joinsPreviousWord) {
                current.append(text)
            } else {
                if (current.isNotEmpty()) current.append(' ')
                current.append(text)
            }
            if (!continuesWord && breaksParagraph(line, next, shortThreshold)) {
                paragraphs += current.toString()
                current.clear()
            }
            joinsPreviousWord = continuesWord
        }
        return paragraphs
    }

    /** Una línea cierra párrafo si es la última, es corta o le sigue un hueco vertical grande. */
    private fun breaksParagraph(line: ContentLine, next: ContentLine?, shortThreshold: Double): Boolean {
        if (next == null) return true
        return line.text.length < shortThreshold || breaksOnVerticalGap(line, next)
    }

    /** Hueco vertical entre dos líneas de la misma página mayor a 1,8 altos de línea. */
    private fun breaksOnVerticalGap(current: ContentLine, next: ContentLine): Boolean {
        if (current.pageIndex != next.pageIndex) return false
        val y = current.y ?: return false
        val nextY = next.y ?: return false
        val lineHeight = current.height ?: return false
        return nextY - y > PARAGRAPH_GAP_RATIO * lineHeight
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
        contentByIndex: Map<Int, List<ContentLine>>,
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

    /** Línea de contenido ya filtrada, con la página a la que pertenece. */
    private data class ContentLine(
        val text: String,
        val pageIndex: Int,
        val y: Float?,
        val height: Float?,
    )
}
