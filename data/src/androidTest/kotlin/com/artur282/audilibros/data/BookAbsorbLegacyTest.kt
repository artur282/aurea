package com.artur282.audilibros.data

import android.content.Context
import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import java.io.File
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Reconciliación legacy contra Room real: la fila con id antiguo se absorbe en
 * la canónica moviendo **todos** los hijos (capítulos, trabajos, progreso,
 * marcadores, colecciones/etiquetas y sesiones) sin violar las FK y sin dejar
 * huérfanos; ante una clave repetida manda la fila canónica.
 */
@RunWith(AndroidJUnit4::class)
class BookAbsorbLegacyTest {

    private val context: Context = InstrumentationRegistry.getInstrumentation().targetContext
    private lateinit var database: AudilibrosDatabase
    private lateinit var books: BookRepository
    private lateinit var source: File

    @Before
    fun setUp() {
        database = Room.inMemoryDatabaseBuilder(context, AudilibrosDatabase::class.java).build()
        books = BookRepository(database.bookDao())
        source = File(context.cacheDir, LEGACY_SOURCE).apply { writeBytes(ByteArray(64) { it.toByte() }) }
    }

    @After
    fun tearDown() {
        database.close()
        source.delete()
    }

    @Test
    fun laReconciliacionAbsorbeElLegacyYConservaTodosLosHijos() = runBlocking {
        val canonicalId = BookIdentity.of(source)!!
        val jobDao = database.conversionJobDao()
        val chapterDao = database.chapterDao()
        val progressDao = database.progressDao()
        val bookmarkDao = database.bookmarkDao()
        val collectionDao = database.collectionDao()
        val sessionDao = database.listeningSessionDao()

        database.bookDao().insert(
            BookEntity(
                id = LEGACY_ID,
                title = "Rayuela",
                author = "Julio Cortázar",
                sourcePath = source.absolutePath,
                favorite = true,
                pinned = true,
                addedAt = 1,
            ),
        )
        chapterDao.insertAll(
            listOf(
                ChapterEntity(LEGACY_ID, 0, "Uno", 10),
                ChapterEntity(LEGACY_ID, 1, "Dos", 20),
            ),
        )
        jobDao.insertAll(
            listOf(
                ConversionJobEntity(LEGACY_ID, 0, state = JobState.PENDING, updatedAt = 1),
                ConversionJobEntity(LEGACY_ID, 1, state = JobState.DONE, updatedAt = 2),
            ),
        )
        progressDao.upsert(
            ProgressEntity(
                bookId = LEGACY_ID,
                chapterIndex = 1,
                sentenceIndex = 3,
                positionMs = 4_200,
                updatedAt = 5,
            ),
        )
        bookmarkDao.insert(
            BookmarkEntity(
                bookId = LEGACY_ID,
                chapterIndex = 1,
                sentenceIndex = 3,
                positionMs = 4_200,
                createdAt = 6,
            ),
        )
        val collectionId = collectionDao.insertCollection(
            CollectionEntity(name = "Favoritos", createdAt = 7),
        )
        collectionDao.addBookToCollection(BookCollectionCrossRef(LEGACY_ID, collectionId))
        val tagId = collectionDao.insertTag(TagEntity(name = "Clásicos"))
        collectionDao.addBookTag(BookTagCrossRef(LEGACY_ID, tagId))
        sessionDao.insert(ListeningSessionEntity(bookId = LEGACY_ID, startedAt = 8, listenedMs = 60_000))

        database.bookDao().insert(
            BookEntity(
                id = canonicalId,
                title = "Rayuela",
                sourcePath = "sources/$canonicalId.epub",
                addedAt = 0,
            ),
        )
        jobDao.insertAll(
            listOf(ConversionJobEntity(canonicalId, 0, state = JobState.DONE, updatedAt = 9)),
        )

        val absorbed = books.reconcileLegacyBooks()

        assertEquals(1, absorbed)
        val remaining = books.all().single()
        assertEquals(canonicalId, remaining.id)
        assertTrue("El favorito del legacy debe sobrevivir", remaining.favorite)
        assertTrue("El anclado del legacy debe sobrevivir", remaining.pinned)
        assertEquals(0L, remaining.addedAt)

        assertEquals("Capítulo 0 canónico + capítulo 1 movido", 2, chapterDao.forBook(canonicalId).size)
        assertTrue("Quedaron capítulos huérfanos", chapterDao.forBook(LEGACY_ID).isEmpty())

        val jobs = jobDao.observeJobsForBook(canonicalId).first()
        assertEquals("El job canónico manda en el choque y el legacy se mueve", 2, jobs.size)
        assertEquals(JobState.DONE, jobs.first { it.chapterIndex == 0 }.state)
        assertEquals(JobState.DONE, jobs.first { it.chapterIndex == 1 }.state)
        assertTrue(jobDao.observeJobsForBook(LEGACY_ID).first().isEmpty())

        assertEquals(canonicalId, progressDao.find(canonicalId)?.bookId)
        assertEquals(canonicalId, bookmarkDao.observeForBook(canonicalId).first().single().bookId)
        assertEquals(
            listOf("Favoritos"),
            collectionDao.observeCollectionsForBook(canonicalId).first().map { it.name },
        )
        assertEquals(1, collectionDao.observeTagsForBook(canonicalId).first().size)
        assertEquals(canonicalId, sessionDao.observeForBook(canonicalId).first().single().bookId)
    }

    private companion object {
        const val LEGACY_ID = "libro-1"
        const val LEGACY_SOURCE = "legacy-absorb-source.epub"
    }
}
