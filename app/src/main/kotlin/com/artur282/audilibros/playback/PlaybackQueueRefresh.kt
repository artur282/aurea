package com.artur282.audilibros.playback

/**
 * Plan de refresco de la cola cuando Room publica trabajos nuevos con el
 * reproductor abierto. Es puro para poder probarlo en JVM: [PlaybackConnection]
 * sólo aplica el resultado sobre Media3.
 */
object PlaybackQueueRefresh {

    /**
     * @property startIndex índice dentro de [PlaybackQueue.chapters] por el que
     *   continuar.
     * @property startPositionMs posición dentro del capítulo de arranque.
     * @property playWhenReady `true` si tras refrescar debe sonar: seguía
     *   sonando o el usuario abrió el reproductor cuando aún no había nada.
     */
    data class Plan(
        val startIndex: Int,
        val startPositionMs: Long,
        val playWhenReady: Boolean,
    )

    /**
     * Conserva el capítulo y la posición actuales si siguen en la cola nueva;
     * si el capítulo actual ya no es reproducible, arranca donde diga la cola
     * (su progreso o su primer capítulo).
     */
    fun plan(
        updated: PlaybackQueue,
        currentChapterIndex: Int?,
        currentPositionMs: Long,
        wasPlaying: Boolean,
        hadMedia: Boolean,
    ): Plan {
        val sameChapter = currentChapterIndex
            ?.let { index -> updated.chapters.indexOfFirst { it.chapterIndex == index } }
            ?.takeIf { it >= 0 }
        return Plan(
            startIndex = sameChapter ?: updated.startIndex,
            startPositionMs = if (sameChapter == null) 0L else currentPositionMs.coerceAtLeast(0),
            playWhenReady = wasPlaying || !hadMedia,
        )
    }
}
