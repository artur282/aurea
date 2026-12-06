package com.artur282.aurea.player

import com.artur282.aurea.core.readalong.ReadAlongParagraph

/**
 * `endMs` de la frase activa del read-along: la que resalta [activeIndex].
 *
 * Es lo que programa la opción «Fin de frase» del temporizador, para que la
 * pausa caiga al terminar la frase que suena y nunca a mitad de palabra.
 * Devuelve `null` sin sidecar, sin frase activa o sin tiempos conocidos
 * (`endMs` en 0): en esos casos la hoja deshabilita la opción y avisa.
 */
internal fun finDeFraseActiva(
    paragraphs: List<ReadAlongParagraph>,
    activeIndex: Int?,
): Long? {
    val index = activeIndex ?: return null
    return paragraphs
        .asSequence()
        .flatMap { paragraph -> paragraph.utterances }
        .firstOrNull { utterance -> utterance.index == index }
        ?.endMs
        ?.takeIf { endMs -> endMs > 0L }
}
