package com.artur282.audilibros.data

import kotlinx.coroutines.flow.Flow

/**
 * Fachada de los capítulos de un libro: sólo lectura ordenada y altas/borrados
 * en bloque. El estado de conversión se consulta por [ConversionJobRepository].
 */
class ChapterRepository(private val dao: ChapterDao) {

    fun observeForBook(bookId: String): Flow<List<ChapterEntity>> = dao.observeForBook(bookId)

    suspend fun forBook(bookId: String): List<ChapterEntity> = dao.forBook(bookId)

    suspend fun insertAll(chapters: List<ChapterEntity>) = dao.insertAll(chapters)

    /** Persiste la duración publicada del audio; 0 si el capítulo no existe. */
    suspend fun setDuration(bookId: String, chapterIndex: Int, durationMs: Long): Int =
        dao.setDuration(bookId, chapterIndex, durationMs)

    suspend fun deleteForBook(bookId: String) = dao.deleteForBook(bookId)
}
