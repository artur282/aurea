package com.artur282.audilibros.data

import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Contrato de [BookmarkDao] contra una base de datos en memoria: la lista
 * sigue el orden de lectura, editar la nota sólo toca la nota, borrar va por
 * id y borrar el libro arrastra sus marcadores (FK `CASCADE`).
 */
@RunWith(AndroidJUnit4::class)
class BookmarkDaoTest {

    private lateinit var database: AudilibrosDatabase
    private lateinit var bookDao: BookDao
    private lateinit var bookmarkDao: BookmarkDao

    @Before
    fun openInMemoryDatabase() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        database = Room.inMemoryDatabaseBuilder(context, AudilibrosDatabase::class.java).build()
        bookDao = database.bookDao()
        bookmarkDao = database.bookmarkDao()
    }

    @After
    fun closeDatabase() {
        database.close()
    }

    @Test
    fun losMarcadoresSeListanEnOrdenDeLecturaYSoloDelLibroPedido() = runBlocking {
        bookDao.insert(book("a"))
        bookDao.insert(book("b"))
        bookmarkDao.insert(bookmark("a", chapterIndex = 1, sentenceIndex = 2, createdAt = 20))
        bookmarkDao.insert(bookmark("a", chapterIndex = 1, sentenceIndex = 1, createdAt = 30))
        bookmarkDao.insert(bookmark("a", chapterIndex = 0, sentenceIndex = 5, createdAt = 40))
        bookmarkDao.insert(bookmark("b", chapterIndex = 0, sentenceIndex = 0, createdAt = 10))

        val deA = bookmarkDao.observeForBook("a").first()

        assertEquals(
            listOf(0 to 5, 1 to 1, 1 to 2),
            deA.map { it.chapterIndex to it.sentenceIndex },
        )
        assertTrue(deA.all { it.bookId == "a" })
        assertEquals(1, bookmarkDao.observeForBook("b").first().size)
    }

    @Test
    fun laNotaSeEditaYElMarcadorSeBorraPorId() = runBlocking {
        bookDao.insert(book("a"))
        val id = bookmarkDao.insert(
            bookmark("a", chapterIndex = 2, sentenceIndex = 3, createdAt = 1, note = "vieja"),
        )

        assertEquals(1, bookmarkDao.updateNote(id, "nueva"))
        assertEquals("nueva", bookmarkDao.observeForBook("a").first().single().note)
        assertEquals(0, bookmarkDao.updateNote(id + 99, "fantasma"))

        assertEquals(1, bookmarkDao.delete(id))
        assertTrue(bookmarkDao.observeForBook("a").first().isEmpty())
        assertEquals(0, bookmarkDao.delete(id))
    }

    @Test
    fun borrarElLibroBorraSusMarcadoresEnCascada() = runBlocking {
        bookDao.insert(book("a"))
        bookmarkDao.insert(bookmark("a", chapterIndex = 0, sentenceIndex = 0, createdAt = 1))

        bookDao.delete("a")

        assertTrue(bookmarkDao.observeForBook("a").first().isEmpty())
    }

    private fun book(id: String) = BookEntity(
        id = id,
        title = "Libro $id",
        sourcePath = "sources/$id.epub",
        addedAt = 1,
    )

    private fun bookmark(
        bookId: String,
        chapterIndex: Int,
        sentenceIndex: Int,
        createdAt: Long,
        note: String? = null,
    ) = BookmarkEntity(
        bookId = bookId,
        chapterIndex = chapterIndex,
        sentenceIndex = sentenceIndex,
        positionMs = createdAt,
        note = note,
        createdAt = createdAt,
    )
}
