package com.artur282.audilibros.pdf

import android.content.Context
import com.artur282.audilibros.core.pdf.PdfOutlineEntry
import com.artur282.audilibros.core.pdf.PdfPage
import com.artur282.audilibros.core.pdf.PdfTextDocument
import com.artur282.audilibros.core.pdf.PdfTextProvider
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.PDPage
import com.tom_roush.pdfbox.pdmodel.interactive.documentnavigation.outline.PDOutlineItem
import com.tom_roush.pdfbox.text.PDFTextStripper

/**
 * Implementación real del *seam* PDF con `pdfbox-android` (AAR de Maven
 * Central; por eso vive en `:app` y no en `:core`).
 *
 * Este adaptador solo traduce objetos de pdfbox a los tipos de `:core`: ni
 * limpia texto ni decide capítulos. Esas heurísticas viven en el
 * `PdfBookBuilder` de `:core`.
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
        val stripper = PDFTextStripper().apply {
            sortByPosition = true
            startPage = pageNumber + 1
            endPage = pageNumber + 1
        }
        val lines = stripper.getText(document)
            .lineSequence()
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .toList()
        return PdfPage(index = pageNumber, lines = lines)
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
