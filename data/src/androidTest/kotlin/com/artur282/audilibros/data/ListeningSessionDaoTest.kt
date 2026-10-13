package com.artur282.audilibros.data

import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import java.time.Instant
import java.time.ZoneId
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Contrato de [ListeningSessionDao] contra una base de datos en memoria: las
 * sumas y agrupaciones de las estadísticas (fase 6) sólo cuentan sesiones
 * cerradas, el ranking por libro cruza `books` para llevar el título y la
 * serie diaria agrupa con `date(..., 'unixepoch', 'localtime')`.
 *
 * Escrito, no ejecutado en esta tarea (la oleada final corre los
 * instrumentados).
 */
@RunWith(AndroidJUnit4::class)
class ListeningSessionDaoTest {

    private lateinit var database: AudilibrosDatabase
    private lateinit var sessions: ListeningSessionDao

    @Before
    fun openInMemoryDatabase() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        database = Room.inMemoryDatabaseBuilder(context, AudilibrosDatabase::class.java).build()
        sessions = database.listeningSessionDao()
    }

    @After
    fun closeDatabase() {
        database.close()
    }

    @Test
    fun lasSumasSoloCuentanSesionesCerradas() = runBlocking {
        registrarLibro("libro-a", "Libro A")
        registrarLibro("libro-b", "Libro B")
        sessions.insert(sesion("libro-a", endedAt = 10_000, listenedMs = 60_000))
        sessions.insert(sesion("libro-a", endedAt = null, listenedMs = 0))
        sessions.insert(sesion("libro-b", endedAt = 20_000, listenedMs = 30_000))

        assertEquals(90_000L, sessions.observeTotalMs().first())
        assertEquals(2, sessions.observeHistory().first().size)
    }

    @Test
    fun elRankingPorLibroCruzaElTituloYOrdenaPorTiempo() = runBlocking {
        registrarLibro("libro-a", "Libro A")
        registrarLibro("libro-b", "Libro B")
        sessions.insert(sesion("libro-a", endedAt = 1, listenedMs = 60_000))
        sessions.insert(sesion("libro-a", endedAt = 2, listenedMs = 30_000))
        sessions.insert(sesion("libro-b", endedAt = 3, listenedMs = 120_000))
        sessions.insert(sesion("libro-b", endedAt = null, listenedMs = 0))

        val filas = sessions.observePerBook().first()

        assertEquals(
            listOf("libro-b" to 120_000L, "libro-a" to 90_000L),
            filas.map { it.bookId to it.totalMs },
        )
        assertEquals("Libro B", filas.first().title)
    }

    @Test
    fun elHistorialOrdenaLoMasRecientePrimeroYExcluyeAbiertas() = runBlocking {
        registrarLibro("libro-a", "Libro A")
        sessions.insert(sesion("libro-a", startedAt = 1_000, endedAt = 2_000, listenedMs = 1_000))
        sessions.insert(sesion("libro-a", startedAt = 5_000, endedAt = null, listenedMs = 0))
        sessions.insert(sesion("libro-a", startedAt = 3_000, endedAt = 4_000, listenedMs = 1_000))

        assertEquals(
            listOf(3_000L, 1_000L),
            sessions.observeHistory().first().map { it.startedAt },
        )
    }

    @Test
    fun laSerieDiariaAgrupaEnFechaLocalYRespetaLaVentana() = runBlocking {
        registrarLibro("libro-a", "Libro A")
        val startedAt = 1_800_000_000_000L
        sessions.insert(
            sesion("libro-a", startedAt = startedAt - 86_400_000, endedAt = startedAt, listenedMs = 10_000),
        )
        sessions.insert(
            sesion("libro-a", startedAt = startedAt, endedAt = startedAt + 1_000, listenedMs = 20_000),
        )
        sessions.insert(sesion("libro-a", startedAt = startedAt, endedAt = null, listenedMs = 0))


        val ayer = fechaLocal(startedAt - 86_400_000)
        val hoy = fechaLocal(startedAt)
        val todas = sessions.observePerDay(sinceMs = 0).first()
        assertEquals(listOf(ayer, hoy), todas.map { it.day })
        assertEquals(listOf(10_000L, 20_000L), todas.map { it.totalMs })

        val desdeHoy = sessions.observePerDay(sinceMs = startedAt).first()
        assertEquals(hoy, desdeHoy.single().day)
        assertEquals(20_000L, desdeHoy.single().totalMs)
    }

    private fun registrarLibro(id: String, title: String) = runBlocking {
        database.bookDao().insert(
            BookEntity(id = id, title = title, sourcePath = "sources/$id.epub", addedAt = 0),
        )
    }

    private fun sesion(
        bookId: String,
        startedAt: Long = 0,
        endedAt: Long?,
        listenedMs: Long,
    ) = ListeningSessionEntity(
        bookId = bookId,
        startedAt = startedAt,
        endedAt = endedAt,
        listenedMs = listenedMs,
    )

    private fun fechaLocal(ms: Long): String =
        Instant.ofEpochMilli(ms).atZone(ZoneId.systemDefault()).toLocalDate().toString()
}
