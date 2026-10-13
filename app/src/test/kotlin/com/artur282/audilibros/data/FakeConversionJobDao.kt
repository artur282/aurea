package com.artur282.audilibros.data

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update

/**
 * Doble en memoria de [ConversionJobDao] con las transiciones guardadas por
 * estado del DAO real: `markRunning` sólo acepta `PENDING`/`FAILED`,
 * `markDone`/`markFailed` sólo `RUNNING` y `retryFailed` devuelve a `PENDING`
 * los fallidos del libro. Cada cambio republica los trabajos del libro.
 *
 * La selección de candidatos a desalojo ([evictionCandidates]) reproduce en
 * Kotlin las reglas del SQL: sólo `DONE`, libro no anclado, sin marcador en el
 * capítulo y ya escuchado ([seedListening]). El SQL real se cubre con el test
 * instrumentado del DAO.
 */
internal class FakeConversionJobDao : ConversionJobDao {

    private val stored = MutableStateFlow<List<ConversionJobEntity>>(emptyList())

    private val pinnedBooks = mutableSetOf<String>()
    private val bookmarkedChapters = mutableSetOf<Pair<String, Int>>()
    private val listening = mutableMapOf<String, FakeListening>()
    private val bookTitles = mutableMapOf<String, String>()
    private val chapterTitles = mutableMapOf<Pair<String, Int>, String?>()

    val jobs: List<ConversionJobEntity> get() = stored.value

    fun seed(jobs: List<ConversionJobEntity>) {
        stored.value = stored.value + jobs
    }

    /** Título que el `JOIN` de [observeQueue] y [observeSummaries] publica. */
    fun seedBookTitle(bookId: String, title: String) {
        bookTitles[bookId] = title
    }

    /** Título del capítulo para el `LEFT JOIN` de [observeQueue]. */
    fun seedChapterTitle(bookId: String, chapterIndex: Int, title: String) {
        chapterTitles[bookId to chapterIndex] = title
    }


    /** Ancla [bookId]: sus capítulos quedan excluidos de los candidatos. */
    fun seedPinned(bookId: String) {
        pinnedBooks += bookId
    }

    /** Marca un capítulo: queda excluido de los candidatos. */
    fun seedBookmark(bookId: String, chapterIndex: Int) {
        bookmarkedChapters += bookId to chapterIndex
    }

    /**
     * Simula la fila de `progress` del libro: [chapterIndex] es el capítulo por
     * el que va la escucha; los anteriores cuentan como escuchados. Con
     * [completed] el libro entero se da por terminado.
     */
    fun seedListening(
        bookId: String,
        chapterIndex: Int,
        updatedAt: Long,
        completed: Boolean = false,
    ) {
        listening[bookId] = FakeListening(chapterIndex, updatedAt, completed)
    }

    override suspend fun evictionCandidates(): List<ConversionJobEntity> = stored.value
        .filter { it.state == JobState.DONE }
        .filterNot { it.bookId in pinnedBooks }
        .filterNot { (it.bookId to it.chapterIndex) in bookmarkedChapters }
        .filter { job ->
            val progreso = listening[job.bookId] ?: return@filter false
            progreso.completed || job.chapterIndex < progreso.chapterIndex
        }
        .sortedWith(
            compareBy(
                { listening.getValue(it.bookId).updatedAt },
                { it.bookId },
                { it.chapterIndex },
            ),
        )

    override fun observeJobsForBook(bookId: String): Flow<List<ConversionJobEntity>> =
        stored.map { todos -> todos.filter { it.bookId == bookId }.sortedBy { it.chapterIndex } }

    override fun observeQueue(): Flow<List<QueueRow>> = stored.map { todos ->
        todos
            .filter { it.state == JobState.RUNNING || it.state == JobState.PENDING }
            .sortedWith(
                compareBy(
                    { if (it.state == JobState.RUNNING) 0 else 1 },
                    { it.updatedAt },
                    { it.bookId },
                    { it.chapterIndex },
                ),
            )
            .map { job ->
                QueueRow(
                    bookId = job.bookId,
                    bookTitle = bookTitles[job.bookId] ?: job.bookId,
                    chapterIndex = job.chapterIndex,
                    chapterTitle = chapterTitles[job.bookId to job.chapterIndex],
                    state = job.state,
                    progress = job.progress,
                )
            }
    }

    override fun observeSummaries(): Flow<List<BookQueueSummary>> = stored.map { todos ->
        todos.groupBy { it.bookId }
            .map { (bookId, delLibro) ->
                BookQueueSummary(
                    bookId = bookId,
                    bookTitle = bookTitles[bookId] ?: bookId,
                    pending = delLibro.count { it.state == JobState.PENDING },
                    running = delLibro.count { it.state == JobState.RUNNING },
                    done = delLibro.count { it.state == JobState.DONE },
                    failed = delLibro.count { it.state == JobState.FAILED },
                    evicted = delLibro.count { it.state == JobState.EVICTED },
                )
            }
            .sortedWith(
                compareBy(
                    { it.activos == 0 },
                    { it.bookTitle.lowercase() },
                    { it.bookId },
                ),
            )
    }

    override suspend fun find(bookId: String, chapterIndex: Int): ConversionJobEntity? =
        stored.value.firstOrNull { it.bookId == bookId && it.chapterIndex == chapterIndex }

    override suspend fun findFirstByState(state: JobState): ConversionJobEntity? =
        findAllByState(state).firstOrNull()

    override suspend fun findAllByState(state: JobState): List<ConversionJobEntity> =
        stored.value
            .filter { it.state == state }
            .sortedWith(compareBy({ it.updatedAt }, { it.bookId }, { it.chapterIndex }))

    override suspend fun insertAll(jobs: List<ConversionJobEntity>) {
        stored.update { actuales ->
            actuales + jobs.filterNot { nuevo ->
                actuales.any { it.bookId == nuevo.bookId && it.chapterIndex == nuevo.chapterIndex }
            }
        }
    }

    override suspend fun markRunning(bookId: String, chapterIndex: Int, now: Long): Int =
        transicion(bookId, chapterIndex, now, acepta = { it in setOf(JobState.PENDING, JobState.FAILED) }) {
            it.copy(
                state = JobState.RUNNING,
                attempts = it.attempts + 1,
                progress = 0,
                error = null,
                updatedAt = now,
            )
        }

    override suspend fun updateProgress(
        bookId: String,
        chapterIndex: Int,
        progress: Int,
        now: Long,
    ): Int = transicion(bookId, chapterIndex, now, acepta = { it == JobState.RUNNING }) {
        it.copy(progress = progress, updatedAt = now)
    }

    override suspend fun markDone(
        bookId: String,
        chapterIndex: Int,
        audioPath: String,
        sidecarPath: String,
        now: Long,
    ): Int = transicion(bookId, chapterIndex, now, acepta = { it == JobState.RUNNING }) {
        it.copy(
            state = JobState.DONE,
            progress = 100,
            error = null,
            audioPath = audioPath,
            sidecarPath = sidecarPath,
            updatedAt = now,
        )
    }

    override suspend fun markFailed(
        bookId: String,
        chapterIndex: Int,
        error: String,
        now: Long,
    ): Int = transicion(bookId, chapterIndex, now, acepta = { it == JobState.RUNNING }) {
        it.copy(state = JobState.FAILED, error = error, updatedAt = now)
    }

    override suspend fun resetToPending(bookId: String, chapterIndex: Int, now: Long): Int =
        transicion(bookId, chapterIndex, now, acepta = { it == JobState.RUNNING }) {
            it.copy(state = JobState.PENDING, progress = 0, updatedAt = now)
        }

    override suspend fun retryFailed(bookId: String, now: Long): Int {
        val fallidos = stored.value.filter { it.bookId == bookId && it.state == JobState.FAILED }
        if (fallidos.isEmpty()) return 0
        stored.update { actuales ->
            actuales.map { job ->
                if (job.bookId == bookId && job.state == JobState.FAILED) {
                    job.copy(state = JobState.PENDING, progress = 0, error = null, updatedAt = now)
                } else {
                    job
                }
            }
        }
        return fallidos.size
    }

    override suspend fun markEvicted(bookId: String, chapterIndex: Int, now: Long): Int =
        transicion(bookId, chapterIndex, now, acepta = { it == JobState.DONE }) {
            it.copy(
                state = JobState.EVICTED,
                progress = 0,
                error = null,
                audioPath = null,
                sidecarPath = null,
                updatedAt = now,
            )
        }

    override suspend fun requeueEvicted(bookId: String, now: Long): Int {
        val liberados = stored.value.filter { it.bookId == bookId && it.state == JobState.EVICTED }
        if (liberados.isEmpty()) return 0
        stored.update { actuales ->
            actuales.map { job ->
                if (job.bookId == bookId && job.state == JobState.EVICTED) {
                    job.copy(
                        state = JobState.PENDING,
                        progress = 0,
                        error = null,
                        audioPath = null,
                        sidecarPath = null,
                        updatedAt = now,
                    )
                } else {
                    job
                }
            }
        }
        return liberados.size
    }

    override suspend fun resetState(from: JobState, to: JobState, now: Long): Int {
        val afectados = stored.value.count { it.state == from }
        stored.update { actuales ->
            actuales.map { if (it.state == from) it.copy(state = to, progress = 0, updatedAt = now) else it }
        }
        return afectados
    }

    private fun transicion(
        bookId: String,
        chapterIndex: Int,
        now: Long,
        acepta: (JobState) -> Boolean,
        cambio: (ConversionJobEntity) -> ConversionJobEntity,
    ): Int {
        val job = stored.value.firstOrNull { it.bookId == bookId && it.chapterIndex == chapterIndex }
        if (job == null || !acepta(job.state)) return 0
        stored.update { actuales ->
            actuales.map { if (it.bookId == bookId && it.chapterIndex == chapterIndex) cambio(it) else it }
        }
        return 1
    }
}

/** Fila de `progress` simulada: dónde va la escucha del libro y cuándo. */
private data class FakeListening(
    val chapterIndex: Int,
    val updatedAt: Long,
    val completed: Boolean,
)
