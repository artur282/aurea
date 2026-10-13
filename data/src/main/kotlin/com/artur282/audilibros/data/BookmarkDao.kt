package com.artur282.audilibros.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

/**
 * Acceso a los marcadores (ARQUITECTURA.md §10), ordenados por su posición en
 * el libro para que la lista del detalle siga el orden de lectura.
 */
@Dao
interface BookmarkDao {

    @Query(
        """
        SELECT * FROM bookmarks WHERE bookId = :bookId
        ORDER BY chapterIndex ASC, sentenceIndex ASC, createdAt ASC
        """,
    )
    fun observeForBook(bookId: String): Flow<List<BookmarkEntity>>

    @Insert
    suspend fun insert(bookmark: BookmarkEntity): Long

    @Query("UPDATE bookmarks SET note = :note WHERE id = :id")
    suspend fun updateNote(id: Long, note: String?): Int

    @Query("DELETE FROM bookmarks WHERE id = :id")
    suspend fun delete(id: Long): Int
}
