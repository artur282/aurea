package com.artur282.audilibros.playback

import com.artur282.audilibros.data.ChapterEntity
import com.artur282.audilibros.data.ConversionJobEntity
import com.artur282.audilibros.data.JobState
import com.artur282.audilibros.data.ProgressEntity

/**
 * Un capítulo reproducible de la cola: el índice de lectura, su título para la
 * notificación y las rutas publicadas del audio y su sidecar.
 *
 * `audioPath`/`sidecarPath` son la única verdad de las rutas
 * ([ConversionJobEntity]); no se reconstruyen a partir del `bookId`.
 */
data class QueuedChapter(
    val bookId: String,
    val chapterIndex: Int,
    val title: String,
    val audioPath: String,
    val sidecarPath: String,
)

/**
 * Cola de reproducción de un libro: sus capítulos `DONE` en orden de lectura y
 * el punto de reanudación que Media3 no persiste por sí solo.
 *
 * [startIndex] es la posición dentro de [chapters] (no el índice del capítulo)
 * porque los capítulos sin convertir no entran en la cola.
 */
data class PlaybackQueue(
    val bookId: String,
    val chapters: List<QueuedChapter>,
    val startIndex: Int,
    val startPositionMs: Long,
) {

    val isEmpty: Boolean get() = chapters.isEmpty()

    /**
     * ¿La cola contiene exactamente los mismos capítulos publicados que
     * [other]? El progreso y los estados intermedios cambian a cada escritura de
     * Room, pero la lista de items de Media3 sólo cambia cuando aparece o
     * desaparece un capítulo reproducible.
     */
    fun hasSameChaptersAs(other: PlaybackQueue): Boolean =
        chapters.map { it.identity } == other.chapters.map { it.identity }

    private val QueuedChapter.identity: ChapterIdentity
        get() = ChapterIdentity(bookId, chapterIndex, audioPath, sidecarPath)

    private data class ChapterIdentity(
        val bookId: String,
        val chapterIndex: Int,
        val audioPath: String,
        val sidecarPath: String,
    )

    companion object {

        /** Igual que [PlaybackQueueBuilder.of]; entrada documentada por el plan. */
        fun of(
            bookId: String,
            jobs: List<ConversionJobEntity>,
            chapters: List<ChapterEntity>,
            progress: ProgressEntity?,
        ): PlaybackQueue = PlaybackQueueBuilder.of(bookId, jobs, chapters, progress)
    }
}

/**
 * Construye la cola a partir de la cola de conversión, los capítulos y el
 * progreso guardado. Es JVM puro: no toca Media3 ni Android, de modo que el
 * mapeo de capítulos → items se prueba sin dispositivo.
 */
object PlaybackQueueBuilder {

    /**
     * Sólo entran capítulos `DONE` con audio y sidecar publicados, ordenados
     * por índice. El arranque sale del progreso cuando su capítulo sigue en la
     * cola; si no (capítulo no convertido, progreso viejo), empieza por el
     * primero en 0 ms. Un título ausente cae al número de capítulo.
     */
    fun of(
        bookId: String,
        jobs: List<ConversionJobEntity>,
        chapters: List<ChapterEntity>,
        progress: ProgressEntity?,
    ): PlaybackQueue {
        val titles = chapters.associate { it.index to it.title }
        val playable = jobs
            .asSequence()
            .filter { it.bookId == bookId && it.state == JobState.DONE }
            .sortedBy { it.chapterIndex }
            .mapNotNull { job ->
                val audioPath = job.audioPath ?: return@mapNotNull null
                val sidecarPath = job.sidecarPath ?: return@mapNotNull null
                QueuedChapter(
                    bookId = bookId,
                    chapterIndex = job.chapterIndex,
                    title = titles[job.chapterIndex] ?: "Capítulo ${job.chapterIndex + 1}",
                    audioPath = audioPath,
                    sidecarPath = sidecarPath,
                )
            }
            .toList()

        val resume = progress?.takeIf { saved -> playable.any { it.chapterIndex == saved.chapterIndex } }
        return PlaybackQueue(
            bookId = bookId,
            chapters = playable,
            startIndex = if (resume == null) 0 else playable.indexOfFirst { it.chapterIndex == resume.chapterIndex },
            startPositionMs = resume?.positionMs?.coerceAtLeast(0) ?: 0L,
        )
    }
}
