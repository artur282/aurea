package com.artur282.aurea.lector

import com.artur282.aurea.core.epub.EpubReader
import com.artur282.aurea.core.model.ExtractedChapter
import com.artur282.aurea.core.pdf.PdfBookBuilder
import com.artur282.aurea.core.pdf.PdfExtractionResult
import com.artur282.aurea.core.pdf.PdfTextProvider
import com.artur282.aurea.data.BookEntity
import com.artur282.aurea.data.BookFormat
import java.io.File

/**
 * [FuenteDeTextoDeLibro] real: lee el origen copiado y traduce el resultado de
 * cada formato a [CapituloDeLectura].
 *
 * - EPUB → `EpubReader.read(bytes).chapters`.
 * - PDF → `PdfBookBuilder.build(pdf.extract(bytes))`; un `NeedsOcr` devuelve
 *   lista vacía (mismo criterio que la importación de fase 4: no se promete
 *   OCR) y el ViewModel avisa.
 *
 * El formato `null` de una fila legacy se infiere de la extensión del origen
 * (los libros antiguos se copiaron como `.epub`).
 */
class FuenteDeTextoDeApp(private val pdf: PdfTextProvider) : FuenteDeTextoDeLibro {

    override suspend fun capitulosDe(book: BookEntity): List<CapituloDeLectura> {
        val source = File(book.sourcePath)
        check(source.isFile) {
            "No hay origen para ${book.id}: se esperaba ${source.absolutePath}"
        }
        val bytes = source.readBytes()
        return when (book.format ?: formatoDe(source)) {
            BookFormat.EPUB -> EpubReader.read(bytes).chapters.map { it.aLectura() }
            BookFormat.PDF -> capitulosDePdf(bytes)
            BookFormat.AUREA_STUDIO -> emptyList()
        }
    }

    private fun capitulosDePdf(bytes: ByteArray): List<CapituloDeLectura> =
        when (val resultado = PdfBookBuilder.build(pdf.extract(bytes))) {
            is PdfExtractionResult.Extracted -> resultado.book.chapters.map { it.aLectura() }
            PdfExtractionResult.NeedsOcr -> emptyList()
        }

    private fun formatoDe(source: File): BookFormat =
        if (source.extension.equals("pdf", ignoreCase = true)) BookFormat.PDF else BookFormat.EPUB

    private fun ExtractedChapter.aLectura(): CapituloDeLectura =
        CapituloDeLectura(index = index, title = title, paragraphs = paragraphs)
}
