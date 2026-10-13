package com.artur282.audilibros.core.text

import com.artur282.audilibros.core.model.ExtractedBook
import com.artur282.audilibros.core.model.ExtractedChapter
import com.artur282.audilibros.core.model.Utterance

/**
 * Convierte un libro extraído en la lista plana de frases que consumirá el TTS,
 * en orden de lectura.
 *
 * Cada [Utterance] lleva el índice de su capítulo y de su párrafo, y sitúa su
 * texto dentro de `chapter.text` (los párrafos unidos con línea en blanco), de
 * modo que `chapter.text.substring(charStart, charEnd) == utterance.text` sin
 * duplicar el texto (ARQUITECTURA.md §9).
 *
 * Los párrafos sin ninguna letra ni dígito (separadores como `***` o `—`) no
 * producen frases, pero su longitud sigue contando en los offsets de los
 * párrafos siguientes.
 */
object BookSegmenter {

    /** Separador con el que [ExtractedChapter.text] une los párrafos. */
    private const val PARAGRAPH_SEPARATOR = "\n\n"

    /** Segmenta todos los capítulos del libro, en orden. */
    fun segment(book: ExtractedBook): List<Utterance> = book.chapters.flatMap { segment(it) }

    /** Segmenta un capítulo en frases, en orden de párrafos y de frases. */
    fun segment(chapter: ExtractedChapter): List<Utterance> {
        val utterances = mutableListOf<Utterance>()
        var paragraphStart = 0
        chapter.paragraphs.forEachIndexed { paragraphIndex, paragraph ->
            if (paragraph.any { it.isLetterOrDigit() }) {
                for (range in SentenceSegmenter.splitWithRanges(paragraph)) {
                    utterances += Utterance(
                        text = range.text,
                        chapterIndex = chapter.index,
                        paragraphIndex = paragraphIndex,
                        charStart = paragraphStart + range.start,
                        charEnd = paragraphStart + range.end,
                    )
                }
            }
            paragraphStart += paragraph.length + PARAGRAPH_SEPARATOR.length
        }
        return utterances
    }
}
