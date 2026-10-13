package com.artur282.audilibros.estadisticas

import com.artur282.audilibros.data.FakeListeningSessionDao
import com.artur282.audilibros.data.ListeningSessionEntity
import com.artur282.audilibros.data.ListeningSessionRepository
import java.time.LocalDate
import java.time.ZoneId
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/**
 * Contrato de [EstadisticasViewModel] con el DAO falso en memoria: agregados
 * sólo de sesiones cerradas, racha y promedio en Kotlin puro, series de barras
 * por día/semana con los huecos rellenados, historial con el título del libro
 * y el formato de duraciones y fechas de la pantalla.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class EstadisticasViewModelTest {

    private val dispatcher = StandardTestDispatcher()
    private val zona: ZoneId = ZoneId.systemDefault()
    private val hoy: LocalDate = LocalDate.of(2026, 9, 12)
    private lateinit var dao: FakeListeningSessionDao

    @Before
    fun configurar() {
        Dispatchers.setMain(dispatcher)
        dao = FakeListeningSessionDao()
        dao.titulos = mapOf("libro-a" to "Rayuela", "libro-b" to "Ficciones")
    }

    @After
    fun restaurar() {
        Dispatchers.resetMain()
    }

    @Test
    fun `agrega totales ranking e historial solo con sesiones cerradas`() = runTest(dispatcher) {
        dao.insert(sesion("libro-a", hoy, hora = 10, duracionMin = 60))
        dao.insert(sesion("libro-a", hoy, hora = 18, duracionMin = 30))
        dao.insert(sesion("libro-b", hoy, hora = 12, duracionMin = 40))
        dao.insert(ListeningSessionEntity(bookId = "libro-b", startedAt = instante(hoy, 20)))

        val viewModel = viewModel()
        advanceUntilIdle()

        val state = viewModel.uiState.value
        assertEquals(7_800_000L, state.stats.totalMs)
        assertEquals(3, state.stats.sessions)
        assertEquals(
            listOf("libro-a" to 5_400_000L, "libro-b" to 2_400_000L),
            state.stats.porLibro.map { it.bookId to it.totalMs },
        )
        assertEquals(listOf("Rayuela", "Ficciones"), state.stats.porLibro.map { it.title })
        assertEquals(listOf("Rayuela", "Ficciones", "Rayuela"), state.stats.historial.map { it.titulo })
        assertEquals("Hoy · 18:00", state.stats.historial.first().etiqueta)
        assertFalse(state.cargando)
    }

    @Test
    fun `la racha cuenta los dias consecutivos hasta hoy`() = runTest(dispatcher) {
        dao.insert(sesion("libro-a", hoy, hora = 9, duracionMin = 20))
        dao.insert(sesion("libro-a", hoy.minusDays(1), hora = 9, duracionMin = 20))
        dao.insert(sesion("libro-a", hoy.minusDays(2), hora = 9, duracionMin = 20))
        dao.insert(sesion("libro-a", hoy.minusDays(4), hora = 9, duracionMin = 20))

        val viewModel = viewModel()
        advanceUntilIdle()

        assertEquals(3, viewModel.uiState.value.stats.rachaDias)
    }

    @Test
    fun `sin escucha hoy la racha sigue viva desde ayer`() = runTest(dispatcher) {
        dao.insert(sesion("libro-a", hoy.minusDays(1), hora = 9, duracionMin = 20))
        dao.insert(sesion("libro-a", hoy.minusDays(2), hora = 9, duracionMin = 20))

        val viewModel = viewModel()
        advanceUntilIdle()

        assertEquals(2, viewModel.uiState.value.stats.rachaDias)
    }

    @Test
    fun `sin dias activos la racha y el promedio son cero`() = runTest(dispatcher) {
        val viewModel = viewModel()
        advanceUntilIdle()

        assertEquals(0, viewModel.uiState.value.stats.rachaDias)
        assertEquals(0L, viewModel.uiState.value.stats.promedioDiarioMs)
        assertTrue(viewModel.uiState.value.stats.porDia.all { it.totalMs == 0L })
    }

    @Test
    fun `el promedio diario divide el total entre los dias con escucha`() = runTest(dispatcher) {
        dao.insert(sesion("libro-a", hoy, hora = 9, duracionMin = 60))
        dao.insert(sesion("libro-a", hoy.minusDays(1), hora = 9, duracionMin = 30))

        val viewModel = viewModel()
        advanceUntilIdle()

        assertEquals(45 * 60_000L, viewModel.uiState.value.stats.promedioDiarioMs)
    }

    @Test
    fun `las barras de la semana rellenan los dias sin escucha`() = runTest(dispatcher) {
        dao.insert(sesion("libro-a", hoy, hora = 9, duracionMin = 60))
        dao.insert(sesion("libro-a", hoy.minusDays(6), hora = 9, duracionMin = 30))

        val viewModel = viewModel()
        advanceUntilIdle()

        val barras = viewModel.uiState.value.stats.porDia
        assertEquals(7, barras.size)
        assertEquals(30 * 60_000L, barras.first().totalMs)
        assertEquals(0L, barras[1].totalMs)
        assertEquals(60 * 60_000L, barras.last().totalMs)
        assertEquals(listOf("Dom", "Lun", "Mar", "Mié", "Jue", "Vie", "Sáb"), barras.map { it.etiqueta })
        assertTrue(barras.last().resaltada)
        assertFalse(barras.first().resaltada)
    }

    @Test
    fun `cambiar de periodo rehace las barras`() = runTest(dispatcher) {
        dao.insert(sesion("libro-a", hoy, hora = 9, duracionMin = 60))
        dao.insert(sesion("libro-a", hoy.minusDays(10), hora = 9, duracionMin = 30))

        val viewModel = viewModel()
        advanceUntilIdle()
        assertEquals(7, viewModel.uiState.value.stats.porDia.size)

        viewModel.onPeriodo(PeriodoEstadisticas.MES)
        advanceUntilIdle()
        assertEquals(30, viewModel.uiState.value.stats.porDia.size)
        assertEquals(30 * 60_000L, viewModel.uiState.value.stats.porDia[19].totalMs)

        viewModel.onPeriodo(PeriodoEstadisticas.HISTORICO)
        advanceUntilIdle()
        val semanal = viewModel.uiState.value.stats.porDia
        assertEquals(2, semanal.size)
        assertEquals(30 * 60_000L, semanal.first().totalMs)
        assertEquals(60 * 60_000L, semanal.last().totalMs)
    }

    @Test
    fun `formatea duraciones en horas y minutos`() {
        assertEquals("0 min", duracionCorta(0))
        assertEquals("45 min", duracionCorta(45 * 60_000L))
        assertEquals("1 h", duracionCorta(60 * 60_000L))
        assertEquals("1 h 15 min", duracionCorta(75 * 60_000L))
        assertEquals("42 h 18 min", duracionCorta((42 * 60 + 18) * 60_000L))

        val partes = horasYMinutos((42 * 60 + 18) * 60_000L)
        assertEquals(42L, partes.horas)
        assertEquals(18L, partes.minutos)
    }

    @Test
    fun `etiqueta las sesiones en hoy ayer y fecha corta`() {
        assertEquals("Hoy · 10:30", etiquetaDeSesion(instante(hoy, 10, 30), hoy, zona))
        assertEquals(
            "Ayer · 21:05",
            etiquetaDeSesion(instante(hoy.minusDays(1), 21, 5), hoy, zona),
        )
        assertEquals(
            "10 sep · 08:20",
            etiquetaDeSesion(instante(LocalDate.of(2026, 9, 10), 8, 20), hoy, zona),
        )
    }

    private fun viewModel(): EstadisticasViewModel = EstadisticasViewModel(
        sessions = ListeningSessionRepository(dao) { instante(hoy, 12) },
        hoy = { hoy },
        zona = zona,
    )

    private fun sesion(
        bookId: String,
        dia: LocalDate,
        hora: Int,
        duracionMin: Int,
    ): ListeningSessionEntity {
        val inicio = instante(dia, hora)
        return ListeningSessionEntity(
            bookId = bookId,
            startedAt = inicio,
            endedAt = inicio + duracionMin * 60_000L,
            listenedMs = duracionMin * 60_000L,
        )
    }

    private fun instante(dia: LocalDate, hora: Int, minuto: Int = 0): Long =
        dia.atTime(hora, minuto).atZone(zona).toInstant().toEpochMilli()
}
