package com.artur282.audilibros.estadisticas

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.artur282.audilibros.AudilibrosApp
import com.artur282.audilibros.data.BookListeningRow
import com.artur282.audilibros.data.DailyListeningRow
import com.artur282.audilibros.data.ListeningSessionEntity
import com.artur282.audilibros.data.ListeningSessionRepository
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** Ventana temporal que ofrecen los chips de la lámina. */
enum class PeriodoEstadisticas(val dias: Int, val etiqueta: String) {
    SEMANA(7, "Semana"),
    MES(30, "Mes"),
    HISTORICO(VENTANA_HISTORICA, "Histórico"),
}

/** Una sesión cerrada lista para pintar en el historial. */
data class FilaDeHistorial(
    val bookId: String,
    val titulo: String,
    val startedAt: Long,
    val listenedMs: Long,
    val etiqueta: String,
)

/** Barra ya agregada (un día o una semana) y en orden de pintado. */
data class BarraDeActividad(
    val etiqueta: String,
    val totalMs: Long,
    val resaltada: Boolean,
)

/** Agregado que consume la pantalla de estadísticas. */
data class ListeningStats(
    val totalMs: Long = 0,
    val sessions: Int = 0,
    val rachaDias: Int = 0,
    val promedioDiarioMs: Long = 0,
    val porLibro: List<BookListeningRow> = emptyList(),
    val porDia: List<BarraDeActividad> = emptyList(),
    val historial: List<FilaDeHistorial> = emptyList(),
)

/** Estado observable de la pantalla de estadísticas. */
data class EstadisticasUiState(
    val cargando: Boolean = true,
    val periodo: PeriodoEstadisticas = PeriodoEstadisticas.SEMANA,
    val stats: ListeningStats = ListeningStats(),
)

/**
 * Dueño de las estadísticas de escucha: combina los agregados SQL del
 * repositorio (totales, ranking y serie diaria) y calcula en Kotlin puro la
 * racha, el promedio diario y las barras que pinta la pantalla.
 *
 * [hoy] y [zona] son inyectables para los tests; el reloj del repositorio fija
 * la ventana de `observePerDay`.
 */
class EstadisticasViewModel(
    private val sessions: ListeningSessionRepository,
    private val hoy: () -> LocalDate = { LocalDate.now() },
    private val zona: ZoneId = ZoneId.systemDefault(),
) : ViewModel() {

    private val _uiState = MutableStateFlow(EstadisticasUiState())
    val uiState: StateFlow<EstadisticasUiState> = _uiState.asStateFlow()

    private val periodo = MutableStateFlow(PeriodoEstadisticas.SEMANA)

    init {
        @OptIn(ExperimentalCoroutinesApi::class)
        val serie = periodo.flatMapLatest { sessions.observePerDay(it.dias) }
        viewModelScope.launch {
            combine(
                sessions.observeTotalMs(),
                sessions.observeHistory(),
                periodo,
                serie,
                sessions.observePerBook(),
            ) { totalMs, historial, ventana, dias, porLibro ->
                statsDe(totalMs, historial, dias, porLibro, ventana, hoy(), zona)
            }.collect { stats ->
                _uiState.update { it.copy(cargando = false, stats = stats) }
            }
        }
        viewModelScope.launch {
            periodo.collect { ventana -> _uiState.update { it.copy(periodo = ventana) } }
        }
    }

    fun onPeriodo(nuevo: PeriodoEstadisticas) {
        periodo.value = nuevo
    }

    companion object {
        fun factory(app: AudilibrosApp): ViewModelProvider.Factory = viewModelFactory {
            initializer { EstadisticasViewModel(app.listeningSessions) }
        }
    }
}

/** Agrega las filas del repositorio en el [ListeningStats] de la pantalla. */
internal fun statsDe(
    totalMs: Long,
    historial: List<ListeningSessionEntity>,
    serie: List<DailyListeningRow>,
    porLibro: List<BookListeningRow>,
    periodo: PeriodoEstadisticas,
    hoy: LocalDate,
    zona: ZoneId,
): ListeningStats {
    val diasActivos = historial.mapTo(mutableSetOf()) { diaLocal(it.startedAt, zona) }
    val titulos = porLibro.associate { it.bookId to it.title }
    return ListeningStats(
        totalMs = totalMs,
        sessions = historial.size,
        rachaDias = rachaDeDias(diasActivos, hoy),
        promedioDiarioMs = if (diasActivos.isEmpty()) 0L else totalMs / diasActivos.size,
        porLibro = porLibro,
        porDia = barrasDeActividad(serie, periodo, hoy),
        historial = historial.map { sesion ->
            FilaDeHistorial(
                bookId = sesion.bookId,
                titulo = titulos[sesion.bookId] ?: sesion.bookId,
                startedAt = sesion.startedAt,
                listenedMs = sesion.listenedMs,
                etiqueta = etiquetaDeSesion(sesion.startedAt, hoy, zona),
            )
        },
    )
}

/**
 * Días consecutivos con escucha contando hacia atrás desde hoy; si hoy aún no
 * hay escucha, la racha sigue viva desde ayer (aún puede escucharse hoy).
 */
internal fun rachaDeDias(diasActivos: Set<LocalDate>, hoy: LocalDate): Int {
    var dia = if (hoy in diasActivos) hoy else hoy.minusDays(1)
    var racha = 0
    while (dia in diasActivos) {
        racha++
        dia = dia.minusDays(1)
    }
    return racha
}

/** Barras del gráfico: días de la ventana, o semanas si el periodo es histórico. */
internal fun barrasDeActividad(
    serie: List<DailyListeningRow>,
    periodo: PeriodoEstadisticas,
    hoy: LocalDate,
): List<BarraDeActividad> {
    val totales = serie.associate { LocalDate.parse(it.day) to it.totalMs }
    return when (periodo) {
        PeriodoEstadisticas.HISTORICO -> barrasSemanales(totales)
        else -> barrasDiarias(totales, periodo.dias, hoy)
    }
}

private fun barrasDiarias(
    totales: Map<LocalDate, Long>,
    dias: Int,
    hoy: LocalDate,
): List<BarraDeActividad> {
    val inicio = hoy.minusDays((dias - 1).toLong())
    return (0 until dias)
        .map { indice ->
            val dia = inicio.plusDays(indice.toLong())
            BarraDeActividad(
                etiqueta = etiquetaDeDia(dia),
                totalMs = totales[dia] ?: 0L,
                resaltada = false,
            )
        }
        .marcarMaximo()
}

private fun barrasSemanales(totales: Map<LocalDate, Long>): List<BarraDeActividad> =
    totales.entries
        .groupBy({ it.key.with(DayOfWeek.MONDAY) }) { it.value }
        .toSortedMap()
        .map { (lunes, sumas) ->
            BarraDeActividad(
                etiqueta = etiquetaDeSemana(lunes),
                totalMs = sumas.sum(),
                resaltada = false,
            )
        }
        .takeLast(MAX_BARRAS_SEMANALES)
        .marcarMaximo()

/** Resalta la barra mayor (la que lleva el valor a la vista) si hay datos. */
private fun List<BarraDeActividad>.marcarMaximo(): List<BarraDeActividad> {
    val maximo = maxOfOrNull { it.totalMs } ?: 0L
    if (maximo == 0L) return this
    return map { if (it.totalMs == maximo) it.copy(resaltada = true) else it }
}

/** Duración partida en horas y minutos completos (los segundos no se pintan). */
data class HorasYMinutos(val horas: Long, val minutos: Long)

internal fun horasYMinutos(ms: Long): HorasYMinutos {
    val totalMinutos = ms / MILISEGUNDOS_POR_MINUTO
    return HorasYMinutos(horas = totalMinutos / MINUTOS_POR_HORA, minutos = totalMinutos % MINUTOS_POR_HORA)
}

/** "0 min", "45 min", "1 h" o "1 h 15 min". */
internal fun duracionCorta(ms: Long): String {
    val (horas, minutos) = horasYMinutos(ms)
    return when {
        horas == 0L -> "$minutos min"
        minutos == 0L -> "$horas h"
        else -> "$horas h $minutos min"
    }
}

/** "Hoy · 14:15", "Ayer · 21:40" o "10 sep · 08:20". */
internal fun etiquetaDeSesion(startedAt: Long, hoy: LocalDate, zona: ZoneId): String {
    val momento = Instant.ofEpochMilli(startedAt).atZone(zona)
    val dia = momento.toLocalDate()
    val prefijo = when (dia) {
        hoy -> "Hoy"
        hoy.minusDays(1) -> "Ayer"
        else -> "${dia.dayOfMonth} ${MESES_CORTOS[dia.monthValue - 1]}"
    }
    return "$prefijo · %02d:%02d".format(momento.hour, momento.minute)
}

private fun etiquetaDeDia(dia: LocalDate): String = DIAS_CORTOS[dia.dayOfWeek.value - 1]

private fun etiquetaDeSemana(lunes: LocalDate): String =
    "${lunes.dayOfMonth} ${MESES_CORTOS[lunes.monthValue - 1]}"

private fun diaLocal(startedAt: Long, zona: ZoneId): LocalDate =
    Instant.ofEpochMilli(startedAt).atZone(zona).toLocalDate()

private val DIAS_CORTOS = listOf("Lun", "Mar", "Mié", "Jue", "Vie", "Sáb", "Dom")

private val MESES_CORTOS = listOf(
    "ene", "feb", "mar", "abr", "may", "jun",
    "jul", "ago", "sep", "oct", "nov", "dic",
)

private const val VENTANA_HISTORICA = 36_500
private const val MAX_BARRAS_SEMANALES = 26
private const val MILISEGUNDOS_POR_MINUTO = 60_000L
private const val MINUTOS_POR_HORA = 60L
