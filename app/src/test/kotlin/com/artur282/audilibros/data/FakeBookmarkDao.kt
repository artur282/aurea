package com.artur282.audilibros.data

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update

/**
 * Doble en memoria de [BookmarkDao]: ids autogenerados, borrado por id y
 * `observeForBook` en el orden de lectura de la consulta real, para que el
 * ViewModel demuestre que reordena por fecha.
 */
internal class FakeBookmarkDao : BookmarkDao {

    private val stored = MutableStateFlow<List<BookmarkEntity>>(emptyList())
    private var siguienteId = 1L

    val bookmarks: List<BookmarkEntity> get() = stored.value

    override fun observeForBook(bookId: String): Flow<List<BookmarkEntity>> =
        stored.map { lista ->
            lista.filter { it.bookId == bookId }
                .sortedWith(compareBy({ it.chapterIndex }, { it.sentenceIndex }, { it.createdAt }))
        }

    override suspend fun insert(bookmark: BookmarkEntity): Long {
        val id = if (bookmark.id != 0L) bookmark.id else siguienteId++
        stored.update { it + bookmark.copy(id = id) }
        return id
    }

    override suspend fun updateNote(id: Long, note: String?): Int {
        var actualizados = 0
        stored.update { lista ->
            lista.map { entity ->
                if (entity.id == id) {
                    actualizados += 1
                    entity.copy(note = note)
                } else {
                    entity
                }
            }
        }
        return actualizados
    }

    override suspend fun delete(id: Long): Int {
        val antes = stored.value.size
        stored.update { lista -> lista.filterNot { it.id == id } }
        return antes - stored.value.size
    }
}
