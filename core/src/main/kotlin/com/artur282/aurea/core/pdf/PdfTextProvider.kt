package com.artur282.aurea.core.pdf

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

/**
 * Línea extraída de una página: [text] y, si el proveedor la conoce, su
 * geometría vertical.
 *
 * [y] es la distancia en puntos desde el borde superior de la página hasta el
 * borde superior de la línea (hacia abajo), la misma convención que
 * `TextPosition.yDirAdj` de pdfbox. [height] es el alto de la caja de la línea.
 * Un proveedor sin geometría deja ambos en `null` y [PdfBookBuilder] cae a sus
 * heurísticas de texto.
 */
data class PdfLine(
    val text: String,
    val y: Float? = null,
    val height: Float? = null,
)

/**
 * Texto de una página; [index] usa la numeración del proveedor.
 *
 * [content] lleva cada línea con su geometría opcional y [height] el alto de la
 * página en puntos. El constructor que recibe `List<String>` mantiene
 * compatibilidad con proveedores que solo extraen texto.
 */
data class PdfPage(
    val index: Int,
    val content: List<PdfLine>,
    val height: Float? = null,
) {
    constructor(index: Int, lines: List<String>) : this(
        index = index,
        content = lines.map { line -> PdfLine(text = line) },
    )

    /** Texto de las líneas, sin geometría. */
    val lines: List<String>
        get() = content.map { line -> line.text }
}

/** Entrada del outline; [pageIndex] usa la misma numeración que [PdfPage.index]. */
data class PdfOutlineEntry(val title: String, val pageIndex: Int, val level: Int)
