package com.artur282.audilibros.conversion

import com.artur282.audilibros.core.model.ExtractedChapter
import com.artur282.audilibros.core.model.Utterance
import com.artur282.audilibros.core.text.BookSegmenter

/**
 * Fuente de las frases ya normalizadas de un capítulo, en orden de lectura.
 *
 * Es el punto por el que la cola obtiene el texto a sintetizar: en producción
 * [EpubChapterSource] lee el EPUB copiado a disco y los tests inyectan una lista
 * en memoria.
 */
fun interface ChapterSource {
    suspend fun utterancesOf(bookId: String, chapterIndex: Int): List<Utterance>
}

/**
 * Capítulo preparado en disco por la pantalla de conversión:
 * `root/<bookId>/<capítulo>.txt` con el texto **ya normalizado**
 * (`com.artur282.audilibros.core.text.TextNormalizer`) y los párrafos separados
 * por una línea en blanco.
 *
 * Camino heredado: la pantalla actual ya no prepara texto, importa el EPUB y
 * [EpubChapterSource] lo lee directamente. Se conserva como fuente alternativa
 * cuando ya existe el texto normalizado y no se quiere reabrir el EPUB.
 *
 * La normalización es responsabilidad de quien prepara el texto: los
 * `charStart`/`charEnd` del sidecar apuntan al texto preparado, así que
 * normalizar aquí los desplazaría respecto a lo que la UI tiene en pantalla.
 *
 * Este fichero sobrevive a la muerte del proceso, que es lo que permite
 * reconvertir un capítulo entero desde cero sin volver a extraer el EPUB.
 */
class StagedChapterSource(private val storage: ConversionStorage) : ChapterSource {

    override suspend fun utterancesOf(bookId: String, chapterIndex: Int): List<Utterance> {
        val staged = storage.stagedFile(bookId, chapterIndex)
        check(staged.isFile) {
            "No hay texto preparado para el capítulo $chapterIndex de $bookId: " +
                "se esperaba ${staged.absolutePath}"
        }
        return BookSegmenter.segment(
            ExtractedChapter(
                index = chapterIndex,
                title = null,
                paragraphs = staged.readText().split(PARAGRAPH_SEPARATOR),
            ),
        )
    }

    private companion object {
        const val PARAGRAPH_SEPARATOR = "\n\n"
    }
}
