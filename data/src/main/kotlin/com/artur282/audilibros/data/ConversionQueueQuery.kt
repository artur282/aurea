package com.artur282.audilibros.data

/**
 * Una fila de la cola global de conversión: el trabajo activo de un capítulo
 * con los títulos que pinta la pantalla, resueltos por `JOIN` en SQL.
 *
 * @property chapterTitle `null` si el capítulo nunca declaró título.
 * @property progress porcentaje honesto 0..100; sólo tiene sentido en
 *   `RUNNING` (en `PENDING` siempre es 0).
 */
data class QueueRow(
    val bookId: String,
    val bookTitle: String,
    val chapterIndex: Int,
    val chapterTitle: String?,
    val state: JobState,
    val progress: Int,
)

/**
 * Recuento de capítulos de un libro por estado, agregado en SQL (`GROUP BY`).
 * Es lo que la cola global necesita para pintar el progreso por libro sin
 * traerse todos los trabajos.
 *
 * @property total capítulos con trabajo en la cola (en cualquier estado).
 */
data class BookQueueSummary(
    val bookId: String,
    val bookTitle: String,
    val pending: Int,
    val running: Int,
    val done: Int,
    val failed: Int,
    val evicted: Int,
) {

    /** Capítulos con trabajo en la cola. */
    val total: Int get() = pending + running + done + failed + evicted

    /** Capítulos pendientes o convirtiéndose: la cola sigue trabajando. */
    val activos: Int get() = pending + running

    /** Todos los capítulos con audio publicado: no queda nada por hacer. */
    val completado: Boolean
        get() = total > 0 && activos == 0 && failed == 0 && evicted == 0

    /** Porcentaje de capítulos terminados, 0 si aún no hay trabajo. */
    val porcentaje: Int get() = if (total == 0) 0 else done * 100 / total
}
