package com.artur282.audilibros.playback

import com.artur282.audilibros.core.readalong.ReadAlongIndex

/**
 * Reglas de guardado del progreso, sin IO: traduce la posición del reproductor
 * a la frase del sidecar que Room guarda como `sentenceIndex` y decide si toca
 * persistir.
 *
 * Media3 no persiste la posición; el punto de reanudación sale de
 * `ProgressEntity`, y esta clase concentra esa conversión para que el servicio
 * y sus tests compartan una única regla.
 */
class ProgressTracker {

    /**
     * Frase activa en [positionMs] según el [index] del capítulo: la última
     * cuyo `startMs` no supera la posición. Sin sidecar (o con una posición
     * anterior a la primera frase) la frase guardada es la 0.
     */
    fun sentenceIndexAt(index: ReadAlongIndex?, positionMs: Long): Int {
        val position = positionMs.coerceAtLeast(0)
        return index?.activeIndexAt(position) ?: 0
    }

    /**
     * `true` si nunca se guardó o si pasó [SAVE_INTERVAL_MS] desde el último
     * guardado con marca [lastSavedAtMs].
     */
    fun isDue(lastSavedAtMs: Long?, nowMs: Long): Boolean =
        lastSavedAtMs == null || nowMs - lastSavedAtMs >= SAVE_INTERVAL_MS

    companion object {
        /** Cadencia del guardado periódico mientras suena el audio. */
        const val SAVE_INTERVAL_MS = 5_000L
    }
}
