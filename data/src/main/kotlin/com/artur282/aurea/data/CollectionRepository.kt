package com.artur282.aurea.data

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

/**
 * Fachada de colecciones y etiquetas (fase 4 sólo las usa la pantalla de
 * edición de metadatos; la pantalla dedicada es fase 6). Los cruces se añaden
 * con `IGNORE`, así que etiquetar dos veces no duplica.
 *
 * @param clock fuente de milisegundos epoch; inyectable para los tests.
 */
class CollectionRepository(
    private val dao: CollectionDao,
    private val clock: () -> Long = System::currentTimeMillis,
) {

    fun observeCollections(): Flow<List<CollectionEntity>> = dao.observeCollections()

    fun observeCollectionCounts(): Flow<Map<Long, Int>> =
        dao.observeCollectionCounts().map { filas -> filas.associate { it.collectionId to it.total } }

    fun observeTagCounts(): Flow<Map<Long, Int>> =
        dao.observeTagCounts().map { filas -> filas.associate { it.tagId to it.total } }

    fun observeCollectionsForBook(bookId: String): Flow<List<CollectionEntity>> =
        dao.observeCollectionsForBook(bookId)

    fun observeBooksForCollection(collectionId: Long): Flow<List<BookEntity>> =
        dao.observeBooksForCollection(collectionId)

    fun observeBooksForTag(tagId: Long): Flow<List<BookEntity>> =
        dao.observeBooksForTag(tagId)

    suspend fun renameCollection(id: Long, name: String): Int =
        dao.renameCollection(id, name)

    suspend fun renameTag(id: Long, name: String): Int = dao.renameTag(id, name)

    fun observeTags(): Flow<List<TagEntity>> = dao.observeTags()

    fun observeTagsForBook(bookId: String): Flow<List<TagEntity>> = dao.observeTagsForBook(bookId)

    suspend fun createCollection(name: String): Long =
        dao.insertCollection(CollectionEntity(name = name, createdAt = clock()))

    suspend fun createTag(name: String): Long = dao.insertTag(TagEntity(name = name))

    suspend fun deleteCollection(id: Long): Int = dao.deleteCollection(id)

    suspend fun deleteTag(id: Long): Int = dao.deleteTag(id)

    suspend fun addBookToCollection(bookId: String, collectionId: Long) =
        dao.addBookToCollection(BookCollectionCrossRef(bookId = bookId, collectionId = collectionId))

    suspend fun addBookTag(bookId: String, tagId: Long) =
        dao.addBookTag(BookTagCrossRef(bookId = bookId, tagId = tagId))

    suspend fun removeBookFromCollection(bookId: String, collectionId: Long): Int =
        dao.removeBookFromCollection(bookId, collectionId)

    suspend fun removeBookTag(bookId: String, tagId: Long): Int =
        dao.removeBookTag(bookId, tagId)
}
