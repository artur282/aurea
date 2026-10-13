package com.artur282.audilibros.biblioteca

import com.artur282.audilibros.core.pdf.PdfExtractionResult

/**
 * *Seam* del PDF para la importación: lo que el importador necesita saber de un
 * PDF sin depender de `pdfbox-android` (que solo vive en `:app` y exige un
 * `Context`).
 *
 * La implementación real (`PdfBoxInspector`) extrae el autor de los metadatos y
 * arma las páginas con `PdfBookBuilder`; los tests JVM inyectan un doble.
 */
fun interface PdfInspector {

    /** Inspecciona [bytes]: autor y extracción de texto/capítulos. */
    fun inspect(bytes: ByteArray): PdfInspection
}

/** Resultado de inspeccionar un PDF: autor opcional y extracción del texto. */
data class PdfInspection(
    val author: String?,
    val extraction: PdfExtractionResult,
)
