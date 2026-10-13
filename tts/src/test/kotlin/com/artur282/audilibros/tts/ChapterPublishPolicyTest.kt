package com.artur282.audilibros.tts

import kotlin.test.assertFailsWith
import kotlin.test.assertTrue
import org.junit.Test

/**
 * Decisión de publicación de un capítulo: sin frases o sin muestras no hay
 * audio que publicar. Es la guardia que impide que una página de título o un
 * separador acabe como capítulo `DONE` con 0:00.
 */
class ChapterPublishPolicyTest {

    @Test
    fun `un capitulo sin frases no se publica y se marca sin texto`() {
        val error = assertFailsWith<EmptyChapterException> {
            ChapterPublishPolicy.requirePublishable(
                chapterIndex = 5,
                utteranceCount = 0,
                totalSamples = 0,
            )
        }
        assertTrue(
            error.message!!.contains("sin texto"),
            "El motivo debe ser explícito: ${error.message}",
        )
    }

    @Test
    fun `un capitulo con frases pero cero muestras no se publica`() {
        assertFailsWith<ZeroSampleAudioException> {
            ChapterPublishPolicy.requirePublishable(
                chapterIndex = 5,
                utteranceCount = 1,
                totalSamples = 0,
            )
        }
    }

    @Test
    fun `un capitulo con frases y muestras se publica`() {
        ChapterPublishPolicy.requirePublishable(
            chapterIndex = 5,
            utteranceCount = 1,
            totalSamples = 42,
        )
    }
}
