package com.artur282.audilibros.data

import kotlinx.coroutines.flow.Flow

/**
 * Fachada del punto de reanudación: el llamador pasa capítulo, frase y
 * posición, y el repositorio sella `updatedAt` con su reloj.
 *
 * @param clock fuente de milisegundos epoch; inyectable para los tests.
 */
class ProgressRepository(
    private val dao: ProgressDao,
    private val clock: () -> Long = System::currentTimeMillis,
) {

    fun observe(bookId: String): Flow<ProgressEntity?> = dao.observe(bookId)

    suspend fun find(bookId: String): ProgressEntity? = dao.find(bookId)

    /** Guarda el punto actual; una fila por libro, la anterior se reemplaza. */
    suspend fun save(
        bookId: String,
        chapterIndex: Int,
        sentenceIndex: Int,
        positionMs: Long,
        completed: Boolean = false,
    ) {
        dao.upsert(
            ProgressEntity(
                bookId = bookId,
                chapterIndex = chapterIndex,
                sentenceIndex = sentenceIndex,
                positionMs = positionMs,
                updatedAt = clock(),
                completed = completed,
            ),
        )
    }
}
