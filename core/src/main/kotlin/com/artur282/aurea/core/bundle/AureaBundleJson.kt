package com.artur282.aurea.core.bundle

import com.artur282.aurea.core.json.JsonLigero
import com.artur282.aurea.core.json.comoLista
import com.artur282.aurea.core.json.comoLargo
import com.artur282.aurea.core.json.comoObjeto
import com.artur282.aurea.core.json.comoTexto

/** Metadatos de un bundle exportado por Aurea Studio. */
data class AureaBundleMetadata(
    val title: String,
    val author: String? = null,
    val language: String? = null,
    val voice: String? = null,
)

/** Un capítulo tal como lo describe `book.marks.json`. */
data class AureaBundleChapter(
    val index: Int,
    val title: String?,
    val startMs: Long,
    val endMs: Long,
) {
    val durationMs: Long get() = endMs - startMs
}

/** Capítulos y duración global del bundle. */
data class AureaBundleMarks(
    val chapters: List<AureaBundleChapter>,
    val durationMs: Long,
)

/**
 * Parser de los dos JSON de nivel de libro del bundle de Aurea Studio.
 *
 * Es deliberadamente estricto con lo que el importador necesita (título,
 * capítulos ordenados y spans positivos) y tolerante con los campos que no
 * usa, porque el contrato del desktop puede crecer sin romper Áurea.
 */
object AureaBundleJson {

    fun metadata(json: String): AureaBundleMetadata {
        val root = JsonLigero.parse(json).comoObjeto()
            ?: throw IllegalArgumentException("metadata.json no es un objeto")
        val title = root["title"].comoTexto()?.trim().orEmpty()
        if (title.isEmpty()) {
            throw IllegalArgumentException("metadata.json no tiene title")
        }
        return AureaBundleMetadata(
            title = title,
            author = root["author"].comoTexto()?.trim()?.takeIf { it.isNotEmpty() },
            language = root["language"].comoTexto()?.trim()?.takeIf { it.isNotEmpty() },
            voice = root["voice"].comoTexto()?.trim()?.takeIf { it.isNotEmpty() },
        )
    }

    fun marks(json: String): AureaBundleMarks {
        val root = JsonLigero.parse(json).comoObjeto()
            ?: throw IllegalArgumentException("book.marks.json no es un objeto")
        val durationMs = root["duration_ms"].comoLargo()
            ?: throw IllegalArgumentException("book.marks.json no tiene duration_ms")
        val chapters = root["chapters"].comoLista().mapIndexed { position, value ->
            val chapter = value.comoObjeto()
                ?: throw IllegalArgumentException("el capítulo $position no es un objeto")
            val index = chapter["index"].comoLargo()?.toInt()
                ?: throw IllegalArgumentException("el capítulo $position no tiene index")
            val start = chapter["start_ms"].comoLargo()
                ?: throw IllegalArgumentException("el capítulo $position no tiene start_ms")
            val end = chapter["end_ms"].comoLargo()
                ?: throw IllegalArgumentException("el capítulo $position no tiene end_ms")
            if (index < 0 || start < 0 || end <= start) {
                throw IllegalArgumentException("el capítulo $position tiene un span inválido")
            }
            AureaBundleChapter(
                index = index,
                title = chapter["title"].comoTexto()?.trim()?.takeIf { it.isNotEmpty() },
                startMs = start,
                endMs = end,
            )
        }
        if (chapters.isEmpty()) {
            throw IllegalArgumentException("book.marks.json no tiene capítulos")
        }
        chapters.zipWithNext().forEach { (previous, next) ->
            if (next.index != previous.index + 1 || next.startMs < previous.endMs) {
                throw IllegalArgumentException("los capítulos del bundle no están ordenados")
            }
        }
        return AureaBundleMarks(chapters = chapters, durationMs = durationMs)
    }
}

