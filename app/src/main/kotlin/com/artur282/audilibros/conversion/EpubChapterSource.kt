package com.artur282.audilibros.conversion

import com.artur282.audilibros.core.epub.EpubReader
import com.artur282.audilibros.core.model.Utterance
import com.artur282.audilibros.core.text.BookSegmenter
import com.artur282.audilibros.core.text.PronunciationDictionary
import com.artur282.audilibros.core.text.TextNormalizer

/**
 * [ChapterSource] real: lee el EPUB copiado en `filesDir/sources/<bookId>.epub`
 * y devuelve las frases normalizadas del capítulo pedido.
 *
 * Se relee el EPUB de disco en cada capítulo: el fichero es la fuente de verdad
 * que la pantalla dejó al importar y sobrevive a la muerte del proceso, así que
 * reconvertir un capítulo no depende de ningún estado en memoria. La lectura es
 * determinista y offline: los mismos bytes producen las mismas frases.
 *
 * La normalización va párrafo a párrafo ([TextNormalizer.normalize]) antes de
 * segmentar, como exige el contrato de offsets de [BookSegmenter]: los
 * `charStart`/`charEnd` apuntan al texto normalizado del capítulo (párrafos
 * unidos con línea en blanco) y normalizar el texto ya unido colapsaría los
 * saltos de párrafo.
 *
 * [dictionaryProvider] se consulta al empezar cada capítulo: se aplica el
 * diccionario de pronunciación vigente **en ese momento**, así que editarlo
 * afecta a la próxima conversión y no a los capítulos ya convertidos, que
 * conservan su audio (reconvertirlos es lo que vuelve a pasar las reglas).
 */
class EpubChapterSource(
    private val storage: ConversionStorage,
    private val dictionaryProvider: suspend () -> PronunciationDictionary = {
        PronunciationDictionary.EMPTY
    },
) : ChapterSource {

    override suspend fun utterancesOf(bookId: String, chapterIndex: Int): List<Utterance> {
        val source = storage.sourceFile(bookId)
        check(source.isFile) {
            "No hay EPUB de origen para $bookId: se esperaba ${source.absolutePath}"
        }
        val book = EpubReader.read(source.readBytes())
        val chapter = book.chapters.firstOrNull { it.index == chapterIndex }
            ?: error(
                "El EPUB de $bookId no tiene capítulo $chapterIndex: " +
                    "sólo tiene ${book.chapters.size} capítulos",
            )
        val dictionary = dictionaryProvider()
        return BookSegmenter.segment(
            chapter.copy(
                paragraphs = chapter.paragraphs.map { paragraph ->
                    TextNormalizer.normalize(paragraph, dictionary)
                },
            ),
        )
    }
}
