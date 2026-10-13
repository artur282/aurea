package com.artur282.audilibros.core.model

/**
 * Una frase del libro, con su hueco temporal dentro del audio y su hueco de
 * texto dentro del capítulo.
 *
 * Es la unidad de todo el sistema: el TTS sintetiza una frase por vez, el
 * read-along salta a la frase que suena y la biblioteca guarda el progreso por
 * frase. Por eso juntar texto y tiempos en un solo tipo es una decisión de
 * arquitectura, no un capricho (ARQUITECTURA.md §4).
 *
 * [paragraphIndex] agrupa las frases por párrafo, y [charStart]/[charEnd] sitúan
 * [text] dentro del texto del capítulo (párrafos unidos con línea en blanco), de
 * modo que el lector reconstruye el párrafo y pinta la frase sin duplicar el
 * texto (ARQUITECTURA.md §9).
 *
 * [startMs] y [endMs] valen 0 mientras el libro sólo está extraído: se rellenan
 * al convertir (fase 3), cuando el motor ya sabe cuántos samples produjo.
 */
data class Utterance(
    val text: String,
    val chapterIndex: Int,
    val paragraphIndex: Int,
    val charStart: Int,
    val charEnd: Int,
    val startMs: Long = 0L,
    val endMs: Long = 0L,
) {
    /** Duración en milisegundos. 0 si todavía no se ha sintetizado. */
    val durationMs: Long get() = endMs - startMs
}
