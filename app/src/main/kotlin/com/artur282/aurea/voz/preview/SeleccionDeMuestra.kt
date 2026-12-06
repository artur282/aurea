package com.artur282.aurea.voz.preview

import com.artur282.aurea.core.text.SentenceSegmenter
import com.artur282.aurea.core.text.TextNormalizer
import com.artur282.aurea.lector.CapituloDeLectura

/**
 * Elige las primeras frases no vacías de un capítulo para la muestra de voz.
 *
 * Normaliza cada párrafo y después lo segmenta, en el mismo orden que la
 * conversión ([com.artur282.aurea.conversion.EpubChapterSource]): así la
 * muestra sintetiza exactamente el tipo de texto que produciría la conversión
 * de ese capítulo.
 *
 * Devuelve como máximo [FRASES_MAXIMAS] frases completas, en orden de lectura.
 * Nunca recorta una frase ni parte una palabra; si el capítulo sólo tiene una
 * frase, devuelve esa. Los párrafos sin letras ni dígitos (separadores como
 * `***` o `—`) no aportan muestra.
 */
object SeleccionDeMuestra {

    /** Frases que se sintetizan como máximo en una muestra. */
    const val FRASES_MAXIMAS = 3

    /** Frases listas para sintetizar; vacía si el capítulo no tiene texto. */
    fun frases(capitulo: CapituloDeLectura?): List<String> {
        if (capitulo == null) return emptyList()
        val elegidas = mutableListOf<String>()
        for (parrafo in capitulo.paragraphs) {
            if (parrafo.none { it.isLetterOrDigit() }) continue
            val normalizado = TextNormalizer.normalize(parrafo)
            for (frase in SentenceSegmenter.split(normalizado)) {
                if (frase.isEmpty()) continue
                elegidas += frase
                if (elegidas.size == FRASES_MAXIMAS) return elegidas
            }
        }
        return elegidas
    }
}
