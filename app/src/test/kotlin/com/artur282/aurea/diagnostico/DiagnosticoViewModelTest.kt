package com.artur282.aurea.diagnostico

import com.artur282.aurea.core.metrics.ConversionMetric
import java.io.File
import java.time.Instant
import java.util.TimeZone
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
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

/**
 * Contrato de [DiagnosticoViewModel]: carga el archivo, ordena de más reciente
 * a más vieja, agrega en Kotlin puro, refresca y produce el Markdown con el
 * reloj inyectado.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class DiagnosticoViewModelTest {

    @get:Rule
    val temp = TemporaryFolder()

    private val dispatcher = StandardTestDispatcher()
    private lateinit var repository: ConversionMetricsRepository
    private lateinit var zonaOriginal: TimeZone

    @Before
    fun configurar() {
        Dispatchers.setMain(dispatcher)
        zonaOriginal = TimeZone.getDefault()
        TimeZone.setDefault(TimeZone.getTimeZone("UTC"))
        repository = ConversionMetricsRepository(
            File(File(temp.root, "metrics"), ConversionMetricsRepository.FILE_NAME),
        )
    }

    @After
    fun restaurar() {
        TimeZone.setDefault(zonaOriginal)
        Dispatchers.resetMain()
    }

    @Test
    fun `carga ordena y agrega las metricas`() = runTest(dispatcher) {
        repository.append(
            metrica(chapterIndex = 1, timestampMs = 1_000, wallMs = 2_000, audioMs = 4_000),
        )
        repository.append(
            metrica(
                chapterIndex = 0,
                timestampMs = 3_000,
                wallMs = 1_000,
                audioMs = 10_000,
                heapPeakBytes = 200L * MB,
                nativePeakBytes = ConversionMetric.NATIVE_UNKNOWN,
            ),
        )

        val viewModel = DiagnosticoViewModel(repository, ioDispatcher = dispatcher)
        advanceUntilIdle()

        val state = viewModel.uiState.value
        assertFalse(state.cargando)
        assertNull(state.error)
        assertEquals(listOf(0, 1), state.metricas.map { it.chapterIndex })
        assertEquals(2, state.resumen.count)
        assertEquals(0.3, state.resumen.meanRtf, 1e-9)
        assertEquals(0.1, state.resumen.minRtf, 1e-9)
        assertEquals(0.5, state.resumen.maxRtf, 1e-9)
        assertEquals(3_000L, state.resumen.totalWallMs)
        assertEquals(14_000L, state.resumen.totalAudioMs)
        assertEquals(200L * MB, state.heapPicoBytes)
        assertEquals(100L * MB, state.nativoPicoBytes ?: 0L)
    }

    @Test
    fun `refrescar incorpora una metrica nueva`() = runTest(dispatcher) {
        repository.append(metrica(chapterIndex = 0, timestampMs = 1_000))
        val viewModel = DiagnosticoViewModel(repository, ioDispatcher = dispatcher)
        advanceUntilIdle()
        assertEquals(1, viewModel.uiState.value.metricas.size)

        repository.append(metrica(chapterIndex = 1, timestampMs = 2_000))
        viewModel.onRefrescar()
        advanceUntilIdle()

        assertEquals(2, viewModel.uiState.value.metricas.size)
        assertEquals(listOf(1, 0), viewModel.uiState.value.metricas.map { it.chapterIndex })
    }

    @Test
    fun `sin archivo el estado queda vacio y sin error`() = runTest(dispatcher) {
        val viewModel = DiagnosticoViewModel(repository, ioDispatcher = dispatcher)
        advanceUntilIdle()

        val state = viewModel.uiState.value
        assertFalse(state.cargando)
        assertTrue(state.metricas.isEmpty())
        assertEquals(0, state.resumen.count)
        assertNull(state.error)
        assertNull(state.nativoPicoBytes)
    }

    @Test
    fun `el markdown usa el reloj inyectado y las metricas cargadas`() = runTest(dispatcher) {
        repository.append(metrica(chapterIndex = 0, timestampMs = 1_000))
        val generadoEn = Instant.parse("2026-12-05T14:33:00Z").toEpochMilli()

        val viewModel = DiagnosticoViewModel(
            repository = repository,
            ioDispatcher = dispatcher,
            clock = { generadoEn },
        )
        advanceUntilIdle()

        val markdown = viewModel.markdown()
        assertTrue(markdown.contains("Generado el 05/12/2026 14:33 · 1 capítulo(s) medido(s)"))
        assertTrue(markdown.contains("| libro-a | 1 | ef_dora |"))
    }

    private fun metrica(
        chapterIndex: Int,
        timestampMs: Long,
        wallMs: Long = 5_000,
        audioMs: Long = 10_000,
        heapPeakBytes: Long = 100L * MB,
        nativePeakBytes: Long = 100L * MB,
    ): ConversionMetric = ConversionMetric(
        bookId = "libro-a",
        chapterIndex = chapterIndex,
        timestampMs = timestampMs,
        wallMs = wallMs,
        audioMs = audioMs,
        rtf = wallMs.toDouble() / audioMs,
        heapPeakBytes = heapPeakBytes,
        nativePeakBytes = nativePeakBytes,
        voice = "ef_dora",
    )

    private companion object {
        const val MB = 1024L * 1024L
    }
}
