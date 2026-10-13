package com.artur282.audilibros.core.model

/**
 * Un libro extraído de su formato de origen (EPUB o PDF), antes de segmentar.
 *
 * [author] y [language] son opcionales porque no todos los ficheros reales los
 * declaran; el modelo no inventa valores para no confundir "desconocido" con
 * una cadena vacía. Los capítulos van en orden de lectura.
 *
 * [series] y [seriesIndex] también son opcionales: solo el EPUB los declara
 * (calibre o EPUB3) y el PDF los deja a `null`.
 */
data class ExtractedBook(
    val title: String,
    val author: String?,
    val language: String?,
    val chapters: List<ExtractedChapter>,
    val series: String? = null,
    val seriesIndex: Int? = null,
)

/**
 * Un capítulo extraído, con sus párrafos en orden de lectura.
 *
 * [text] es la vista canónica del capítulo: los párrafos unidos con una línea en
 * blanco. Los `charStart`/`charEnd` de las [Utterance] apuntan a ese texto, no a
 * los párrafos sueltos (ARQUITECTURA.md §9).
 */
data class ExtractedChapter(
    val index: Int,
    val title: String?,
    val paragraphs: List<String>,
) {
    /** Párrafos unidos con una línea en blanco entre ellos. Vacío si no hay ninguno. */
    val text: String get() = paragraphs.joinToString("\n\n")
}
