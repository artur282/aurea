package com.artur282.audilibros.tts

import com.artur282.audilibros.tts.ChapterPublishPolicy.EMPTY_CHAPTER_REASON

/**
 * El capítulo no tiene frases sintetizables: portadas, páginas de título,
 * separadores o anexos sin letra ni dígito. Nunca se publica como `DONE`.
 */
class EmptyChapterException(message: String) : IllegalStateException(message)

/**
 * La conversión no produjo ninguna muestra de audio. Publicar un Ogg sin
 * muestras daría un capítulo "listo" que no suena; se rechaza y se limpian los
 * ficheros parciales.
 */
class ZeroSampleAudioException(message: String) : IllegalStateException(message)

/**
 * Guardia de publicación de [ChapterConverter], pura para poder probarla en
 * JVM: un capítulo sólo se publica si tiene al menos una frase y al menos una
 * muestra sintetizada.
 */
object ChapterPublishPolicy {

    /** Motivo estable que ve la UI en las filas `FAILED` de capítulos sin texto. */
    const val EMPTY_CHAPTER_REASON = "sin texto"

    /**
     * @throws EmptyChapterException si no hay frases que sintetizar.
     * @throws ZeroSampleAudioException si no se produjo ninguna muestra.
     */
    fun requirePublishable(chapterIndex: Int, utteranceCount: Int, totalSamples: Long) {
        requireUtterances(chapterIndex, utteranceCount)
        requireAudio(chapterIndex, totalSamples)
    }

    /** @throws EmptyChapterException si [utteranceCount] es cero. */
    fun requireUtterances(chapterIndex: Int, utteranceCount: Int) {
        if (utteranceCount == 0) {
            throw EmptyChapterException(
                "$EMPTY_CHAPTER_REASON: el capítulo $chapterIndex no tiene frases sintetizables",
            )
        }
    }

    /** @throws ZeroSampleAudioException si [totalSamples] no es positivo. */
    fun requireAudio(chapterIndex: Int, totalSamples: Long) {
        if (totalSamples <= 0L) {
            throw ZeroSampleAudioException(
                "audio vacío: el capítulo $chapterIndex no produjo ninguna muestra",
            )
        }
    }
}
