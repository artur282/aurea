package com.artur282.audilibros.data

import kotlinx.coroutines.flow.Flow

/**
 * Fachada de la cola de conversión para el resto de la app: construye las
 * entidades, sella las marcas de tiempo y valida el progreso, de modo que el
 * Worker (fase 3) y la UI no manejen filas a mano.
 *
 * @param clock fuente de milisegundos epoch; inyectable para los tests.
 */
class ConversionJobRepository(
    private val dao: ConversionJobDao,
    private val clock: () -> Long = System::currentTimeMillis,
) {

    fun observeJobsForBook(bookId: String): Flow<List<ConversionJobEntity>> =
        dao.observeJobsForBook(bookId)

    /** Cola global de trabajos activos, con títulos y orden de cola. */
    fun observeQueue(): Flow<List<QueueRow>> = dao.observeQueue()

    /** Resumen por libro (pendientes, en curso, hechos, fallidos y liberados). */
    fun observeSummaries(): Flow<List<BookQueueSummary>> = dao.observeSummaries()

    suspend fun find(bookId: String, chapterIndex: Int): ConversionJobEntity? =
        dao.find(bookId, chapterIndex)

    /** Encola un capítulo; si ya tiene trabajo (hecho o no), no lo pisa. */
    suspend fun enqueue(bookId: String, chapterIndex: Int) {
        enqueueAll(bookId, listOf(chapterIndex))
    }

    /** Encola un libro entero; los trabajos ya existentes se dejan intactos. */
    suspend fun enqueueAll(bookId: String, chapterIndices: List<Int>) {
        if (chapterIndices.isEmpty()) return
        val updatedAt = clock()
        dao.insertAll(
            chapterIndices.map { chapterIndex ->
                ConversionJobEntity(
                    bookId = bookId,
                    chapterIndex = chapterIndex,
                    updatedAt = updatedAt,
                )
            },
        )
    }

    /** Siguiente capítulo pendiente, el más antiguo primero. */
    suspend fun nextPending(): ConversionJobEntity? = dao.findFirstByState(JobState.PENDING)

    /** Todos los capítulos pendientes, en orden de cola (el más antiguo primero). */
    suspend fun pendingJobs(): List<ConversionJobEntity> = dao.findAllByState(JobState.PENDING)

    suspend fun markRunning(bookId: String, chapterIndex: Int): Int =
        dao.markRunning(bookId, chapterIndex, clock())

    /**
     * Guarda el progreso honesto del capítulo.
     *
     * @param progress porcentaje 0..100.
     * @throws IllegalArgumentException si [progress] cae fuera de 0..100.
     */
    suspend fun markProgress(bookId: String, chapterIndex: Int, progress: Int): Int {
        require(progress in PROGRESS_RANGE) {
            "El progreso de $bookId/$chapterIndex es un porcentaje 0..100: $progress"
        }
        return dao.updateProgress(bookId, chapterIndex, progress, clock())
    }

    suspend fun markDone(
        bookId: String,
        chapterIndex: Int,
        audioPath: String,
        sidecarPath: String,
    ): Int = dao.markDone(bookId, chapterIndex, audioPath, sidecarPath, clock())

    suspend fun markFailed(bookId: String, chapterIndex: Int, error: String): Int =
        dao.markFailed(bookId, chapterIndex, error, clock())

    /**
     * Devuelve a `PENDING` un capítulo `RUNNING` (parada o cancelación) sin
     * tocar el resto del libro. Devuelve 0 si ya no estaba `RUNNING`.
     */
    suspend fun markPending(bookId: String, chapterIndex: Int): Int =
        dao.resetToPending(bookId, chapterIndex, clock())

    /**
     * Reintento explícito: devuelve a `PENDING` los capítulos `FAILED` del
     * libro, con error y progreso limpios. Es el camino que hace retomables los
     * fallos para la cola, que sólo encola `PENDING`.
     */
    suspend fun retryFailed(bookId: String): Int = dao.retryFailed(bookId, clock())

    /**
     * Al arrancar la app: los capítulos que quedaron `RUNNING` al morir el
     * proceso vuelven a `PENDING` (con progreso a cero: se reconvierten enteros).
     */
    suspend fun recoverInterruptedJobs(): Int =
        dao.resetState(JobState.RUNNING, JobState.PENDING, clock())

    /**
     * Candidatos a desalojo, de menos a más recientemente escuchado (LRU). El
     * SQL ya excluye libros anclados, capítulos con marcador y lo no escuchado.
     */
    suspend fun evictionCandidates(): List<ConversionJobEntity> = dao.evictionCandidates()

    /** Marca `EVICTED` el capítulo `DONE` y limpia sus rutas (audio ya borrado). */
    suspend fun markEvicted(bookId: String, chapterIndex: Int): Int =
        dao.markEvicted(bookId, chapterIndex, clock())

    /** Devuelve a `PENDING` los capítulos `EVICTED` del libro para reconvertirlos. */
    suspend fun requeueEvicted(bookId: String): Int = dao.requeueEvicted(bookId, clock())

    private companion object {
        val PROGRESS_RANGE = 0..100
    }
}
