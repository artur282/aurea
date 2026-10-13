package com.artur282.audilibros.data

import kotlinx.coroutines.flow.Flow

/**
 * Fachada de los marcadores: sella `createdAt` y devuelve el id autogenerado
 * para poder borrar el marcador recién creado.
 *
 * @param clock fuente de milisegundos epoch; inyectable para los tests.
 */
class BookmarkRepository(
    private val dao: BookmarkDao,
    private val clock: () -> Long = System::currentTimeMillis,
) {

    fun observeForBook(bookId: String): Flow<List<BookmarkEntity>> = dao.observeForBook(bookId)

    suspend fun add(
        bookId: String,
        chapterIndex: Int,
        sentenceIndex: Int,
        positionMs: Long,
        note: String? = null,
    ): Long = dao.insert(
        BookmarkEntity(
            bookId = bookId,
            chapterIndex = chapterIndex,
            sentenceIndex = sentenceIndex,
            positionMs = positionMs,
            note = note,
            createdAt = clock(),
        ),
    )

    /** Cambia la nota del marcador [id]; `null` lo deja sin nota. */
    suspend fun updateNote(id: Long, note: String?): Int = dao.updateNote(id, note)

    suspend fun delete(id: Long): Int = dao.delete(id)
}
