package com.artur282.aurea.data

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map

/**
 * Doble en memoria de [CollectionDao]: mantiene los catálogos y los cruces por
 * libro, y los cruces se publican combinando ambas fuentes. Los `insert`
 * autoasignan `id` cuando llega a 0, como Room con `autoGenerate`.
 */
internal class FakeCollectionDao : CollectionDao {

    private val tags = MutableStateFlow<List<TagEntity>>(emptyList())
    private val collections = MutableStateFlow<List<CollectionEntity>>(emptyList())
    private val bookTags = MutableStateFlow<Set<Pair<String, Long>>>(emptySet())
    private val bookCollections = MutableStateFlow<Set<Pair<String, Long>>>(emptySet())

    private var nextTagId = 0L
    private var nextCollectionId = 0L

    val catalogoEtiquetas: List<TagEntity> get() = tags.value
    val catalogoColecciones: List<CollectionEntity> get() = collections.value

    fun seedTag(name: String): TagEntity {
        val tag = TagEntity(id = ++nextTagId, name = name)
        tags.value = tags.value + tag
        return tag
    }

    fun seedCollection(name: String): CollectionEntity {
        val collection = CollectionEntity(id = ++nextCollectionId, name = name, createdAt = 0)
        collections.value = collections.value + collection
        return collection
    }

    override fun observeCollections(): Flow<List<CollectionEntity>> = collections

    override fun observeCollectionsForBook(bookId: String): Flow<List<CollectionEntity>> =
        combine(collections, bookCollections) { catalogo, asignadas ->
            catalogo.filter { it.id in idsDe(asignadas, bookId) }
        }

    override fun observeBooksForCollection(collectionId: Long): Flow<List<BookEntity>> =
        MutableStateFlow(emptyList())

    override fun observeBooksForTag(tagId: Long): Flow<List<BookEntity>> =
        MutableStateFlow(emptyList())

    override suspend fun renameCollection(id: Long, name: String): Int {
        collections.value = collections.value.map {
            if (it.id == id) it.copy(name = name) else it
        }
        return 1
    }

    override suspend fun renameTag(id: Long, name: String): Int {
        tags.value = tags.value.map { if (it.id == id) it.copy(name = name) else it }
        return 1
    }

    override fun observeTags(): Flow<List<TagEntity>> = tags

    override fun observeTagsForBook(bookId: String): Flow<List<TagEntity>> =
        combine(tags, bookTags) { catalogo, asignadas ->
            catalogo.filter { it.id in idsDe(asignadas, bookId) }
        }

    override fun observeCollectionCounts(): Flow<List<ConteoPorColeccion>> =
        bookCollections.map { cruces ->
            cruces.groupingBy { it.second }.eachCount()
                .map { (collectionId, total) -> ConteoPorColeccion(collectionId, total) }
        }

    override fun observeTagCounts(): Flow<List<ConteoPorEtiqueta>> =
        bookTags.map { cruces ->
            cruces.groupingBy { it.second }.eachCount()
                .map { (tagId, total) -> ConteoPorEtiqueta(tagId, total) }
        }

    override suspend fun insertCollection(collection: CollectionEntity): Long {
        val id = if (collection.id == 0L) ++nextCollectionId else collection.id
        collections.value = collections.value + collection.copy(id = id)
        return id
    }

    override suspend fun insertTag(tag: TagEntity): Long {
        val id = if (tag.id == 0L) ++nextTagId else tag.id
        tags.value = tags.value + tag.copy(id = id)
        return id
    }

    override suspend fun addBookToCollection(ref: BookCollectionCrossRef) {
        bookCollections.value = bookCollections.value + (ref.bookId to ref.collectionId)
    }

    override suspend fun addBookTag(ref: BookTagCrossRef) {
        bookTags.value = bookTags.value + (ref.bookId to ref.tagId)
    }

    override suspend fun deleteCollection(id: Long): Int {
        if (collections.value.none { it.id == id }) return 0
        collections.value = collections.value.filterNot { it.id == id }
        return 1
    }

    override suspend fun deleteTag(id: Long): Int {
        if (tags.value.none { it.id == id }) return 0
        tags.value = tags.value.filterNot { it.id == id }
        return 1
    }

    override suspend fun removeBookFromCollection(bookId: String, collectionId: Long): Int {
        val ref = bookId to collectionId
        if (ref !in bookCollections.value) return 0
        bookCollections.value = bookCollections.value - ref
        return 1
    }

    override suspend fun removeBookTag(bookId: String, tagId: Long): Int {
        val ref = bookId to tagId
        if (ref !in bookTags.value) return 0
        bookTags.value = bookTags.value - ref
        return 1
    }

    private fun idsDe(asignadas: Set<Pair<String, Long>>, bookId: String): Set<Long> =
        asignadas.filter { it.first == bookId }.map { it.second }.toSet()
}
