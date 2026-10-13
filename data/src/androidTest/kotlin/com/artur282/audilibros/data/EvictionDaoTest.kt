package com.artur282.audilibros.data

import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Contrato instrumentado de las consultas de desalojo de [ConversionJobDao]
 * contra una base de datos en memoria: los candidatos son sólo capítulos
 * `DONE` de libros no anclados, sin marcador y ya escuchados (índice atrás en
 * `progress`, libro completado o posición al final del capítulo), ordenados por
 * LRU (`progress.updatedAt`). Un `EVICTED` no vuelve solo a la cola.
 */
@RunWith(AndroidJUnit4::class)
class EvictionDaoTest {

    private lateinit var database: AudilibrosDatabase
    private lateinit var dao: ConversionJobDao

    @Before
    fun openInMemoryDatabase() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        database = Room.inMemoryDatabaseBuilder(context, AudilibrosDatabase::class.java).build()
        dao = database.conversionJobDao()
    }

    @After
    fun closeDatabase() {
        database.close()
    }

    @Test
    fun soloSeOfrecenCapitulosDone() = runBlocking {
        libro("libro")
        dao.insertAll(
            listOf(
                trabajo("libro", 0, JobState.DONE, updatedAt = 1),
                trabajo("libro", 1, JobState.PENDING, updatedAt = 1),
                trabajo("libro", 2, JobState.RUNNING, updatedAt = 1),
                trabajo("libro", 3, JobState.FAILED, updatedAt = 1),
            ),
        )
        escuchar("libro", chapterIndex = 4, updatedAt = 10)

        assertEquals(listOf(0), dao.evictionCandidates().map { it.chapterIndex })
    }

    @Test
    fun losCapitulosAnterioresAlProgresoCuentanComoEscuchados() = runBlocking {
        libro("libro")
        dao.insertAll(
            listOf(
                trabajo("libro", 0, JobState.DONE, updatedAt = 1),
                trabajo("libro", 1, JobState.DONE, updatedAt = 1),
                trabajo("libro", 2, JobState.DONE, updatedAt = 1),
            ),
        )
        escuchar("libro", chapterIndex = 2, updatedAt = 10)

        assertEquals(listOf(0, 1), dao.evictionCandidates().map { it.chapterIndex })
    }

    @Test
    fun unLibroCompletadoHabilitaTodosSusCapitulos() = runBlocking {
        libro("libro")
        dao.insertAll(
            listOf(
                trabajo("libro", 0, JobState.DONE, updatedAt = 1),
                trabajo("libro", 1, JobState.DONE, updatedAt = 1),
            ),
        )
        escuchar("libro", chapterIndex = 0, updatedAt = 10, completed = true)

        assertEquals(listOf(0, 1), dao.evictionCandidates().map { it.chapterIndex })
    }

    @Test
    fun laDuracionPublicadaPorElDaoHabilitaElDesalojoAlNoventaPorCiento() = runBlocking {
        libro("libro")
        capitulo("libro", index = 1, durationMs = null)
        dao.insertAll(listOf(trabajo("libro", 1, JobState.DONE, updatedAt = 1)))
        assertNull(
            "La fila sembrada no debe traer duración",
            database.chapterDao().forBook("libro").single().durationMs,
        )

        assertEquals(1, database.chapterDao().setDuration("libro", 1, 100_000))

        escuchar("libro", chapterIndex = 1, positionMs = 89_999, updatedAt = 10)
        assertTrue("Al 89,999 % todavía no se considera escuchado", dao.evictionCandidates().isEmpty())

        escuchar("libro", chapterIndex = 1, positionMs = 90_000, updatedAt = 11)
        assertEquals(listOf(1), dao.evictionCandidates().map { it.chapterIndex })
    }

    @Test
    fun unCapituloSinDuracionConocidaNoSeConsideraEscuchadoPorPosicion() = runBlocking {
        libro("libro")
        dao.insertAll(listOf(trabajo("libro", 1, JobState.DONE, updatedAt = 1)))
        escuchar("libro", chapterIndex = 1, positionMs = 999_999, updatedAt = 10)

        assertTrue(dao.evictionCandidates().isEmpty())
    }

    @Test
    fun losLibrosAncladosQuedanExcluidos() = runBlocking {
        libro("libro", pinned = true)
        libro("otro")
        dao.insertAll(
            listOf(
                trabajo("libro", 0, JobState.DONE, updatedAt = 1),
                trabajo("otro", 0, JobState.DONE, updatedAt = 1),
            ),
        )
        escuchar("libro", chapterIndex = 1, updatedAt = 10)
        escuchar("otro", chapterIndex = 1, updatedAt = 10)

        assertEquals(listOf("otro"), dao.evictionCandidates().map { it.bookId })
    }

    @Test
    fun losCapitulosConMarcadorQuedanExcluidos() = runBlocking {
        libro("libro")
        dao.insertAll(
            listOf(
                trabajo("libro", 0, JobState.DONE, updatedAt = 1),
                trabajo("libro", 1, JobState.DONE, updatedAt = 1),
            ),
        )
        escuchar("libro", chapterIndex = 2, updatedAt = 10)
        marcador("libro", chapterIndex = 0)

        assertEquals(listOf(1), dao.evictionCandidates().map { it.chapterIndex })
    }

    @Test
    fun losCandidatosSeOrdenanDelMasAntiguoAlMasReciente() = runBlocking {
        libro("reciente")
        libro("antiguo")
        libro("medio")
        dao.insertAll(
            listOf(
                trabajo("reciente", 0, JobState.DONE, updatedAt = 1),
                trabajo("antiguo", 0, JobState.DONE, updatedAt = 1),
                trabajo("medio", 0, JobState.DONE, updatedAt = 1),
            ),
        )
        escuchar("reciente", chapterIndex = 1, updatedAt = 300)
        escuchar("antiguo", chapterIndex = 1, updatedAt = 100)
        escuchar("medio", chapterIndex = 1, updatedAt = 200)

        assertEquals(
            listOf("antiguo", "medio", "reciente"),
            dao.evictionCandidates().map { it.bookId },
        )
    }

    @Test
    fun marcarLiberadoLimpiaRutasYConservaLaFila() = runBlocking {
        libro("libro")
        dao.insertAll(listOf(trabajo("libro", 0, JobState.DONE, updatedAt = 1)))

        val liberados = dao.markEvicted("libro", 0, now = 50)

        assertEquals(1, liberados)
        val stored = dao.find("libro", 0)!!
        assertEquals(JobState.EVICTED, stored.state)
        assertEquals(0, stored.progress)
        assertNull(stored.audioPath)
        assertNull(stored.sidecarPath)
        assertEquals(50L, stored.updatedAt)
    }

    @Test
    fun soloUnCapituloDoneSeMarcaComoLiberado() = runBlocking {
        libro("libro")
        dao.insertAll(listOf(trabajo("libro", 0, JobState.PENDING, updatedAt = 1)))

        assertEquals(0, dao.markEvicted("libro", 0, now = 50))
        assertEquals(JobState.PENDING, dao.find("libro", 0)!!.state)
    }

    @Test
    fun reencolarLiberadosLosDevuelveAPendientesSinTocarLosHechos() = runBlocking {
        libro("libro")
        dao.insertAll(
            listOf(
                trabajo("libro", 0, JobState.DONE, updatedAt = 1),
                trabajo("libro", 1, JobState.DONE, updatedAt = 1),
            ),
        )
        dao.markEvicted("libro", 1, now = 20)

        val reencolados = dao.requeueEvicted("libro", now = 30)

        assertEquals(1, reencolados)
        assertEquals(JobState.PENDING, dao.find("libro", 1)!!.state)
        assertEquals(0, dao.find("libro", 1)!!.progress)
        assertEquals(30L, dao.find("libro", 1)!!.updatedAt)
        val intacto = dao.find("libro", 0)!!
        assertEquals(JobState.DONE, intacto.state)
        assertEquals("/audio/libro/0.ogg", intacto.audioPath)
        assertEquals(1L, intacto.updatedAt)
    }

    @Test
    fun unCapituloLiberadoNoSeReencolaSolo() = runBlocking {
        libro("libro")
        dao.insertAll(listOf(trabajo("libro", 0, JobState.DONE, updatedAt = 1)))
        dao.markEvicted("libro", 0, now = 20)

        assertNull(dao.findFirstByState(JobState.PENDING))
        assertTrue(dao.findAllByState(JobState.PENDING).isEmpty())
        assertEquals(JobState.EVICTED, dao.find("libro", 0)!!.state)
    }

    private suspend fun libro(bookId: String, pinned: Boolean = false) {
        database.bookDao().insert(
            BookEntity(
                id = bookId,
                title = bookId,
                sourcePath = "sources/$bookId.epub",
                pinned = pinned,
                addedAt = 0,
            ),
        )
    }

    private suspend fun escuchar(
        bookId: String,
        chapterIndex: Int,
        updatedAt: Long,
        positionMs: Long = 0,
        completed: Boolean = false,
    ) {
        database.progressDao().upsert(
            ProgressEntity(
                bookId = bookId,
                chapterIndex = chapterIndex,
                sentenceIndex = 0,
                positionMs = positionMs,
                updatedAt = updatedAt,
                completed = completed,
            ),
        )
    }

    private suspend fun capitulo(bookId: String, index: Int, durationMs: Long?) {
        database.chapterDao().insertAll(
            listOf(ChapterEntity(bookId = bookId, index = index, durationMs = durationMs)),
        )
    }

    private suspend fun marcador(bookId: String, chapterIndex: Int) {
        database.bookmarkDao().insert(
            BookmarkEntity(
                bookId = bookId,
                chapterIndex = chapterIndex,
                sentenceIndex = 0,
                positionMs = 0,
                createdAt = 0,
            ),
        )
    }

    private fun trabajo(
        bookId: String,
        chapterIndex: Int,
        state: JobState,
        updatedAt: Long,
    ) = ConversionJobEntity(
        bookId = bookId,
        chapterIndex = chapterIndex,
        state = state,
        progress = if (state == JobState.DONE) 100 else 0,
        audioPath = "/audio/$bookId/$chapterIndex.ogg".takeIf { state == JobState.DONE },
        sidecarPath = "/audio/$bookId/$chapterIndex.json".takeIf { state == JobState.DONE },
        updatedAt = updatedAt,
    )
}
