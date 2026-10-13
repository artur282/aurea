package com.artur282.audilibros.core.pdf

/**
 * Contrato del *seam* PDF: convierte los bytes de un PDF en su texto por
 * páginas y en su índice.
 *
 * La implementación real (pdfbox-android) vive en `:app`; `:core` solo conoce
 * este contrato. [PdfPage.index] y [PdfOutlineEntry.pageIndex] comparten la
 * numeración que elija el proveedor (0 o 1); [PdfBookBuilder] solo compara
 * índices entre sí, nunca asume una base.
 */
fun interface PdfTextProvider {

    /** Extrae el texto de [bytes]. */
    fun extract(bytes: ByteArray): PdfTextDocument
}

/** Texto extraído de un PDF: páginas en orden de lectura y entradas del outline. */
data class PdfTextDocument(
    val pages: List<PdfPage>,
    val outline: List<PdfOutlineEntry>,
)

/** Texto de una página; [index] usa la numeración del proveedor. */
data class PdfPage(val index: Int, val lines: List<String>)

/** Entrada del outline; [pageIndex] usa la misma numeración que [PdfPage.index]. */
data class PdfOutlineEntry(val title: String, val pageIndex: Int, val level: Int)
