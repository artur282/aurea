package com.artur282.aurea.player

import com.artur282.aurea.core.markdown.QuoteEntry
import com.artur282.aurea.core.readalong.ReadAlongParagraph
import com.artur282.aurea.data.BookmarkEntity

/**
 * Prepara los marcadores de la hoja para «Exportar citas».
 *
 * La frase se resuelve con el índice del capítulo activo, que es el único
 * sidecar cargado: primero por `sentenceIndex` (la frase que se guardó) y, si
 * no está, por la posición del marcador. Los marcadores de otros capítulos y
 * los de un capítulo sin sidecar viajan con tiempo y nota, sin inventar una
 * cita. El tiempo y la nota se conservan siempre.
 */
internal fun citasParaExportar(
    marcadores: List<BookmarkEntity>,
    chapters: List<ChapterItem>,
    activeChapterIndex: Int,
    paragraphs: List<ReadAlongParagraph>,
): List<QuoteEntry> = marcadores.map { marcador ->
    QuoteEntry(
        chapterIndex = marcador.chapterIndex,
        chapterTitle = chapters.chapterTitleOf(marcador.chapterIndex),
        positionMs = marcador.positionMs,
        quote = citaDeMarcador(marcador, activeChapterIndex, paragraphs),
        note = marcador.note,
    )
}

/** La frase del marcador si pertenece al capítulo cargado; `null` si no. */
private fun citaDeMarcador(
    marcador: BookmarkEntity,
    activeChapterIndex: Int,
    paragraphs: List<ReadAlongParagraph>,
): String? {
    if (marcador.chapterIndex != activeChapterIndex) return null
    val frases = paragraphs.flatMap { paragraph -> paragraph.utterances }
    val frase = frases.firstOrNull { utterance -> utterance.index == marcador.sentenceIndex }
        ?: fraseEn(paragraphs, marcador.positionMs)?.let { index ->
            frases.firstOrNull { utterance -> utterance.index == index }
        }
    return frase?.text?.trim()?.ifEmpty { null }
}

/** Nombre propuesto al SAF: «Citas - Título.md», sin caracteres inválidos. */
internal fun nombreArchivoDeCitas(bookTitle: String?): String {
    val titulo = bookTitle?.trim()?.ifEmpty { null } ?: "libro"
    return "Citas - ${titulo.replace(INVALID_FILE_CHARS, "-")}.md"
}

private fun List<ChapterItem>.chapterTitleOf(index: Int): String? =
    firstOrNull { chapter -> chapter.index == index }
        ?.title
        ?.takeUnless { title -> title == "Capítulo ${index + 1}" }

private val INVALID_FILE_CHARS = Regex("[\\\\/:*?\"<>|]")
