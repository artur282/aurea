package com.artur282.audilibros.data

import androidx.sqlite.db.SimpleSQLiteQuery
import androidx.sqlite.db.SupportSQLiteQuery
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map

/**
 * Doble en memoria de [BookDao] para los tests JVM de `:app`.
 *
 * Reproduce la semántica que usan los importadores: `insert`/`insertChapters`
 * no pisan filas existentes, `updateImported` reemplaza sólo lo importado y
 * `overwriteImported` (heredado, `@Transaction`) actualiza y añade capítulos.
 * [queries] y [library] permiten a los tests de la Biblioteca comprobar qué SQL
 * se pide y publicar las filas que devolvería Room; el resto de escrituras
 * mutan [stored] y notifican a [observe], como haría Room.
 */
internal class FakeBookDao : BookDao() {

    val stored = LinkedHashMap<String, BookEntity>()
    private val storedChapters = LinkedHashMap<Pair<String, Int>, ChapterEntity>()
    private val changes = MutableStateFlow(0)

    /** Consultas que el repositorio ha pedido a [observeLibrary], en orden. */
    val queries = mutableListOf<SupportSQLiteQuery>()

    /** Filas que publica [observeLibrary]; el test decide cuándo cambiarlas. */
    val library = MutableStateFlow<List<LibraryRow>>(emptyList())

    override fun observeLibrary(query: SupportSQLiteQuery): Flow<List<LibraryRow>> {
        queries += query
        return library
    }

    /** SQL de la última consulta observada, para asertar orden/filtro/búsqueda. */
    fun ultimaConsulta(): String = (queries.last() as SimpleSQLiteQuery).sql

    override fun observe(bookId: String): Flow<BookEntity?> = changes.map { stored[bookId] }

    override suspend fun find(bookId: String): BookEntity? = stored[bookId]

    override suspend fun all(): List<BookEntity> = stored.values.toList()

    override suspend fun insert(book: BookEntity) {
        stored.putIfAbsent(book.id, book)
        changes.value++
    }

    override suspend fun update(book: BookEntity): Int {
        if (!stored.containsKey(book.id)) return 0
        stored[book.id] = book
        changes.value++
        return 1
    }

    override suspend fun moveChapters(from: String, to: String) {
        storedChapters.keys.filter { it.first == from }.forEach { key ->
            val chapter = storedChapters.remove(key) ?: return@forEach
            storedChapters.putIfAbsent(to to chapter.index, chapter.copy(bookId = to))
        }
    }

    override suspend fun moveConversionJobs(from: String, to: String) = Unit

    override suspend fun moveProgress(from: String, to: String) = Unit

    override suspend fun moveBookmarks(from: String, to: String) = Unit

    override suspend fun moveBookCollections(from: String, to: String) = Unit

    override suspend fun moveBookTags(from: String, to: String) = Unit

    override suspend fun moveListeningSessions(from: String, to: String) = Unit

    override suspend fun insertChapters(chapters: List<ChapterEntity>) {
        chapters.forEach { storedChapters.putIfAbsent(it.bookId to it.index, it) }
    }

    override suspend fun updateMetadata(
        bookId: String,
        title: String,
        author: String?,
        series: String?,
        seriesIndex: Int?,
        language: String?,
    ): Int {
        val book = stored[bookId] ?: return 0
        stored[bookId] = book.copy(
            title = title,
            author = author,
            series = series,
            seriesIndex = seriesIndex,
            language = language,
        )
        changes.value++
        return 1
    }

    override suspend fun updateImported(
        bookId: String,
        title: String,
        author: String?,
        series: String?,
        seriesIndex: Int?,
        language: String?,
        format: BookFormat?,
        sourcePath: String,
        coverPath: String?,
        status: BookStatus,
    ): Int {
        val book = stored[bookId] ?: return 0
        stored[bookId] = book.copy(
            title = title,
            author = author,
            series = series,
            seriesIndex = seriesIndex,
            language = language,
            format = format,
            sourcePath = sourcePath,
            coverPath = coverPath,
            status = status,
        )
        changes.value++
        return 1
    }

    override suspend fun setFavorite(bookId: String, favorite: Boolean): Int =
        actualizar(bookId) { it.copy(favorite = favorite) }

    override suspend fun setPinned(bookId: String, pinned: Boolean): Int =
        actualizar(bookId) { it.copy(pinned = pinned) }

    override suspend fun setVoiceId(bookId: String, voiceId: String?): Int =
        actualizar(bookId) { it.copy(voiceId = voiceId) }

    override suspend fun touchLastOpened(bookId: String, now: Long): Int =
        actualizar(bookId) { it.copy(lastOpenedAt = now) }

    override suspend fun delete(bookId: String) {
        stored.remove(bookId)
        changes.value++
    }

    fun chaptersOf(bookId: String): List<ChapterEntity> =
        storedChapters.values.filter { it.bookId == bookId }.sortedBy { it.index }

    private fun actualizar(bookId: String, cambio: (BookEntity) -> BookEntity): Int {
        val book = stored[bookId] ?: return 0
        stored[bookId] = cambio(book)
        changes.value++
        return 1
    }
}
