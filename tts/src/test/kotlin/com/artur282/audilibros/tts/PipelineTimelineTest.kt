package com.artur282.audilibros.tts

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

/**
 * Tests JVM de [PipelineTimeline]: la aritmética frames→ms del pipeline, sin
 * `android.*` de por medio. Es la base del log de huecos: los arranques/fines
 * de frase son acumulados (`sum(frames) * 1000 / sampleRate`) y el silencio
 * real insertado por una síntesis lenta desplaza el timeline audible.
 */
class PipelineTimelineTest {

    @Test
    fun `acumula frames y los convierte a milisegundos`() {
        val timeline = PipelineTimeline(SAMPLE_RATE)

        val primera = timeline.addFrames(SAMPLE_RATE)
        val segunda = timeline.addFrames(SAMPLE_RATE / 2)

        assertEquals(0, primera.startMs)
        assertEquals(1_000, primera.endMs)
        assertEquals(0, primera.gapMs)
        assertEquals(1_000, segunda.startMs)
        assertEquals(1_500, segunda.endMs)
        assertEquals(0, segunda.gapMs)
        assertEquals(SAMPLE_RATE * 3L / 2, timeline.frames)
        assertEquals(1_500, timeline.timelineMs)
    }

    @Test
    fun `los frames cero no avanzan el timeline ni dejan hueco`() {
        val timeline = PipelineTimeline(SAMPLE_RATE)

        val vacia = timeline.addFrames(0)

        assertEquals(0, vacia.startMs)
        assertEquals(0, vacia.endMs)
        assertEquals(0, vacia.gapMs)
        assertEquals(0, timeline.frames)
        assertEquals(0, timeline.timelineMs)

        val real = timeline.addFrames(SAMPLE_RATE)
        assertEquals(0, real.startMs)
        assertEquals(1_000, real.endMs)
    }

    @Test
    fun `rechaza un sampleRate distinto al del timeline`() {
        val timeline = PipelineTimeline(SAMPLE_RATE)

        val error = assertFailsWith<IllegalArgumentException> {
            timeline.addFrames(100, frameSampleRate = SAMPLE_RATE * 2)
        }

        assertTrue(error.message.orEmpty().contains(SAMPLE_RATE.toString()))
        assertTrue(error.message.orEmpty().contains((SAMPLE_RATE * 2).toString()))
        assertEquals(0, timeline.frames)
    }

    @Test
    fun `el silencio insertado desplaza el arranque de la frase siguiente`() {
        val timeline = PipelineTimeline(SAMPLE_RATE)
        timeline.addFrames(SAMPLE_RATE)

        timeline.addGap(250)
        val siguiente = timeline.addFrames(SAMPLE_RATE)

        assertEquals(1_250, siguiente.startMs)
        assertEquals(2_250, siguiente.endMs)
        assertEquals(250, siguiente.gapMs)
        assertEquals(2_250, timeline.timelineMs)
        assertEquals(SAMPLE_RATE * 2L, timeline.frames)
    }

    @Test
    fun `rechaza un sampleRate no positivo`() {
        assertFailsWith<IllegalArgumentException> { PipelineTimeline(0) }
        assertFailsWith<IllegalArgumentException> { PipelineTimeline(-1) }
    }

    private companion object {
        const val SAMPLE_RATE = 22_050
    }
}
