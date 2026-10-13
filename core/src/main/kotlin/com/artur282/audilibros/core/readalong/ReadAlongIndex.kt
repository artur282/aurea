package com.artur282.audilibros.core.readalong

import com.artur282.audilibros.core.model.ChapterSidecar
import com.artur282.audilibros.core.model.SidecarUtterance

/**
 * Un párrafo del sidecar: su número `para` y sus frases en orden.
 */
data class ReadAlongParagraph(
    val index: Int,
    val utterances: List<SidecarUtterance>,
)

/**
 * Índice de búsqueda del read-along sobre las frases de un capítulo.
 *
 * Resuelve la frase activa de `currentPosition` por bisección sobre `startMs`
 * (los huecos resuelven a la frase anterior) y agrupa las frases en párrafos
 * para el resaltado a dos niveles.
 */
class ReadAlongIndex private constructor(
    private val utterances: List<SidecarUtterance>,
) {

    /** Número de frases del capítulo. */
    val size: Int get() = utterances.size

    /**
     * Índice 0-based de la frase activa en [positionMs]: la última cuyo
     * `startMs` no supera [positionMs]. Antes de la primera frase devuelve `0`
     * y después de la última, la última. Lanza [NoSuchElementException] si el
     * capítulo no tiene frases.
     */
    fun utteranceAt(positionMs: Long): Int {
        if (utterances.isEmpty()) {
            throw NoSuchElementException("No hay frases para resolver la posición $positionMs ms")
        }
        var low = 0
        var high = utterances.lastIndex
        var active = 0
        while (low <= high) {
            val middle = (low + high) ushr 1
            if (utterances[middle].startMs <= positionMs) {
                active = middle
                low = middle + 1
            } else {
                high = middle - 1
            }
        }
        return active
    }

    /**
     * Como [utteranceAt], pero devuelve `null` si [positionMs] cae antes de la
     * primera frase (o el capítulo está vacío): útil para no resaltar nada
     * cuando la posición aún no ha alcanzado el primer `startMs`.
     */
    fun activeIndexAt(positionMs: Long): Int? =
        if (utterances.isEmpty() || positionMs < utterances.first().startMs) {
            null
        } else {
            utteranceAt(positionMs)
        }

    /** `startMs` de la frase [index]; lanza [IndexOutOfBoundsException] si no existe. */
    fun startOf(index: Int): Long {
        checkIndex(index)
        return utterances[index].startMs
    }

    /** `endMs` de la frase [index]; lanza [IndexOutOfBoundsException] si no existe. */
    fun endOf(index: Int): Long {
        checkIndex(index)
        return utterances[index].endMs
    }

    /**
     * Frases agrupadas por rachas consecutivas del campo `para`: cada cambio
     * de `para` abre un párrafo nuevo conservando el orden de lectura.
     */
    fun paragraphs(): List<ReadAlongParagraph> {
        val paragraphIndices = mutableListOf<Int>()
        val groups = mutableListOf<MutableList<SidecarUtterance>>()
        for (utterance in utterances) {
            if (paragraphIndices.lastOrNull() != utterance.paragraphIndex) {
                paragraphIndices.add(utterance.paragraphIndex)
                groups.add(mutableListOf())
            }
            groups.last().add(utterance)
        }
        return paragraphIndices.mapIndexed { position, paragraphIndex ->
            ReadAlongParagraph(paragraphIndex, groups[position])
        }
    }

    private fun checkIndex(index: Int) {
        if (index !in utterances.indices) {
            throw IndexOutOfBoundsException("No hay frase $index (tamaño $size)")
        }
    }

    companion object {

        /**
         * Construye el índice validando las invariantes del orden de lectura:
         * `i` cuadra con la posición, `startMs` no retrocede y `endMs` no es
         * anterior a `startMs`. Un sidecar que las incumple está corrupto y
         * lanza [IllegalArgumentException] con contexto.
         */
        fun of(sidecar: ChapterSidecar): ReadAlongIndex {
            sidecar.utterances.forEachIndexed { position, utterance ->
                if (utterance.index != position) {
                    throw IllegalArgumentException(
                        "Utterance desordenado en la posición $position: i=${utterance.index}",
                    )
                }
                if (utterance.endMs < utterance.startMs) {
                    throw IllegalArgumentException(
                        "Utterance $position con endMs ${utterance.endMs} < startMs ${utterance.startMs}",
                    )
                }
                if (position > 0 && utterance.startMs < sidecar.utterances[position - 1].startMs) {
                    throw IllegalArgumentException(
                        "startMs retrocede en la posición $position: ${utterance.startMs} < " +
                            "${sidecar.utterances[position - 1].startMs}",
                    )
                }
            }
            return ReadAlongIndex(sidecar.utterances)
        }
    }
}
