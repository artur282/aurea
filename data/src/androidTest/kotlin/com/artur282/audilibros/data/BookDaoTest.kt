package com.artur282.audilibros.data

import androidx.room.Room
import androidx.sqlite.db.SimpleSQLiteQuery
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Contrato de [BookDao] contra una base de datos en memoria: la biblioteca se
 * cruza con capítulos, trabajos y progreso en SQL, los filtros de chip se
 * resuelven con `EXISTS` y las FK `CASCADE`/`SET NULL` mantienen la coherencia
 * al borrar libros o voces.
 */
@RunWith(AndroidJUnit4::class)
class BookDaoTest {

    private lateinit var database: AudilibrosDatabase
    private lateinit var bookDao: BookDao
    private lateinit var chapterDao: ChapterDao
    private lateinit var jobDao: ConversionJobDao
    private lateinit var progressDao: ProgressDao
    private lateinit var bookmarkDao: BookmarkDao

    @Before
    fun openInMemoryDatabase() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        database = Room.inMemoryDatabaseBuilder(context, AudilibrosDatabase::class.java).build()
        bookDao = database.bookDao()
        chapterDao = database.chapterDao()
        jobDao = database.conversionJobDao()
        progressDao = database.progressDao()
        bookmarkDao = database.bookmarkDao()
    }

    @After
    fun closeDatabase() {
        database.close()
    }

    @Test
    fun laBibliotecaOrdenaYCuentaCapitulosTrabajosYProgresoEnSql() = runBlocking {
        insertFixture()

        val recent = library(BookSort.RECENT, LibraryFilter.TODOS, null)
        assertEquals(listOf("c", "b", "a"), recent.map { it.book.id })

        val rowA = recent.single { it.book.id == "a" }
        assertNull(rowA.runningProgress)
        assertEquals(2, rowA.doneChapters)
        assertEquals(2, rowA.totalChapters)

        val rowB = recent.single { it.book.id == "b" }
        assertEquals(42, rowB.runningProgress)
        assertEquals(0, rowB.doneChapters)
        assertEquals(2, rowB.totalChapters)

        val rowC = recent.single { it.book.id == "c" }
        assertEquals(0, rowC.doneChapters)
        assertEquals(1, rowC.totalChapters)

        assertEquals(listOf(0, 1), chapterDao.forBook("a").map { it.index })
    }

    @Test
    fun elOrdenPorAutorSerieYTituloLoResuelveLaConsulta() = runBlocking {
        bookDao.insert(book("a", "Zeta", addedAt = 1, author = "Ana", series = "Dos", seriesIndex = 2))
        bookDao.insert(book("b", "Alfa", addedAt = 2, author = "Beto", series = "Uno", seriesIndex = 1))
        bookDao.insert(book("c", "Media", addedAt = 3, author = "Ana", series = "Dos", seriesIndex = 1))

        assertEquals(listOf("c", "a", "b"), library(BookSort.AUTHOR, LibraryFilter.TODOS, null).map { it.book.id })
        assertEquals(listOf("c", "a", "b"), library(BookSort.SERIES, LibraryFilter.TODOS, null).map { it.book.id })
        assertEquals(listOf("b", "c", "a"), library(BookSort.TITLE, LibraryFilter.TODOS, null).map { it.book.id })
    }

    @Test
    fun losFiltrosDeChipCubrenConvirtiendoSinConvertirListoEscuchadosYFavoritos() = runBlocking {
        insertFixture()

        assertEquals(listOf("b"), library(BookSort.RECENT, LibraryFilter.CONVIRTIENDO, null).map { it.book.id })
        assertEquals(listOf("c"), library(BookSort.RECENT, LibraryFilter.SIN_CONVERTIR, null).map { it.book.id })
        assertEquals(listOf("a"), library(BookSort.RECENT, LibraryFilter.LISTO, null).map { it.book.id })
        assertTrue(library(BookSort.RECENT, LibraryFilter.ESCUCHADOS, null).isEmpty())

        progressDao.upsert(
            ProgressEntity(
                bookId = "c",
                chapterIndex = 0,
                sentenceIndex = 4,
                positionMs = 1_000,
                updatedAt = 9,
                completed = true,
            ),
        )
        assertEquals(listOf("c"), library(BookSort.RECENT, LibraryFilter.ESCUCHADOS, null).map { it.book.id })

        bookDao.setFavorite("a", true)
        assertEquals(listOf("a"), library(BookSort.RECENT, LibraryFilter.FAVORITOS, null).map { it.book.id })
    }

    @Test
    fun laBusquedaEncuentraPorTituloAutorYSerie() = runBlocking {
        bookDao.insert(book("a", "Cien años de soledad", addedAt = 1, author = "García Márquez"))
        bookDao.insert(book("b", "Rayuela", addedAt = 2, author = "Cortázar", series = "Sudamericana"))

        assertEquals(listOf("a"), library(BookSort.RECENT, LibraryFilter.TODOS, "soledad").map { it.book.id })
        assertEquals(listOf("b"), library(BookSort.RECENT, LibraryFilter.TODOS, "cortázar").map { it.book.id })
        assertEquals(listOf("b"), library(BookSort.RECENT, LibraryFilter.TODOS, "sudamericana").map { it.book.id })
        assertTrue(library(BookSort.RECENT, LibraryFilter.TODOS, "no existe").isEmpty())
    }

    @Test
    fun borrarElLibroLimpiaCapitulosColaProgresoYMarcadores() = runBlocking {
        bookDao.insertImported(book("a", "Alfa", addedAt = 1), chapters("a", 2))
        jobDao.insertAll(listOf(job("a", 0, JobState.DONE, progress = 100), job("a", 1)))
        progressDao.upsert(ProgressEntity("a", 0, 0, 0, 5))
        bookmarkDao.insert(BookmarkEntity(bookId = "a", chapterIndex = 0, sentenceIndex = 0, positionMs = 0, createdAt = 1))

        bookDao.delete("a")

        assertNull(bookDao.find("a"))
        assertTrue(chapterDao.forBook("a").isEmpty())
        assertNull(jobDao.find("a", 0))
        assertNull(progressDao.find("a"))
        assertTrue(bookmarkDao.observeForBook("a").first().isEmpty())
    }

    @Test
    fun borrarLaVozDesasignaElLibroSinBorrarlo() = runBlocking {
        database.voiceDao().upsert(VoiceEntity(id = "voz", name = "Voz", installedAt = 1))
        bookDao.insert(book("a", "Alfa", addedAt = 1).copy(voiceId = "voz"))

        database.voiceDao().delete("voz")

        assertNull(bookDao.find("a")!!.voiceId)
    }

    @Test
    fun reimportarElMismoLibroNoDuplicaCapitulosNiPisaElAlta() = runBlocking {
        bookDao.insertImported(book("a", "Alfa", addedAt = 1), chapters("a", 2))

        bookDao.insertImported(book("a", "Alfa (otra vez)", addedAt = 2), chapters("a", 2))

        assertEquals("Alfa", bookDao.find("a")!!.title)
        assertEquals(listOf(0, 1), chapterDao.forBook("a").map { it.index })
    }

    private suspend fun insertFixture() {
        bookDao.insertImported(book("a", "Alfa", addedAt = 1), chapters("a", 2))
        bookDao.insertImported(book("b", "Beta", addedAt = 2), chapters("b", 2))
        bookDao.insertImported(book("c", "Gamma", addedAt = 3), chapters("c", 1))
        jobDao.insertAll(
            listOf(
                job("a", 0, JobState.DONE, progress = 100),
                job("a", 1, JobState.DONE, progress = 100),
                job("b", 0, JobState.RUNNING, progress = 42),
                job("b", 1, JobState.PENDING),
            ),
        )
    }

    private fun library(
        sort: BookSort,
        filter: LibraryFilter,
        query: String?,
    ): List<LibraryRow> = runBlocking {
        bookDao.observeLibrary(SimpleSQLiteQuery(LibraryQuery.sql(sort, filter, query))).first()
    }

    private fun book(
        id: String,
        title: String,
        addedAt: Long,
        author: String? = null,
        series: String? = null,
        seriesIndex: Int? = null,
    ) = BookEntity(
        id = id,
        title = title,
        author = author,
        series = series,
        seriesIndex = seriesIndex,
        sourcePath = "sources/$id.epub",
        addedAt = addedAt,
    )

    private fun chapters(bookId: String, count: Int): List<ChapterEntity> =
        List(count) { index ->
            ChapterEntity(bookId = bookId, index = index, title = "Capítulo $index", charCount = 100)
        }

    private fun job(
        bookId: String,
        chapterIndex: Int,
        state: JobState = JobState.PENDING,
        progress: Int = 0,
        updatedAt: Long = 1,
    ) = ConversionJobEntity(
        bookId = bookId,
        chapterIndex = chapterIndex,
        state = state,
        progress = progress,
        updatedAt = updatedAt,
    )
}
