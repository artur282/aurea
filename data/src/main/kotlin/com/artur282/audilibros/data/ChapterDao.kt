package com.artur282.audilibros.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

/**
 * Acceso a los capítulos de un libro, en orden de lectura (ARQUITECTURA.md
 * §10). El estado de conversión no se consulta aquí: vive en
 * [ConversionJobDao].
 */
@Dao
interface ChapterDao {

    @Query("SELECT * FROM chapters WHERE bookId = :bookId ORDER BY `index` ASC")
    fun observeForBook(bookId: String): Flow<List<ChapterEntity>>

    @Query("SELECT * FROM chapters WHERE bookId = :bookId ORDER BY `index` ASC")
    suspend fun forBook(bookId: String): List<ChapterEntity>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertAll(chapters: List<ChapterEntity>)

    /**
     * Publica la duración del audio ya convertido; devuelve 0 si el capítulo no
     * existe. La llama el Worker al cerrar el capítulo en `DONE`: el desalojo
     * «escuchado al 90 %» y los porcentajes de la UI la necesitan.
     */
    @Query(
        """
        UPDATE chapters SET durationMs = :durationMs
        WHERE bookId = :bookId AND `index` = :chapterIndex
        """,
    )
    suspend fun setDuration(bookId: String, chapterIndex: Int, durationMs: Long): Int

    @Query("DELETE FROM chapters WHERE bookId = :bookId")
    suspend fun deleteForBook(bookId: String)
}
