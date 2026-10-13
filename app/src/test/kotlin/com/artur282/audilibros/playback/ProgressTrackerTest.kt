package com.artur282.audilibros.playback

import com.artur282.audilibros.core.model.ChapterSidecar
import com.artur282.audilibros.core.model.SidecarUtterance
import com.artur282.audilibros.core.readalong.ReadAlongIndex
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Contrato de [ProgressTracker]: la frase que se guarda en Room sale del sidecar
 * del capítulo y la cadencia de guardado es fija ([ProgressTracker.SAVE_INTERVAL_MS]).
 */
class ProgressTrackerTest {

    private val tracker = ProgressTracker()

    @Test
    fun `sin sidecar la frase guardada es la primera`() {
        assertEquals(0, tracker.sentenceIndexAt(index = null, positionMs = 3_000))
    }

    @Test
    fun `antes del primer start la frase es la primera`() {
        assertEquals(0, tracker.sentenceIndexAt(indice(), positionMs = 999))
    }

    @Test
    fun `en el start exacto empieza su frase`() {
        assertEquals(1, tracker.sentenceIndexAt(indice(), positionMs = 1_000))
    }

    @Test
    fun `en un hueco sigue la frase anterior`() {
        assertEquals(1, tracker.sentenceIndexAt(indice(), positionMs = 2_500))
    }

    @Test
    fun `despues de la ultima queda la ultima`() {
        assertEquals(2, tracker.sentenceIndexAt(indice(), positionMs = 9_999))
    }

    @Test
    fun `una posicion negativa cae en la primera frase`() {
        assertEquals(0, tracker.sentenceIndexAt(indice(), positionMs = -100))
    }

    @Test
    fun `toca guardar cada cinco segundos`() {
        assertTrue(tracker.isDue(lastSavedAtMs = null, nowMs = 1_000))
        assertFalse(tracker.isDue(lastSavedAtMs = 1_000, nowMs = 5_999))
        assertTrue(tracker.isDue(lastSavedAtMs = 1_000, nowMs = 6_000))
        assertTrue(tracker.isDue(lastSavedAtMs = 1_000, nowMs = 9_000))
    }

    @Test
    fun `el intervalo de guardado es de cinco segundos`() {
        assertEquals(5_000L, ProgressTracker.SAVE_INTERVAL_MS)
    }

    private fun indice() = ReadAlongIndex.of(
        ChapterSidecar(
            chapter = 0,
            durationMs = 5_000,
            voice = "voz",
            utterances = listOf(
                frase(0, 0, 500),
                frase(1, 1_000, 1_500),
                frase(2, 3_000, 3_500),
            ),
        ),
    )

    private fun frase(index: Int, startMs: Long, endMs: Long) = SidecarUtterance(
        index = index,
        paragraphIndex = 0,
        startMs = startMs,
        endMs = endMs,
        text = "frase $index",
        charStart = index * 10,
        charEnd = index * 10 + 9,
    )
}
