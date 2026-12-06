package com.artur282.aurea.diagnostico

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.artur282.aurea.AureaApp
import com.artur282.aurea.core.metrics.BenchmarkCalculator
import com.artur282.aurea.core.metrics.BenchmarkSummary
import com.artur282.aurea.core.metrics.ConversionMetric
import com.artur282.aurea.core.metrics.toBenchmarkSample
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Estado observable del diagnóstico. [metricas] viene de más reciente a más
 * vieja; [resumen] se recalcula con [BenchmarkCalculator] a partir de
 * pared/audio, no del RTF persistido.
 */
data class DiagnosticoUiState(
    val cargando: Boolean = true,
    val metricas: List<ConversionMetric> = emptyList(),
    val resumen: BenchmarkSummary = BenchmarkSummary(),
    val error: String? = null,
) {
    /** Mayor heap pico entre los capítulos; 0 si todavía no hay métricas. */
    val heapPicoBytes: Long get() = metricas.maxOfOrNull { it.heapPeakBytes } ?: 0

    /** Mayor nativo pico; `null` si el sistema nunca expuso la memoria nativa. */
    val nativoPicoBytes: Long?
        get() = metricas.map { it.nativePeakBytes }.filter { it >= 0 }.maxOrNull()
}

/**
 * Dueño de la pantalla de diagnóstico: lee `filesDir/metrics/conversion.jsonl`,
 * ordena las métricas, calcula los agregados y produce el Markdown de
 * exportación. El repositorio y el dispatcher son inyectables para los tests.
 */
class DiagnosticoViewModel(
    private val repository: ConversionMetricsRepository,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
    private val clock: () -> Long = System::currentTimeMillis,
) : ViewModel() {

    private val _uiState = MutableStateFlow(DiagnosticoUiState())
    val uiState: StateFlow<DiagnosticoUiState> = _uiState.asStateFlow()

    init {
        cargar()
    }

    /** Relee el archivo para ver capítulos convertidos desde la última visita. */
    fun onRefrescar() = cargar()

    /** El documento Markdown con el estado cargado, listo para el SAF. */
    fun markdown(): String = DiagnosticoMarkdown.render(
        metricas = _uiState.value.metricas,
        generadoEnMs = clock(),
    )

    private fun cargar() {
        viewModelScope.launch {
            _uiState.update { it.copy(cargando = it.metricas.isEmpty(), error = null) }
            val metricas = try {
                withContext(ioDispatcher) { repository.load() }
                    .sortedWith(
                        compareByDescending<ConversionMetric> { it.timestampMs }
                            .thenByDescending { it.chapterIndex },
                    )
            } catch (cancellation: CancellationException) {
                throw cancellation
            } catch (error: Exception) {
                _uiState.update {
                    it.copy(
                        cargando = false,
                        error = error.message?.takeIf(String::isNotBlank)
                            ?: "No se pudieron leer las métricas de conversión",
                    )
                }
                return@launch
            }
            _uiState.update {
                it.copy(
                    cargando = false,
                    metricas = metricas,
                    resumen = BenchmarkCalculator.summarize(metricas.map { metrica -> metrica.toBenchmarkSample() }),
                )
            }
        }
    }

    companion object {
        fun factory(app: AureaApp): ViewModelProvider.Factory = viewModelFactory {
            initializer {
                DiagnosticoViewModel(ConversionMetricsRepository.forContext(app))
            }
        }
    }
}
