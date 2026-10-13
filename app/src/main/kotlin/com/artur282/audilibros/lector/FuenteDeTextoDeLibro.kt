package com.artur282.audilibros.lector

import com.artur282.audilibros.data.BookEntity

/**
 * Un capítulo del origen listo para leer: índice de lectura, título (si el
 * formato lo declara) y párrafos originales en orden.
 *
 * Los párrafos son los del `EpubReader`/`PdfBookBuilder`, la misma lista sobre
 * la que `BookSegmenter` numeró el sidecar, así que el índice de párrafo del
 * lector coincide con el `paragraphIndex` de las utterances.
 */
data class CapituloDeLectura(
    val index: Int,
    val title: String?,
    val paragraphs: List<String>,
)

/**
 * Puerto de extracción del texto original de un libro: EPUB con `EpubReader`,
 * PDF con el *seam* `PdfTextProvider` + `PdfBookBuilder`.
 *
 * El modo lectura extrae el texto del origen copiado al importar
 * (`filesDir/sources/<bookId>.<ext>`): no toca Room y no inventa texto. Un PDF
 * sin capa de texto devuelve una lista vacía —el aviso honesto lo pone el
 * ViewModel— porque la v1 no promete OCR.
 */
interface FuenteDeTextoDeLibro {

    /** Capítulos del libro, en orden de lectura. */
    suspend fun capitulosDe(book: BookEntity): List<CapituloDeLectura>
}
