package com.artur282.audilibros.data

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map

/**
 * Doble en memoria de [ChapterDao]: las altas ignoran duplicados (como el
 * `INSERT OR IGNORE` real) y cada cambio republica las filas del libro.
 */
internal class FakeChapterDao : ChapterDao {

    private val stored = MutableStateFlow<Map<Pair<String, Int>, ChapterEntity>>(emptyMap())

    val chapters: List<ChapterEntity> get() = stored.value.values.toList()

    fun seed(chapters: List<ChapterEntity>) {
        stored.value = stored.value + chapters.associateBy { it.bookId to it.index }
    }

    override fun observeForBook(bookId: String): Flow<List<ChapterEntity>> =
        stored.map { porLibro -> porLibro.values.filter { it.bookId == bookId }.sortedBy { it.index } }

    override suspend fun forBook(bookId: String): List<ChapterEntity> =
        stored.value.values.filter { it.bookId == bookId }.sortedBy { it.index }

    override suspend fun insertAll(chapters: List<ChapterEntity>) {
        stored.value = stored.value + chapters.associateBy { it.bookId to it.index }
    }

    override suspend fun setDuration(bookId: String, chapterIndex: Int, durationMs: Long): Int {
        val clave = bookId to chapterIndex
        val fila = stored.value[clave] ?: return 0
        stored.value = stored.value + (clave to fila.copy(durationMs = durationMs))
        return 1
    }

    override suspend fun deleteForBook(bookId: String) {
        stored.value = stored.value.filterKeys { it.first != bookId }
    }
}
