package com.artur282.audilibros.data

import androidx.room.Room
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
 * Contrato de [ConversionJobDao] contra una base de datos en memoria: estados,
 * transiciones y consultas por libro (ARQUITECTURA.md §7.2).
 *
 * Las transiciones están guardadas por estado para que la cola no pueda
 * elegir dos veces el mismo capítulo ni resucitar trabajos terminados: los
 * tests de guardia comprueban que una transición ilegal devuelve 0 filas y
 * deja la fila intacta.
 *
 * Desde la v2 `conversion_jobs` tiene FK a `books`, así que cada libro de
 * prueba se registra antes de encolar: es la misma regla que aplica la app al
 * importar.
 */
@RunWith(AndroidJUnit4::class)
class ConversionJobDaoTest {

    private lateinit var database: AudilibrosDatabase
    private lateinit var dao: ConversionJobDao

    @Before
    fun openInMemoryDatabase() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        database = Room.inMemoryDatabaseBuilder(context, AudilibrosDatabase::class.java).build()
        dao = database.conversionJobDao()
        registerBooks("libro")
    }

    private fun registerBooks(vararg bookIds: String) = runBlocking {
        bookIds.forEach { bookId ->
            database.bookDao().insert(
                BookEntity(
                    id = bookId,
                    title = bookId,
                    sourcePath = "sources/$bookId.epub",
                    addedAt = 0,
                ),
            )
        }
    }

    @After
    fun closeDatabase() {
        database.close()
    }

    @Test
    fun enqueueDejaLosCapitulosPendientesYSeObservanPorLibroEnOrden() = runBlocking {
        registerBooks("libro-a", "libro-b")
        dao.insertAll(
            listOf(
                job("libro-a", 2, updatedAt = 1),
                job("libro-a", 0, updatedAt = 1),
                job("libro-a", 1, updatedAt = 1),
                job("libro-b", 0, updatedAt = 1),
            ),
        )

        val ofBookA = dao.observeJobsForBook("libro-a").first()
        assertEquals(listOf(0, 1, 2), ofBookA.map { it.chapterIndex })
        assertTrue(ofBookA.all { it.state == JobState.PENDING })
        assertTrue(ofBookA.all { it.progress == 0 && it.attempts == 0 && it.error == null })

        val ofBookB = dao.observeJobsForBook("libro-b").first()
        assertEquals(listOf("libro-b"), ofBookB.map { it.bookId })
    }

    @Test
    fun reencolarLibroNoPisaUnCapituloYaTerminado() = runBlocking {
        dao.insertAll(listOf(job("libro", 0, updatedAt = 1)))
        dao.markRunning("libro", 0, now = 2)
        dao.markDone("libro", 0, audioPath = "/audio/0.ogg", sidecarPath = "/audio/0.json", now = 3)

        dao.insertAll(listOf(job("libro", 0, updatedAt = 99)))

        val stored = dao.find("libro", 0)!!
        assertEquals(JobState.DONE, stored.state)
        assertEquals("/audio/0.ogg", stored.audioPath)
        assertEquals("/audio/0.json", stored.sidecarPath)
        assertEquals(100, stored.progress)
        assertEquals(3L, stored.updatedAt)
    }

    @Test
    fun siguientePendienteEsElMasAntiguoYSaltaHechosYEnCurso() = runBlocking {
        dao.insertAll(
            listOf(
                job("libro", 2, updatedAt = 30),
                job("libro", 0, updatedAt = 10),
                job("libro", 1, updatedAt = 20),
            ),
        )

        assertEquals(0, dao.findFirstByState(JobState.PENDING)!!.chapterIndex)

        dao.markRunning("libro", 0, now = 40)
        assertEquals(1, dao.findFirstByState(JobState.PENDING)!!.chapterIndex)

        dao.markRunning("libro", 1, now = 50)
        dao.markDone("libro", 1, audioPath = "/a", sidecarPath = "/s", now = 60)
        assertEquals(2, dao.findFirstByState(JobState.PENDING)!!.chapterIndex)

        dao.markRunning("libro", 2, now = 65)
        dao.markDone("libro", 2, audioPath = "/a", sidecarPath = "/s", now = 70)
        assertNull(dao.findFirstByState(JobState.PENDING))
    }

    @Test
    fun losPendientesSeListanEnOrdenDeCola() = runBlocking {
        dao.insertAll(
            listOf(
                job("libro", 2, updatedAt = 30),
                job("libro", 0, updatedAt = 10),
                job("libro", 1, updatedAt = 20),
            ),
        )
        dao.markRunning("libro", 0, now = 40)

        assertEquals(listOf(1, 2), dao.findAllByState(JobState.PENDING).map { it.chapterIndex })

        dao.markRunning("libro", 1, now = 50)
        dao.markDone("libro", 1, audioPath = "/a", sidecarPath = "/s", now = 60)
        assertEquals(listOf(2), dao.findAllByState(JobState.PENDING).map { it.chapterIndex })
    }

    @Test
    fun marcarEnCursoRenuentaElIntentoYLimpiaErrorYProgreso() = runBlocking {
        dao.insertAll(listOf(job("libro", 0, updatedAt = 1)))
        dao.markRunning("libro", 0, now = 2)
        dao.updateProgress("libro", 0, progress = 37, now = 2)
        dao.markFailed("libro", 0, error = "el motor se quedó sin memoria", now = 3)

        val updated = dao.markRunning("libro", 0, now = 4)

        assertEquals(1, updated)
        val stored = dao.find("libro", 0)!!
        assertEquals(JobState.RUNNING, stored.state)
        assertEquals(2, stored.attempts)
        assertEquals(0, stored.progress)
        assertNull(stored.error)
        assertEquals(4L, stored.updatedAt)
    }

    @Test
    fun marcarEnCursoNoVuelveAPickearUnTrabajoEnCurso() = runBlocking {
        dao.insertAll(listOf(job("libro", 0, updatedAt = 1)))

        assertEquals(1, dao.markRunning("libro", 0, now = 2))
        val secondPick = dao.markRunning("libro", 0, now = 3)

        assertEquals(0, secondPick)
        val stored = dao.find("libro", 0)!!
        assertEquals(JobState.RUNNING, stored.state)
        assertEquals(1, stored.attempts)
        assertEquals(2L, stored.updatedAt)
    }

    @Test
    fun marcarEnCursoNoResucitaUnCapituloTerminado() = runBlocking {
        dao.insertAll(listOf(job("libro", 0, updatedAt = 1)))
        dao.markRunning("libro", 0, now = 2)
        dao.markDone("libro", 0, audioPath = "/audio/0.ogg", sidecarPath = "/audio/0.json", now = 3)

        val resurrect = dao.markRunning("libro", 0, now = 4)

        assertEquals(0, resurrect)
        val stored = dao.find("libro", 0)!!
        assertEquals(JobState.DONE, stored.state)
        assertEquals(100, stored.progress)
        assertEquals("/audio/0.ogg", stored.audioPath)
        assertEquals(1, stored.attempts)
        assertEquals(3L, stored.updatedAt)
    }

    @Test
    fun elProgresoDeUnTrabajoQueNoEstaEnCursoSeRechaza() = runBlocking {
        dao.insertAll(listOf(job("libro", 0, updatedAt = 1), job("libro", 1, updatedAt = 1)))

        assertEquals(0, dao.updateProgress("libro", 0, progress = 42, now = 2))
        assertEquals(0, dao.find("libro", 0)!!.progress)

        dao.markRunning("libro", 0, now = 3)
        dao.markDone("libro", 0, audioPath = "/a", sidecarPath = "/s", now = 4)
        assertEquals(0, dao.updateProgress("libro", 0, progress = 10, now = 5))
        assertEquals(100, dao.find("libro", 0)!!.progress)

        dao.markRunning("libro", 1, now = 3)
        dao.markFailed("libro", 1, error = "boom", now = 4)
        assertEquals(0, dao.updateProgress("libro", 1, progress = 10, now = 5))
        assertEquals(0, dao.find("libro", 1)!!.progress)
    }

    @Test
    fun unTrabajoFallidoSePuedeReintentar() = runBlocking {
        dao.insertAll(listOf(job("libro", 0, updatedAt = 1)))
        dao.markRunning("libro", 0, now = 2)
        dao.updateProgress("libro", 0, progress = 37, now = 3)
        dao.markFailed("libro", 0, error = "sin memoria", now = 4)

        val retried = dao.markRunning("libro", 0, now = 5)

        assertEquals(1, retried)
        val stored = dao.find("libro", 0)!!
        assertEquals(JobState.RUNNING, stored.state)
        assertEquals(2, stored.attempts)
        assertEquals(0, stored.progress)
        assertNull(stored.error)
    }

    @Test
    fun reintentarDevuelveLosFallidosAPendientesYLimpiaSuError() = runBlocking {
        dao.insertAll(listOf(job("libro", 0, updatedAt = 1), job("libro", 1, updatedAt = 1)))
        dao.markRunning("libro", 0, now = 2)
        dao.updateProgress("libro", 0, progress = 37, now = 3)
        dao.markFailed("libro", 0, error = "sin memoria", now = 4)

        val retried = dao.retryFailed("libro", now = 5)

        assertEquals(1, retried)
        val stored = dao.find("libro", 0)!!
        assertEquals(JobState.PENDING, stored.state)
        assertEquals(0, stored.progress)
        assertNull(stored.error)
        assertEquals(5L, stored.updatedAt)

        val untouched = dao.find("libro", 1)!!
        assertEquals(JobState.PENDING, untouched.state)
        assertEquals(1L, untouched.updatedAt)
    }

    @Test
    fun unFallidoReintentadoVuelveAPickearseYSumaIntento() = runBlocking {
        dao.insertAll(listOf(job("libro", 0, updatedAt = 1)))
        dao.markRunning("libro", 0, now = 2)
        dao.markFailed("libro", 0, error = "sin memoria", now = 3)

        assertEquals(1, dao.retryFailed("libro", now = 4))
        assertEquals(1, dao.markRunning("libro", 0, now = 5))

        val stored = dao.find("libro", 0)!!
        assertEquals(JobState.RUNNING, stored.state)
        assertEquals(2, stored.attempts)
        assertNull(stored.error)
    }

    @Test
    fun reintentarNoTocaLosCapitulosEnOtroEstado() = runBlocking {
        dao.insertAll(listOf(job("libro", 0, updatedAt = 1), job("libro", 1, updatedAt = 1)))
        dao.markRunning("libro", 0, now = 2)
        dao.markRunning("libro", 1, now = 2)
        dao.markDone("libro", 1, audioPath = "/a", sidecarPath = "/s", now = 3)

        assertEquals(0, dao.retryFailed("libro", now = 4))

        assertEquals(JobState.RUNNING, dao.find("libro", 0)!!.state)
        assertEquals(JobState.DONE, dao.find("libro", 1)!!.state)
    }

    @Test
    fun devolverAPendienteSoloTocaElRunningDelCapitulo() = runBlocking {
        dao.insertAll(listOf(job("libro", 0, updatedAt = 1), job("libro", 1, updatedAt = 1)))
        dao.markRunning("libro", 0, now = 2)
        dao.updateProgress("libro", 0, progress = 55, now = 3)

        val backToPending = dao.resetToPending("libro", 0, now = 4)

        assertEquals(1, backToPending)
        val stored = dao.find("libro", 0)!!
        assertEquals(JobState.PENDING, stored.state)
        assertEquals(0, stored.progress)
        assertEquals(4L, stored.updatedAt)

        val untouched = dao.find("libro", 1)!!
        assertEquals(JobState.PENDING, untouched.state)
        assertEquals(1L, untouched.updatedAt)

        assertEquals(0, dao.resetToPending("libro", 0, now = 5))
        assertEquals(0, dao.resetToPending("libro", 1, now = 5))
    }

    @Test
    fun trasDevolverAPendienteNoSeResucitaConDoneNiFallido() = runBlocking {
        dao.insertAll(listOf(job("libro", 0, updatedAt = 1)))
        dao.markRunning("libro", 0, now = 2)
        dao.resetToPending("libro", 0, now = 3)

        assertEquals(0, dao.markDone("libro", 0, audioPath = "/a", sidecarPath = "/s", now = 4))
        assertEquals(0, dao.markFailed("libro", 0, error = "tarde", now = 4))

        val stored = dao.find("libro", 0)!!
        assertEquals(JobState.PENDING, stored.state)
        assertNull(stored.audioPath)
        assertNull(stored.sidecarPath)
        assertNull(stored.error)
    }

    @Test
    fun marcarProgresoGuardaLoHechoYActualizaLaMarcaDeTiempo() = runBlocking {
        dao.insertAll(listOf(job("libro", 0, updatedAt = 1)))
        dao.markRunning("libro", 0, now = 2)

        val updated = dao.updateProgress("libro", 0, progress = 42, now = 7)

        assertEquals(1, updated)
        val stored = dao.find("libro", 0)!!
        assertEquals(42, stored.progress)
        assertEquals(7L, stored.updatedAt)
    }

    @Test
    fun marcarHechoGuardaRutasYProgresoFinal() = runBlocking {
        dao.insertAll(listOf(job("libro", 0, updatedAt = 1)))
        dao.markRunning("libro", 0, now = 2)

        val updated = dao.markDone(
            "libro",
            0,
            audioPath = "/audio/cap0.ogg",
            sidecarPath = "/audio/cap0.json",
            now = 8,
        )

        assertEquals(1, updated)
        val stored = dao.find("libro", 0)!!
        assertEquals(JobState.DONE, stored.state)
        assertEquals(100, stored.progress)
        assertEquals("/audio/cap0.ogg", stored.audioPath)
        assertEquals("/audio/cap0.json", stored.sidecarPath)
        assertNull(stored.error)
        assertEquals(8L, stored.updatedAt)
    }

    @Test
    fun marcarFallidoGuardaElError() = runBlocking {
        dao.insertAll(listOf(job("libro", 0, updatedAt = 1)))
        dao.markRunning("libro", 0, now = 2)

        val updated = dao.markFailed("libro", 0, error = "cancelado por timeout", now = 9)

        assertEquals(1, updated)
        val stored = dao.find("libro", 0)!!
        assertEquals(JobState.FAILED, stored.state)
        assertEquals("cancelado por timeout", stored.error)
        assertEquals(9L, stored.updatedAt)
    }

    @Test
    fun recuperarLosEnCursoLosDevuelveAPendientesYNoTocaElResto() = runBlocking {
        dao.insertAll(
            listOf(
                job("libro", 0, updatedAt = 10),
                job("libro", 1, updatedAt = 10),
                job("libro", 2, updatedAt = 10),
            ),
        )
        dao.markRunning("libro", 0, now = 20)
        dao.updateProgress("libro", 0, progress = 55, now = 21)
        dao.markRunning("libro", 1, now = 20)
        dao.markDone("libro", 1, audioPath = "/a", sidecarPath = "/s", now = 22)

        val recovered = dao.resetState(JobState.RUNNING, JobState.PENDING, now = 30)

        assertEquals(1, recovered)
        val interrupted = dao.find("libro", 0)!!
        assertEquals(JobState.PENDING, interrupted.state)
        assertEquals(0, interrupted.progress)
        assertEquals(1, interrupted.attempts)
        assertEquals(30L, interrupted.updatedAt)
        assertEquals(JobState.DONE, dao.find("libro", 1)!!.state)
        assertEquals(JobState.PENDING, dao.find("libro", 2)!!.state)
        assertEquals(10L, dao.find("libro", 2)!!.updatedAt)
    }

    @Test
    fun laObservacionReflejaCadaTransicion() = runBlocking {
        dao.insertAll(listOf(job("libro", 0, updatedAt = 1)))
        assertEquals(JobState.PENDING, dao.observeJobsForBook("libro").first().single().state)

        dao.markRunning("libro", 0, now = 2)
        assertEquals(JobState.RUNNING, dao.observeJobsForBook("libro").first().single().state)

        dao.markFailed("libro", 0, error = "boom", now = 3)
        val failed = dao.observeJobsForBook("libro").first().single()
        assertEquals(JobState.FAILED, failed.state)
        assertEquals("boom", failed.error)
    }

    @Test
    fun laColaGlobalUneLosTitulosYOrdenaRunningAntesQuePendientes() = runBlocking {
        database.bookDao().insert(
            BookEntity(
                id = "libro-cola",
                title = "Rayuela",
                sourcePath = "sources/libro-cola.epub",
                addedAt = 0,
            ),
        )
        database.chapterDao().insertAll(
            listOf(
                ChapterEntity("libro-cola", 0, "Uno"),
                ChapterEntity("libro-cola", 1, "Dos"),
                ChapterEntity("libro-cola", 2, "Tres"),
                ChapterEntity("libro-cola", 3, "Cuatro"),
                ChapterEntity("libro-cola", 4, null),
            ),
        )
        dao.insertAll(
            listOf(
                job("libro-cola", 0, updatedAt = 30),
                job("libro-cola", 1, updatedAt = 10),
                job("libro-cola", 2, updatedAt = 50, state = JobState.RUNNING).copy(progress = 64),
                job("libro-cola", 3, updatedAt = 5, state = JobState.DONE),
                job("libro-cola", 4, updatedAt = 6, state = JobState.FAILED),
            ),
        )

        val cola = dao.observeQueue().first()

        assertEquals(listOf(2, 1, 0), cola.map { it.chapterIndex })
        assertEquals(
            listOf(JobState.RUNNING, JobState.PENDING, JobState.PENDING),
            cola.map { it.state },
        )
        assertTrue(cola.all { it.bookId == "libro-cola" && it.bookTitle == "Rayuela" })
        assertEquals(listOf("Tres", "Dos", "Uno"), cola.map { it.chapterTitle })
        assertEquals(64, cola.first { it.chapterIndex == 2 }.progress)
        assertTrue(
            "Sólo se observan los trabajos activos: DONE y FAILED quedan fuera",
            cola.none { it.chapterIndex == 3 || it.chapterIndex == 4 },
        )
    }

    @Test
    fun laColaGlobalToleraUnCapituloSinTituloYGuardaSuProgreso() = runBlocking {
        database.bookDao().insert(
            BookEntity(
                id = "libro-cola",
                title = "Rayuela",
                sourcePath = "sources/libro-cola.epub",
                addedAt = 0,
            ),
        )
        val running = job("libro-cola", 0, updatedAt = 1, state = JobState.RUNNING)
            .copy(progress = 64)
        dao.insertAll(listOf(running))

        val fila = dao.observeQueue().first().single()

        assertEquals("Rayuela", fila.bookTitle)
        assertNull(fila.chapterTitle)
        assertEquals(64, fila.progress)
    }

    @Test
    fun elResumenPorLibroCuentaCadaEstadoYOrdenaActivosPrimero() = runBlocking {
        database.bookDao().insert(
            BookEntity(
                id = "libro-z",
                title = "Zeta",
                sourcePath = "sources/libro-z.epub",
                addedAt = 0,
            ),
        )
        database.bookDao().insert(
            BookEntity(
                id = "libro-a",
                title = "Alfa",
                sourcePath = "sources/libro-a.epub",
                addedAt = 0,
            ),
        )
        dao.insertAll(
            listOf(
                job("libro-z", 0, updatedAt = 1, state = JobState.DONE),
                job("libro-z", 1, updatedAt = 2, state = JobState.DONE),
                job("libro-a", 0, updatedAt = 3, state = JobState.PENDING),
                job("libro-a", 1, updatedAt = 4, state = JobState.FAILED),
                job("libro-a", 2, updatedAt = 5, state = JobState.EVICTED),
            ),
        )

        val resumenes = dao.observeSummaries().first()

        assertEquals(listOf("libro-a", "libro-z"), resumenes.map { it.bookId })
        val alfa = resumenes.first { it.bookId == "libro-a" }
        assertEquals("Alfa", alfa.bookTitle)
        assertEquals(1, alfa.pending)
        assertEquals(0, alfa.running)
        assertEquals(0, alfa.done)
        assertEquals(1, alfa.failed)
        assertEquals(1, alfa.evicted)
        assertEquals(3, alfa.total)
        assertEquals(1, alfa.activos)

        val zeta = resumenes.first { it.bookId == "libro-z" }
        assertEquals(2, zeta.done)
        assertEquals(2, zeta.total)
        assertEquals(100, zeta.porcentaje)
        assertTrue(zeta.completado)
    }

    private fun job(
        bookId: String,
        chapterIndex: Int,
        updatedAt: Long,
        state: JobState = JobState.PENDING,
    ) = ConversionJobEntity(
        bookId = bookId,
        chapterIndex = chapterIndex,
        state = state,
        updatedAt = updatedAt,
    )
}
