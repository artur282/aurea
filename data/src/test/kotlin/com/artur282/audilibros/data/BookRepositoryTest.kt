package com.artur282.audilibros.data

import androidx.sqlite.db.SimpleSQLiteQuery
import androidx.sqlite.db.SupportSQLiteQuery
import java.io.File
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Fachada de [BookRepository] con un DAO falso: la consulta se delega tal
 * cual (el SQL lo cubre [LibraryQueryTest]), las altas sellan `addedAt` con el
 * reloj inyectado y el resto de escrituras se resuelven a sentencias dirigidas
 * por `id`.
 */
class BookRepositoryTest {

    @Test
    fun observeLibraryEjecutaElSqlDeOrdenFiltroYBusqueda() = runBlocking {
        val dao = FakeBookDao()
        val repository = BookRepository(dao) { INSTANT }

        repository.observeLibrary(BookSort.SERIES, LibraryFilter.FAVORITOS, "dune").first()

        val sql = (dao.queries.single() as SimpleSQLiteQuery).sql
        assertEquals(LibraryQuery.sql(BookSort.SERIES, LibraryFilter.FAVORITOS, "dune"), sql)
        assertTrue(dao.library.isEmpty())
    }

    @Test
    fun insertImportedDaDeAltaElLibroConSusCapitulosYSellaAddedAt() = runBlocking {
        val dao = FakeBookDao()
        val repository = BookRepository(dao) { INSTANT }

        repository.insertImported(newBook())

        val book = dao.insertedBooks.single()
        assertEquals("sha-256", book.id)
        assertEquals("Rayuela", book.title)
        assertEquals("Julio Cortázar", book.author)
        assertEquals("Sudamericana", book.series)
        assertEquals(1, book.seriesIndex)
        assertEquals("es", book.language)
        assertEquals(BookFormat.EPUB, book.format)
        assertEquals("sources/sha-256.epub", book.sourcePath)
        assertEquals("covers/sha-256.jpg", book.coverPath)
        assertEquals(BookStatus.IMPORTED, book.status)
        assertEquals(INSTANT, book.addedAt)
        assertNull(book.voiceId)
        assertEquals(false, book.favorite)
        assertEquals(false, book.pinned)

        val chapters = dao.insertedChapters.single()
        assertEquals(listOf(0, 1), chapters.map { it.index })
        assertTrue(chapters.all { it.bookId == "sha-256" })
        assertEquals("Uno", chapters[0].title)
        assertEquals(120, chapters[0].charCount)
        assertNull(chapters[0].durationMs)
        assertNull(chapters[1].title)
    }

    @Test
    fun overwriteImportedActualizaLosCamposImportadosYSusCapitulos() = runBlocking {
        val dao = FakeBookDao()
        val repository = BookRepository(dao) { INSTANT }

        repository.overwriteImported(newBook())

        assertEquals(
            listOf(
                "updateImported:sha-256:Rayuela:Julio Cortázar:Sudamericana:1:es:" +
                    "EPUB:sources/sha-256.epub:covers/sha-256.jpg:IMPORTED",
            ),
            dao.calls,
        )
        val chapters = dao.insertedChapters.single()
        assertEquals(listOf(0, 1), chapters.map { it.index })
        assertTrue(chapters.all { it.bookId == "sha-256" })
    }

    @Test
    fun findDevuelveElLibroDelDao() = runBlocking {
        val dao = FakeBookDao()
        dao.book = newBookEntity()
        val repository = BookRepository(dao) { INSTANT }

        assertEquals("sha-256", repository.find("sha-256")!!.id)
        assertEquals(listOf("find:sha-256"), dao.calls)
    }

    @Test
    fun updateMetadataPasaTodosLosCamposEditables() = runBlocking {
        val dao = FakeBookDao()
        val repository = BookRepository(dao) { INSTANT }

        repository.updateMetadata(
            "sha-256",
            MetadataPatch(
                title = "Rayuela (edición revisada)",
                author = null,
                series = "Sudamericana",
                seriesIndex = 2,
                language = "en",
            ),
        )

        assertEquals(
            listOf("updateMetadata:sha-256:Rayuela (edición revisada):null:Sudamericana:2:en"),
            dao.calls,
        )
    }

    @Test
    fun favoritoAncladoYAperturaUsanSentenciasDirigidasConElReloj() = runBlocking {
        val dao = FakeBookDao()
        val repository = BookRepository(dao) { INSTANT }

        repository.setFavorite("sha-256", true)
        repository.setPinned("sha-256", true)
        repository.touchLastOpened("sha-256")

        assertEquals(
            listOf(
                "setFavorite:sha-256:true",
                "setPinned:sha-256:true",
                "touchLastOpened:sha-256:$INSTANT",
            ),
            dao.calls,
        )
    }

    @Test
    fun laVozSeAsignaConUnaSentenciaDirigida() = runBlocking {
        val dao = FakeBookDao()
        val repository = BookRepository(dao) { INSTANT }

        repository.setVoiceId("sha-256", "helena")
        repository.setVoiceId("sha-256", null)

        assertEquals(
            listOf("setVoiceId:sha-256:helena", "setVoiceId:sha-256:null"),
            dao.calls,
        )
    }

    @Test
    fun deleteDelegaEnElDao() = runBlocking {
        val dao = FakeBookDao()
        val repository = BookRepository(dao) { INSTANT }

        repository.delete("sha-256")

        assertEquals(listOf("delete:sha-256"), dao.calls)
    }

    @Test
    fun importOrReuseInsertaCuandoNoExisteContenidoPrevio() = runBlocking {
        val dao = FakeBookDao()
        val repository = BookRepository(dao) { INSTANT }

        val resolution = repository.importOrReuse(newBook(), contentSizeBytes = 42, overwrite = false)

        assertEquals(ImportResolution.INSERTED, resolution)
        assertEquals(listOf("sha-256"), dao.insertedBooks.map { it.id })
    }

    @Test
    fun importOrReuseReutilizaElShaExistenteSinDuplicarLaFila() = runBlocking {
        val dao = FakeBookDao()
        dao.books[SHA] = newBookEntity(id = SHA)
        val repository = BookRepository(dao) { INSTANT }

        val resolution = repository.importOrReuse(newBook(id = SHA), contentSizeBytes = 42, overwrite = false)

        assertEquals(ImportResolution.REUSED, resolution)
        assertEquals("La fila canónica no se duplica", setOf(SHA), dao.books.keys)
    }

    @Test
    fun importOrReuseAbsorbeLaFilaLegacyDelMismoTituloYTamano() = runBlocking {
        val source = sourceOfSize(size = 42)
        val dao = FakeBookDao()
        dao.books["libro-1"] = newBookEntity(id = "libro-1", sourcePath = source.absolutePath)
        val repository = BookRepository(dao) { INSTANT }

        val resolution = repository.importOrReuse(newBook(id = SHA), contentSizeBytes = 42, overwrite = false)

        assertEquals(ImportResolution.MERGED, resolution)
        assertEquals(SHA, dao.books.keys.single())
        assertTrue(
            "La fila legacy debe borrarse tras absorberla: ${dao.calls}",
            "delete:libro-1" in dao.calls,
        )
    }

    @Test
    fun unTituloIgualConTamanoDistintoNoSeAbsorbe() = runBlocking {
        val source = sourceOfSize(size = 7)
        val dao = FakeBookDao()
        dao.books["libro-1"] = newBookEntity(id = "libro-1", sourcePath = source.absolutePath)
        val repository = BookRepository(dao) { INSTANT }

        val resolution = repository.importOrReuse(newBook(id = SHA), contentSizeBytes = 42, overwrite = false)

        assertEquals(ImportResolution.INSERTED, resolution)
        assertEquals(setOf("libro-1", SHA), dao.books.keys)
    }

    @Test
    fun reconciliarReescribeElIdLegacyConElShaDeSuOrigen() = runBlocking {
        val source = sourceOfSize(size = 42, content = "contenido")
        val dao = FakeBookDao()
        dao.books["libro-1"] = newBookEntity(id = "libro-1", sourcePath = source.absolutePath)
        val repository = BookRepository(dao) { INSTANT }

        val absorbed = repository.reconcileLegacyBooks()

        assertEquals(1, absorbed)
        assertEquals(setOf(BookIdentity.of(source)), dao.books.keys)
    }

    @Test
    fun reconciliarFusionaSiLaFilaCanonicaYaExistia() = runBlocking {
        val source = sourceOfSize(size = 42, content = "contenido")
        val canonicalId = BookIdentity.of(source)!!
        val dao = FakeBookDao()
        dao.books[canonicalId] = newBookEntity(id = canonicalId)
        dao.books["libro-1"] = newBookEntity(id = "libro-1", sourcePath = source.absolutePath)
        val repository = BookRepository(dao) { INSTANT }

        val absorbed = repository.reconcileLegacyBooks()

        assertEquals(1, absorbed)
        assertEquals(setOf(canonicalId), dao.books.keys)
    }

    @Test
    fun reconciliarNoTocaUnOrigenIlegible() = runBlocking {
        val dao = FakeBookDao()
        dao.books["libro-1"] = newBookEntity(id = "libro-1", sourcePath = "no/existe.epub")
        val repository = BookRepository(dao) { INSTANT }

        val absorbed = repository.reconcileLegacyBooks()

        assertEquals(0, absorbed)
        assertEquals(setOf("libro-1"), dao.books.keys)
    }

    private class FakeBookDao : BookDao() {
        val queries = mutableListOf<SupportSQLiteQuery>()
        var library: List<LibraryRow> = emptyList()
        var book: BookEntity? = null
        val books = LinkedHashMap<String, BookEntity>()
        val insertedBooks = mutableListOf<BookEntity>()
        val insertedChapters = mutableListOf<List<ChapterEntity>>()
        val calls = mutableListOf<String>()

        override fun observeLibrary(query: SupportSQLiteQuery): Flow<List<LibraryRow>> {
            queries += query
            return flowOf(library)
        }

        override fun observe(bookId: String): Flow<BookEntity?> = flowOf(books[bookId] ?: book)

        override suspend fun find(bookId: String): BookEntity? {
            calls += "find:$bookId"
            return books[bookId] ?: book?.takeIf { it.id == bookId }
        }

        override suspend fun all(): List<BookEntity> =
            books.values.toList() + listOfNotNull(book).filter { it.id !in books }

        override suspend fun insert(book: BookEntity) {
            insertedBooks += book
            books.putIfAbsent(book.id, book)
        }

        override suspend fun update(book: BookEntity): Int {
            calls += "update:${book.id}"
            books[book.id] = book
            return 1
        }

        override suspend fun insertChapters(chapters: List<ChapterEntity>) {
            insertedChapters += chapters
        }

        override suspend fun moveChapters(from: String, to: String) = Unit

        override suspend fun moveConversionJobs(from: String, to: String) = Unit

        override suspend fun moveProgress(from: String, to: String) = Unit

        override suspend fun moveBookmarks(from: String, to: String) = Unit

        override suspend fun moveBookCollections(from: String, to: String) = Unit

        override suspend fun moveBookTags(from: String, to: String) = Unit

        override suspend fun moveListeningSessions(from: String, to: String) = Unit

        override suspend fun updateMetadata(
            bookId: String,
            title: String,
            author: String?,
            series: String?,
            seriesIndex: Int?,
            language: String?,
        ): Int {
            calls += "updateMetadata:$bookId:$title:$author:$series:$seriesIndex:$language"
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
            calls += "updateImported:$bookId:$title:$author:$series:$seriesIndex:$language:" +
                "$format:$sourcePath:$coverPath:$status"
            return 1
        }

        override suspend fun setFavorite(bookId: String, favorite: Boolean): Int {
            calls += "setFavorite:$bookId:$favorite"
            return 1
        }

        override suspend fun setPinned(bookId: String, pinned: Boolean): Int {
            calls += "setPinned:$bookId:$pinned"
            return 1
        }

        override suspend fun setVoiceId(bookId: String, voiceId: String?): Int {
            calls += "setVoiceId:$bookId:$voiceId"
            return 1
        }

        override suspend fun touchLastOpened(bookId: String, now: Long): Int {
            calls += "touchLastOpened:$bookId:$now"
            return 1
        }

        override suspend fun delete(bookId: String) {
            calls += "delete:$bookId"
            books.remove(bookId)
        }
    }

    private fun newBook(id: String = "sha-256") = NewBook(
        id = id,
        title = "Rayuela",
        author = "Julio Cortázar",
        series = "Sudamericana",
        seriesIndex = 1,
        language = "es",
        format = BookFormat.EPUB,
        sourcePath = "sources/$id.epub",
        coverPath = "covers/$id.jpg",
        chapters = listOf(
            NewChapter(index = 0, title = "Uno", charCount = 120),
            NewChapter(index = 1),
        ),
    )

    private fun newBookEntity(
        id: String = "sha-256",
        sourcePath: String = "sources/$id.epub",
    ) = BookEntity(
        id = id,
        title = "Rayuela",
        sourcePath = sourcePath,
        addedAt = INSTANT,
    )

    private fun sourceOfSize(size: Int, content: String = "contenido"): File {
        val file = File.createTempFile("audilibros-identity", ".epub")
        file.deleteOnExit()
        val pattern = content.toByteArray()
        file.writeBytes(ByteArray(size) { index -> pattern[index % pattern.size] })
        return file
    }

    private companion object {
        const val INSTANT = 1_700_000_000_000L
        const val SHA = "19f15ae823a8ab58e744283ac896544d23a828569c0cc7c076a8a10aab2a11c4"
    }
}
