package com.artur282.aurea.pdf

import android.content.Context
import com.artur282.aurea.core.pdf.PdfLine
import com.artur282.aurea.core.pdf.PdfOutlineEntry
import com.artur282.aurea.core.pdf.PdfPage
import com.artur282.aurea.core.pdf.PdfTextDocument
import com.artur282.aurea.core.pdf.PdfTextProvider
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.PDPage
import com.tom_roush.pdfbox.pdmodel.interactive.documentnavigation.outline.PDOutlineItem
import com.tom_roush.pdfbox.text.PDFTextStripper
import com.tom_roush.pdfbox.text.TextPosition

/**
 * Implementación real del *seam* PDF con `pdfbox-android` (AAR de Maven
 * Central; por eso vive en `:app` y no en `:core`).
 *
 * Este adaptador solo traduce objetos de pdfbox a los tipos de `:core`: ni
 * limpia texto, ni decide capítulos, ni filtra cabeceras. Esas heurísticas
 * viven en el `PdfBookBuilder` de `:core`, que recibe de aquí la posición
 * vertical de cada línea y el alto de cada página.
 */
class PdfBoxTextProvider(context: Context) : PdfTextProvider {

    init {
        // Obligatorio antes de parsear: los glifos (glyphlist) viven en los
        // assets del AAR y sin esta llamada PDFTextStripper falla.
        PDFBoxResourceLoader.init(context.applicationContext)
    }

    override fun extract(bytes: ByteArray): PdfTextDocument =
        PDDocument.load(bytes).use { document ->
            PdfTextDocument(
                pages = pagesOf(document),
                outline = outlineOf(document),
            )
        }

    private fun pagesOf(document: PDDocument): List<PdfPage> =
        document.pages.mapIndexed { pageNumber, page -> pageOf(document, page, pageNumber) }

    private fun pageOf(document: PDDocument, page: PDPage, pageNumber: Int): PdfPage {
        val stripper = PositionedLineStripper().apply {
            sortByPosition = true
            startPage = pageNumber + 1
            endPage = pageNumber + 1
        }
        // getText dispara el recorrido; el texto que PDFBox escribe se ignora
        // porque las líneas se capturan en writeString/writeLineSeparator.
        stripper.getText(document)
        return PdfPage(
            index = pageNumber,
            content = stripper.lines,
            height = stripper.pageHeight ?: page.cropBox?.height,
        )
    }

    /**
     * [PDFTextStripper] que acumula cada línea con su geometría vertical.
     *
     * PDFBox entrega el texto palabra por palabra a [writeString] y marca los
     * límites con [writeWordSeparator], [writeLineSeparator] y
     * [writeParagraphEnd]. El borde superior de la línea es el menor
     * `yDirAdj` (pdfbox mide desde el borde superior de la página hacia
     * abajo) y el alto, la distancia hasta el mayor `yDirAdj + height`.
     */
    private class PositionedLineStripper : PDFTextStripper() {

        val lines = mutableListOf<PdfLine>()

        var pageHeight: Float? = null
            private set

        private val currentText = StringBuilder()
        private var currentTop = Float.POSITIVE_INFINITY
        private var currentBottom = Float.NEGATIVE_INFINITY

        override fun writeString(text: String, textPositions: List<TextPosition>) {
            currentText.append(text)
            textPositions.forEach { position ->
                position.pageHeight
                    .takeIf { candidate -> candidate.isFinite() && candidate > 0f }
                    ?.let { candidate -> pageHeight = candidate }
                currentTop = minOf(currentTop, position.yDirAdj)
                currentBottom = maxOf(currentBottom, position.yDirAdj + position.height)
            }
        }

        override fun writeWordSeparator() {
            if (currentText.isNotEmpty() && !currentText.last().isWhitespace()) {
                currentText.append(' ')
            }
        }

        override fun writeLineSeparator() {
            flushLine()
        }

        override fun writeParagraphEnd() {
            flushLine()
        }

        override fun writePageEnd() {
            flushLine()
        }

        private fun flushLine() {
            val text = currentText.toString().trim()
            if (text.isNotEmpty() && currentTop.isFinite() && currentBottom.isFinite()) {
                lines += PdfLine(
                    text = text,
                    y = currentTop,
                    height = currentBottom - currentTop,
                )
            }
            currentText.clear()
            currentTop = Float.POSITIVE_INFINITY
            currentBottom = Float.NEGATIVE_INFINITY
        }
    }

    private fun outlineOf(document: PDDocument): List<PdfOutlineEntry> {
        val outline = document.documentCatalog.documentOutline ?: return emptyList()
        val entries = mutableListOf<PdfOutlineEntry>()
        appendOutlineEntries(document, outline.firstChild, level = 0, entries)
        return entries
    }

    private fun appendOutlineEntries(
        document: PDDocument,
        firstItem: PDOutlineItem?,
        level: Int,
        entries: MutableList<PdfOutlineEntry>,
    ) {
        var item = firstItem
        while (item != null) {
            val destination = item.findDestinationPage(document)
            if (destination != null) {
                val pageIndex = document.pages.indexOf(destination)
                if (pageIndex >= 0) {
                    entries += PdfOutlineEntry(
                        title = item.title,
                        pageIndex = pageIndex,
                        level = level,
                    )
                }
            }
            appendOutlineEntries(document, item.firstChild, level + 1, entries)
            item = item.nextSibling
        }
    }
}
