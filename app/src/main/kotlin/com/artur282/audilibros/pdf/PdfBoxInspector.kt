package com.artur282.audilibros.pdf

import android.content.Context
import com.artur282.audilibros.biblioteca.PdfInspection
import com.artur282.audilibros.biblioteca.PdfInspector
import com.artur282.audilibros.core.pdf.PdfBookBuilder
import com.tom_roush.pdfbox.pdmodel.PDDocument

/**
 * Implementación real del *seam* de PDF para la importación:
 * [PdfBookBuilder] arma capítulos y párrafos a partir del texto de
 * [PdfBoxTextProvider], y `pdfbox-android` aporta el autor de los metadatos.
 *
 * El título **no** se toma del PDF (decisión de la fase 4): el importador usa
 * el nombre del fichero, más fiable que los metadatos de los PDFs del corpus.
 * Un PDF sin capa de texto sale como `NeedsOcr` y el importador lo marca
 * `NEEDS_OCR` sin encolarlo.
 */
class PdfBoxInspector(context: Context) : PdfInspector {

    private val textProvider = PdfBoxTextProvider(context)

    override fun inspect(bytes: ByteArray): PdfInspection = PdfInspection(
        author = authorOf(bytes),
        extraction = PdfBookBuilder.build(textProvider.extract(bytes)),
    )

    private fun authorOf(bytes: ByteArray): String? = runCatching {
        PDDocument.load(bytes).use { document ->
            document.documentInformation?.author?.trim()?.takeIf { it.isNotEmpty() }
        }
    }.getOrNull()
}
