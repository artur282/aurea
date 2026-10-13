package com.artur282.audilibros.data

import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Contrato de la proyección de biblioteca contra Room de verdad: el `LEFT JOIN`
 * embebe el progreso con prefijo y un libro sin fila en `progress` queda en
 * `null` (no en una entidad con campos vacíos). Escrito, no ejecutado en esta
 * tarea.
 */
@RunWith(AndroidJUnit4::class)
class LibraryProgressRowTest {

    private lateinit var database: AudilibrosDatabase
    private lateinit var books: BookRepository

    @Before
    fun abrirBaseDeDatos() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        database = Room.inMemoryDatabaseBuilder(context, AudilibrosDatabase::class.java).build()
        books = BookRepository(database.bookDao())
    }

    @After
    fun cerrarBaseDeDatos() {
        database.close()
    }

    @Test
    fun laFilaEmbebeElProgresoYEsNullSinFila() = runBlocking {
        books.insertImported(
            NewBook(id = "a", title = "Alfa", sourcePath = "sources/a.epub"),
        )
        books.insertImported(
            NewBook(id = "b", title = "Beta", sourcePath = "sources/b.epub"),
        )
        database.chapterDao().insertAll(
            listOf(ChapterEntity("a", 1, "Dos", charCount = 100, durationMs = 500_000)),
        )
        val guardado = ProgressEntity(
            bookId = "a",
            chapterIndex = 1,
            sentenceIndex = 3,
            positionMs = 30_000,
            updatedAt = 9L,
        )
        database.progressDao().upsert(guardado)

        val filas = books.observeLibrary(BookSort.RECENT, LibraryFilter.TODOS, null).first()

        val conProgreso = filas.single { it.book.id == "a" }
        assertEquals(guardado, conProgreso.progress)
        assertEquals(500_000L, conProgreso.progressChapterDurationMs)
        assertNull(filas.single { it.book.id == "b" }.progress)
    }
}
