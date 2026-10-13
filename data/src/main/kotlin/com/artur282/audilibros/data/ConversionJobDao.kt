package com.artur282.audilibros.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

/**
 * Acceso a la cola de conversión (ARQUITECTURA.md §7).
 *
 * Las transiciones son `UPDATE` dirigidos por clave y **guardados por estado**:
 * el Worker nunca reescribe la fila entera y una transición sólo se aplica si
 * el trabajo está en el estado que la permite. Así un `markDone` que llegue
 * después de un `markFailed` no puede resucitar campos viejos, un segundo
 * `markRunning` no puede elegir dos veces el mismo capítulo y un progreso
 * tardío no puede pisar un trabajo ya terminado.
 */
@Dao
interface ConversionJobDao {

    /** Trabajos de un libro, en orden de capítulo, para la UI de conversión. */
    @Query("SELECT * FROM conversion_jobs WHERE bookId = :bookId ORDER BY chapterIndex ASC")
    fun observeJobsForBook(bookId: String): Flow<List<ConversionJobEntity>>

    /**
     * Cola global: los trabajos activos de todos los libros con sus títulos
     * (el libro por `JOIN`; el capítulo por `LEFT JOIN`, que puede no tener
     * título). El `RUNNING` va primero (lo que suena ahora) y después los
     * `PENDING` por antigüedad, que es el orden real de la cola.
     */
    @Query(
        """
        SELECT j.bookId AS bookId, b.title AS bookTitle, j.chapterIndex AS chapterIndex,
               c.title AS chapterTitle, j.state AS state, j.progress AS progress
        FROM conversion_jobs j
        INNER JOIN books b ON b.id = j.bookId
        LEFT JOIN chapters c ON c.bookId = j.bookId AND c."index" = j.chapterIndex
        WHERE j.state IN ('RUNNING', 'PENDING')
        ORDER BY CASE j.state WHEN 'RUNNING' THEN 0 ELSE 1 END,
                 j.updatedAt ASC, j.bookId ASC, j.chapterIndex ASC
        """,
    )
    fun observeQueue(): Flow<List<QueueRow>>

    /**
     * Resumen por libro de todos sus trabajos: los libros con algo activo van
     * primero y, a igualdad, por título. Los capítulos `DONE`/`FAILED`/
     * `EVICTED` también cuentan: son lo que explica el progreso y las acciones
     * de la cola.
     */
    @Query(
        """
        SELECT b.id AS bookId, b.title AS bookTitle,
               COUNT(CASE WHEN j.state = 'PENDING' THEN 1 END) AS pending,
               COUNT(CASE WHEN j.state = 'RUNNING' THEN 1 END) AS running,
               COUNT(CASE WHEN j.state = 'DONE' THEN 1 END) AS done,
               COUNT(CASE WHEN j.state = 'FAILED' THEN 1 END) AS failed,
               COUNT(CASE WHEN j.state = 'EVICTED' THEN 1 END) AS evicted
        FROM conversion_jobs j
        INNER JOIN books b ON b.id = j.bookId
        GROUP BY j.bookId, b.title
        ORDER BY (SUM(CASE WHEN j.state IN ('RUNNING', 'PENDING') THEN 1 ELSE 0 END) = 0) ASC,
                 b.title COLLATE NOCASE ASC, j.bookId ASC
        """,
    )
    fun observeSummaries(): Flow<List<BookQueueSummary>>

    @Query(
        "SELECT * FROM conversion_jobs WHERE bookId = :bookId AND chapterIndex = :chapterIndex",
    )
    suspend fun find(bookId: String, chapterIndex: Int): ConversionJobEntity?

    /**
     * Primer trabajo en [state], el más antiguo primero: el orden de llegada a
     * la cola decide, no el índice del capítulo.
     */
    @Query(
        """
        SELECT * FROM conversion_jobs WHERE state = :state
        ORDER BY updatedAt ASC, bookId ASC, chapterIndex ASC
        LIMIT 1
        """,
    )
    suspend fun findFirstByState(state: JobState): ConversionJobEntity?

    /** Todos los trabajos en [state], en el mismo orden de cola que [findFirstByState]. */
    @Query(
        """
        SELECT * FROM conversion_jobs WHERE state = :state
        ORDER BY updatedAt ASC, bookId ASC, chapterIndex ASC
        """,
    )
    suspend fun findAllByState(state: JobState): List<ConversionJobEntity>

    /** Alta de trabajos; los capítulos ya existentes se dejan intactos. */
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertAll(jobs: List<ConversionJobEntity>)

    /**
     * Arranca un intento: `attempts + 1`, progreso a cero y error limpio.
     *
     * Sólo acepta `PENDING` (primer intento) y `FAILED` (reintento explícito):
     * un capítulo `RUNNING` ya está siendo convertido por otro Worker y uno
     * `DONE` no se reconvierte. Devuelve 0 si la guardia rechazó la transición.
     */
    @Query(
        """
        UPDATE conversion_jobs
        SET state = 'RUNNING', attempts = attempts + 1, progress = 0, error = NULL,
            updatedAt = :now
        WHERE bookId = :bookId AND chapterIndex = :chapterIndex
          AND state IN ('PENDING', 'FAILED')
        """,
    )
    suspend fun markRunning(bookId: String, chapterIndex: Int, now: Long): Int

    /**
     * Guarda el progreso honesto mientras el capítulo se convierte; sólo tiene
     * sentido en `RUNNING`, así que un aviso tardío no toca un trabajo ya
     * terminado o devuelto a la cola.
     */
    @Query(
        """
        UPDATE conversion_jobs SET progress = :progress, updatedAt = :now
        WHERE bookId = :bookId AND chapterIndex = :chapterIndex AND state = 'RUNNING'
        """,
    )
    suspend fun updateProgress(bookId: String, chapterIndex: Int, progress: Int, now: Long): Int

    /**
     * Publicación completa: estado, rutas de audio/sidecar y progreso al 100.
     * Sólo se publica si el capítulo sigue `RUNNING`: un `markDone` posterior a
     * una cancelación no puede resucitar el capítulo.
     */
    @Query(
        """
        UPDATE conversion_jobs
        SET state = 'DONE', progress = 100, error = NULL,
            audioPath = :audioPath, sidecarPath = :sidecarPath, updatedAt = :now
        WHERE bookId = :bookId AND chapterIndex = :chapterIndex AND state = 'RUNNING'
        """,
    )
    suspend fun markDone(
        bookId: String,
        chapterIndex: Int,
        audioPath: String,
        sidecarPath: String,
        now: Long,
    ): Int

    /** Sólo un capítulo `RUNNING` puede fallar; un fallo tardío no pisa nada. */
    @Query(
        """
        UPDATE conversion_jobs SET state = 'FAILED', error = :error, updatedAt = :now
        WHERE bookId = :bookId AND chapterIndex = :chapterIndex AND state = 'RUNNING'
        """,
    )
    suspend fun markFailed(bookId: String, chapterIndex: Int, error: String, now: Long): Int

    /**
     * Devuelve a `PENDING` un capítulo `RUNNING` concreto (parada o
     * cancelación), sin tocar los demás capítulos del libro. El progreso vuelve
     * a cero porque el capítulo se reconvierte entero.
     */
    @Query(
        """
        UPDATE conversion_jobs SET state = 'PENDING', progress = 0, updatedAt = :now
        WHERE bookId = :bookId AND chapterIndex = :chapterIndex AND state = 'RUNNING'
        """,
    )
    suspend fun resetToPending(bookId: String, chapterIndex: Int, now: Long): Int

    /**
     * Reintento explícito de un libro: todos sus capítulos `FAILED` vuelven a
     * `PENDING` con el error y el progreso limpios porque se reconvierten
     * enteros. Es lo que hace retomables los fallos; los capítulos en cualquier
     * otro estado no se tocan.
     */
    @Query(
        """
        UPDATE conversion_jobs
        SET state = 'PENDING', progress = 0, error = NULL, updatedAt = :now
        WHERE bookId = :bookId AND state = 'FAILED'
        """,
    )
    suspend fun retryFailed(bookId: String, now: Long): Int

    /**
     * Transición en bloque; el arranque la usa para devolver a `PENDING` los
     * capítulos que quedaron `RUNNING` al morir el proceso. El progreso vuelve a
     * cero porque el capítulo se reconvierte entero.
     */
    @Query(
        """
        UPDATE conversion_jobs SET state = :to, progress = 0, updatedAt = :now
        WHERE state = :from
        """,
    )
    suspend fun resetState(from: JobState, to: JobState, now: Long): Int

    /**
     * Capítulos candidatos a desalojo, ordenados de menos a más reciente (LRU
     * por `progress.updatedAt`): audio ya escuchado que puede volver a
     * convertirse.
     *
     * Se excluyen los libros anclados (`books.pinned`), los capítulos con
     * marcador y lo que no se terminó de escuchar. Se considera escuchado el
     * capítulo cuyo índice quedó atrás en el progreso, el que el libro tiene
     * por terminado o el que está a menos del 10 % de su final. El capítulo que
     * suena no se filtra a propósito: lo protege la capa que llama (el
     * ViewModel), que es quien conoce el estado del reproductor.
     */
    @Query(
        """
        SELECT j.* FROM conversion_jobs j
        INNER JOIN books b ON b.id = j.bookId
        INNER JOIN progress p ON p.bookId = j.bookId
        LEFT JOIN chapters c ON c.bookId = j.bookId AND c."index" = j.chapterIndex
        WHERE j.state = 'DONE'
          AND b.pinned = 0
          AND NOT EXISTS (
              SELECT 1 FROM bookmarks m
              WHERE m.bookId = j.bookId AND m.chapterIndex = j.chapterIndex
          )
          AND (
              p.completed = 1
              OR j.chapterIndex < p.chapterIndex
              OR (
                  j.chapterIndex = p.chapterIndex
                  AND c.durationMs IS NOT NULL
                  AND p.positionMs >= c.durationMs * 9 / 10
              )
          )
        ORDER BY p.updatedAt ASC, j.bookId ASC, j.chapterIndex ASC
        """,
    )
    suspend fun evictionCandidates(): List<ConversionJobEntity>

    /**
     * Marca un capítulo `DONE` como `EVICTED` y limpia sus rutas: el audio y el
     * sidecar ya no existen en disco, pero la fila conserva el capítulo para
     * poder reconvertirlo. Devuelve 0 si ya no estaba `DONE`.
     */
    @Query(
        """
        UPDATE conversion_jobs
        SET state = 'EVICTED', progress = 0, error = NULL,
            audioPath = NULL, sidecarPath = NULL, updatedAt = :now
        WHERE bookId = :bookId AND chapterIndex = :chapterIndex AND state = 'DONE'
        """,
    )
    suspend fun markEvicted(bookId: String, chapterIndex: Int, now: Long): Int

    /**
     * Reencola los capítulos `EVICTED` de un libro: vuelven a `PENDING` para
     * que la cola los reconvierta. Sólo toca `EVICTED`; un `DONE` conserva su
     * audio y un `FAILED` se reintenta por su propio camino.
     */
    @Query(
        """
        UPDATE conversion_jobs
        SET state = 'PENDING', progress = 0, error = NULL,
            audioPath = NULL, sidecarPath = NULL, updatedAt = :now
        WHERE bookId = :bookId AND state = 'EVICTED'
        """,
    )
    suspend fun requeueEvicted(bookId: String, now: Long): Int
}
