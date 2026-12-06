package com.artur282.aurea.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

/** Cuántos libros hay en una colección (tarjeta de la pantalla Colecciones). */
data class ConteoPorColeccion(
    val collectionId: Long,
    val total: Int,
)

/** Cuántos libros llevan una etiqueta. */
data class ConteoPorEtiqueta(
    val tagId: Long,
    val total: Int,
)

/**
 * Acceso a colecciones, etiquetas y sus tablas cruzadas (ARQUITECTURA.md §10).
 * Van juntas porque la pantalla de edición de metadatos las gestiona como un
 * bloque.
 */
@Dao
interface CollectionDao {

    @Query("SELECT * FROM collections ORDER BY name COLLATE NOCASE ASC")
    fun observeCollections(): Flow<List<CollectionEntity>>

    @Query(
        """
        SELECT c.* FROM collections c
        INNER JOIN book_collections bc ON bc.collectionId = c.id
        WHERE bc.bookId = :bookId
        ORDER BY c.name COLLATE NOCASE ASC
        """,
    )
    fun observeCollectionsForBook(bookId: String): Flow<List<CollectionEntity>>

    @Query(
        """
        SELECT b.* FROM books b
        INNER JOIN book_collections bc ON bc.bookId = b.id
        WHERE bc.collectionId = :collectionId
        ORDER BY b.title COLLATE NOCASE ASC
        """,
    )
    fun observeBooksForCollection(collectionId: Long): Flow<List<BookEntity>>

    @Query(
        """
        SELECT b.* FROM books b
        INNER JOIN book_tags bt ON bt.bookId = b.id
        WHERE bt.tagId = :tagId
        ORDER BY b.title COLLATE NOCASE ASC
        """,
    )
    fun observeBooksForTag(tagId: Long): Flow<List<BookEntity>>

    @Query("UPDATE collections SET name = :name WHERE id = :id")
    suspend fun renameCollection(id: Long, name: String): Int

    @Query("UPDATE tags SET name = :name WHERE id = :id")
    suspend fun renameTag(id: Long, name: String): Int

    @Query("SELECT * FROM tags ORDER BY name COLLATE NOCASE ASC")
    fun observeTags(): Flow<List<TagEntity>>

    @Query(
        """
        SELECT t.* FROM tags t
        INNER JOIN book_tags bt ON bt.tagId = t.id
        WHERE bt.bookId = :bookId
        ORDER BY t.name COLLATE NOCASE ASC
        """,
    )
    fun observeTagsForBook(bookId: String): Flow<List<TagEntity>>

    @Insert
    suspend fun insertCollection(collection: CollectionEntity): Long

    @Insert
    suspend fun insertTag(tag: TagEntity): Long

    @Query("SELECT collectionId, COUNT(*) AS total FROM book_collections GROUP BY collectionId")
    fun observeCollectionCounts(): Flow<List<ConteoPorColeccion>>

    @Query("SELECT tagId, COUNT(*) AS total FROM book_tags GROUP BY tagId")
    fun observeTagCounts(): Flow<List<ConteoPorEtiqueta>>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun addBookToCollection(ref: BookCollectionCrossRef)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun addBookTag(ref: BookTagCrossRef)

    @Query("DELETE FROM collections WHERE id = :id")
    suspend fun deleteCollection(id: Long): Int

    @Query("DELETE FROM tags WHERE id = :id")
    suspend fun deleteTag(id: Long): Int

    @Query("DELETE FROM book_collections WHERE bookId = :bookId AND collectionId = :collectionId")
    suspend fun removeBookFromCollection(bookId: String, collectionId: Long): Int

    @Query("DELETE FROM book_tags WHERE bookId = :bookId AND tagId = :tagId")
    suspend fun removeBookTag(bookId: String, tagId: Long): Int
}
