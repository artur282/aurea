package com.artur282.aurea.estadisticas

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.artur282.aurea.R
import com.artur282.aurea.data.BookListeningRow
import com.artur282.aurea.ui.kit.BarraProgreso
import com.artur282.aurea.ui.kit.BloqueShimmer
import com.artur282.aurea.ui.kit.CabeceraSeccion
import com.artur282.aurea.ui.kit.ChipFiltro
import com.artur282.aurea.ui.kit.EstadoVacio
import com.artur282.aurea.ui.kit.PortadaLibro
import com.artur282.aurea.ui.kit.RadioTarjeta
import com.artur282.aurea.ui.theme.EstiloTiempo
import com.artur282.aurea.ui.theme.coloresAurea

/** Tag del gráfico de barras para los tests instrumentados. */
const val TAG_GRAFICO_ACTIVIDAD = "grafico-actividad"

/** Tag del ranking por libro para los tests instrumentados. */
const val TAG_RANKING_LIBROS = "ranking-libros"

/**
 * Estadísticas e historial de escucha (fase 6, rediseño fase 8): total
 * escuchado, racha, promedio diario, barras por día/semana, ranking por libro
 * e historial de sesiones, todo en tarjetas como la lámina.
 *
 * No hay «distribución de velocidad» ni «género dominante» porque la sesión no
 * guarda esos datos y no se migra el esquema por cosmética.
 */
@Composable
fun PantallaEstadisticas(
    viewModel: EstadisticasViewModel,
    modifier: Modifier = Modifier,
) {
    val state by viewModel.uiState.collectAsState()
    ContenidoEstadisticas(
        state = state,
        onPeriodo = viewModel::onPeriodo,
        modifier = modifier,
    )
}

/** Parte presentacional: estado inmutable y callbacks, sin ViewModel. */
@Composable
internal fun ContenidoEstadisticas(
    state: EstadisticasUiState,
    onPeriodo: (PeriodoEstadisticas) -> Unit,
    modifier: Modifier = Modifier,
) {
    if (state.cargando) {
        EsqueletoEstadisticas(modifier)
        return
    }
    if (state.stats.totalMs == 0L && state.stats.historial.isEmpty()) {
        EstadoVacio(
            icono = androidx.compose.ui.res.painterResource(R.drawable.ic_headphones),
            titulo = "Todavía no hay actividad",
            texto = "Escuchá un capítulo y tus horas aparecerán acá.",
            modifier = modifier.fillMaxSize(),
        )
        return
    }
    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item { SelectorDePeriodo(state.periodo, onPeriodo) }
        item { TarjetaTotal(state.stats) }
        item { FilaDeMetricas(state.stats) }
        item { TarjetaActividad(state.stats) }
        if (state.stats.porLibro.isNotEmpty()) {
            item { TarjetaRanking(state.stats.porLibro) }
        }
        item {
            CabeceraSeccion(
                titulo = "Historial de sesiones",
                modifier = Modifier.padding(top = 4.dp),
            )
        }
        if (state.stats.historial.isEmpty()) {
            item { HistorialVacio() }
        } else {
            items(state.stats.historial, key = { "${it.bookId}:${it.startedAt}" }) { fila ->
                RenglonHistorial(fila)
            }
        }
    }
}

@Composable
private fun SelectorDePeriodo(
    actual: PeriodoEstadisticas,
    onPeriodo: (PeriodoEstadisticas) -> Unit,
) {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        PeriodoEstadisticas.entries.forEach { periodo ->
            ChipFiltro(
                texto = etiquetaDePeriodo(periodo),
                seleccionado = periodo == actual,
                onClick = { onPeriodo(periodo) },
            )
        }
    }
}

@Composable
private fun TarjetaTotal(stats: ListeningStats) {
    val (horas, minutos) = horasYMinutos(stats.totalMs)
    Surface(
        shape = RoundedCornerShape(RadioTarjeta),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier.padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_headphones),
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(20.dp),
                )
                Text(
                    text = "Tiempo total escuchado",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Row(verticalAlignment = Alignment.Bottom) {
                CifraGrande(horas.toString())
                Text(
                    text = " h ",
                    style = MaterialTheme.typography.headlineSmall,
                    color = MaterialTheme.colorScheme.primary,
                )
                CifraGrande(minutos.toString())
                Text(
                    text = " m",
                    style = MaterialTheme.typography.headlineSmall,
                    color = MaterialTheme.colorScheme.primary,
                )
            }
            PildoraSesiones(stats.sessions)
        }
    }
}

@Composable
private fun CifraGrande(texto: String) {
    Text(
        text = texto,
        style = EstiloCifraGrande,
        color = MaterialTheme.colorScheme.primary,
    )
}

@Composable
private fun PildoraSesiones(sesiones: Int) {
    Surface(shape = CircleShape, color = MaterialTheme.colorScheme.surfaceContainerHighest) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Icon(
                painter = painterResource(R.drawable.ic_schedule),
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(14.dp),
            )
            Text(
                text = if (sesiones == 1) {
                    "1 sesión registrada"
                } else {
                    "$sesiones sesiones registradas"
                },
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun FilaDeMetricas(stats: ListeningStats) {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        TarjetaMetrica(
            icono = painterResource(R.drawable.ic_local_fire_department),
            colorIcono = MaterialTheme.colorScheme.primary,
            titulo = "Racha",
            valor = "${stats.rachaDias} días",
            detalle = "consecutivos",
            modifier = Modifier.weight(1f),
        )
        TarjetaMetrica(
            icono = painterResource(R.drawable.ic_schedule),
            colorIcono = MaterialTheme.coloresAurea.info,
            titulo = "Promedio",
            valor = duracionCorta(stats.promedioDiarioMs),
            detalle = "por día activo",
            modifier = Modifier.weight(1f),
        )
        TarjetaMetrica(
            icono = painterResource(R.drawable.ic_history),
            colorIcono = MaterialTheme.coloresAurea.exito,
            titulo = "Sesiones",
            valor = stats.sessions.toString(),
            detalle = if (stats.sessions == 1) "registrada" else "registradas",
            modifier = Modifier.weight(1f),
        )
    }
}

@Composable
private fun TarjetaMetrica(
    icono: Painter,
    colorIcono: Color,
    titulo: String,
    valor: String,
    detalle: String,
    modifier: Modifier = Modifier,
) {
    Surface(
        shape = RoundedCornerShape(RadioTarjeta),
        color = MaterialTheme.colorScheme.surfaceContainer,
        modifier = modifier,
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Surface(shape = CircleShape, color = MaterialTheme.colorScheme.surfaceContainerHighest) {
                    Icon(
                        painter = icono,
                        contentDescription = null,
                        tint = colorIcono,
                        modifier = Modifier
                            .padding(6.dp)
                            .size(16.dp),
                    )
                }
                Text(
                    text = titulo,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Text(
                text = valor,
                style = EstiloMetrica,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = detalle,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2,
            )
        }
    }
}

@Composable
private fun TarjetaActividad(stats: ListeningStats) {
    Surface(
        shape = RoundedCornerShape(RadioTarjeta),
        color = MaterialTheme.colorScheme.surfaceContainer,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Column {
                Text("Actividad", style = MaterialTheme.typography.titleMedium)
                Text(
                    text = "Promedio diario: ${duracionCorta(stats.promedioDiarioMs)}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (stats.porDia.all { it.totalMs == 0L }) {
                Text(
                    text = "Sin escuchas en este periodo.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(vertical = 24.dp),
                )
            } else {
                GraficoDeBarras(
                    barras = stats.porDia,
                    mostrarEtiquetas = stats.porDia.size <= DIA_LABEL_MAX,
                )
            }
        }
    }
}

@Composable
private fun GraficoDeBarras(
    barras: List<BarraDeActividad>,
    mostrarEtiquetas: Boolean,
) {
    val maximo = barras.maxOfOrNull { it.totalMs } ?: 0L
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(ALTURA_GRAFICO)
            .testTag(TAG_GRAFICO_ACTIVIDAD),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        verticalAlignment = Alignment.Bottom,
    ) {
        barras.forEach { barra ->
            Column(
                modifier = Modifier.weight(1f),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Bottom,
            ) {
                if (barra.resaltada && barra.totalMs > 0) {
                    Text(
                        text = duracionCorta(barra.totalMs),
                        style = EstiloTiempo,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                    )
                }
                Barra(
                    fraccion = if (maximo == 0L) 0f else barra.totalMs.toFloat() / maximo,
                    resaltada = barra.resaltada,
                )
                Text(
                    text = if (mostrarEtiquetas || barra.resaltada) barra.etiqueta else "",
                    style = MaterialTheme.typography.labelSmall,
                    color = if (barra.resaltada) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                    maxLines = 1,
                )
            }
        }
    }
}

@Composable
private fun Barra(fraccion: Float, resaltada: Boolean) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(ALTURA_MAXIMA_BARRA * fraccion.coerceIn(0f, 1f))
            .clip(RoundedCornerShape(topStart = 8.dp, topEnd = 8.dp))
            .background(
                if (resaltada) {
                    MaterialTheme.colorScheme.primary
                } else {
                    MaterialTheme.colorScheme.surfaceContainerHighest
                },
            ),
    )
}

@Composable
private fun TarjetaRanking(porLibro: List<BookListeningRow>) {
    Surface(
        shape = RoundedCornerShape(RadioTarjeta),
        color = MaterialTheme.colorScheme.surfaceContainer,
        modifier = Modifier
            .fillMaxWidth()
            .testTag(TAG_RANKING_LIBROS),
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_bar_chart),
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(20.dp),
                )
                Text("Libros más escuchados", style = MaterialTheme.typography.titleMedium)
            }
            val maximo = porLibro.maxOf { it.totalMs }
            porLibro.take(MAX_LIBROS_RANKING).forEachIndexed { posicion, fila ->
                RenglonRanking(puesto = posicion + 1, fila = fila, maximo = maximo)
            }
        }
    }
}

@Composable
private fun RenglonRanking(puesto: Int, fila: BookListeningRow, maximo: Long) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = puesto.toString(),
                style = EstiloTiempo,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                text = fila.title,
                style = MaterialTheme.typography.bodyMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            Text(
                text = duracionCorta(fila.totalMs),
                style = EstiloTiempo,
                color = MaterialTheme.colorScheme.primary,
            )
        }
        BarraProgreso(
            progreso = fraccionDe(fila.totalMs, maximo),
            color = MaterialTheme.colorScheme.primary,
            pista = MaterialTheme.colorScheme.surfaceContainerHighest,
            altura = 6.dp,
        )
    }
}

private fun fraccionDe(totalMs: Long, maximo: Long): Float =
    if (maximo <= 0L) 0f else (totalMs.toFloat() / maximo).coerceIn(0f, 1f)

@Composable
private fun RenglonHistorial(fila: FilaDeHistorial) {
    Surface(
        shape = RoundedCornerShape(RadioTarjeta),
        color = MaterialTheme.colorScheme.surfaceContainer,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier.padding(12.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            PortadaLibro(
                coverPath = null,
                titulo = fila.titulo,
                modifier = Modifier.size(width = 44.dp, height = 58.dp),
                recorte = 8,
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = fila.etiqueta,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary,
                )
                Text(
                    text = fila.titulo,
                    style = MaterialTheme.typography.titleSmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_schedule),
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(14.dp),
                )
                Text(
                    text = duracionCorta(fila.listenedMs),
                    style = EstiloTiempo,
                    color = MaterialTheme.colorScheme.onSurface,
                )
            }
        }
    }
}

@Composable
private fun HistorialVacio() {
    EstadoVacio(
        icono = painterResource(R.drawable.ic_history),
        titulo = "Sin escuchas todavía",
        texto = "Al reproducir un libro se abre una sesión y al parar se sella " +
            "su total.",
    )
}

@Composable
private fun EsqueletoEstadisticas(modifier: Modifier) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        BloqueShimmer(
            modifier = Modifier
                .fillMaxWidth(0.7f)
                .height(40.dp),
            shape = CircleShape,
        )
        BloqueShimmer(
            modifier = Modifier
                .fillMaxWidth()
                .height(140.dp),
            shape = RoundedCornerShape(RadioTarjeta),
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            repeat(3) {
                BloqueShimmer(
                    modifier = Modifier
                        .weight(1f)
                        .height(110.dp),
                    shape = RoundedCornerShape(RadioTarjeta),
                )
            }
        }
        BloqueShimmer(
            modifier = Modifier
                .fillMaxWidth()
                .height(200.dp),
            shape = RoundedCornerShape(RadioTarjeta),
        )
    }
}

/** «Esta semana», «Este mes» o «Histórico», como la lámina. */
private fun etiquetaDePeriodo(periodo: PeriodoEstadisticas): String = when (periodo) {
    PeriodoEstadisticas.SEMANA -> "Esta semana"
    PeriodoEstadisticas.MES -> "Este mes"
    PeriodoEstadisticas.HISTORICO -> "Histórico"
}

/** Cifras tabulares grandes del KPI principal. */
private val EstiloCifraGrande = EstiloTiempo.copy(fontSize = 44.sp, lineHeight = 52.sp)

/** Cifra tabular de las tarjetas de métricas. */
private val EstiloMetrica = EstiloTiempo.copy(fontSize = 18.sp, lineHeight = 24.sp)

private val ALTURA_GRAFICO = 160.dp
private val ALTURA_MAXIMA_BARRA = 120.dp
private const val DIA_LABEL_MAX = 10
private const val MAX_LIBROS_RANKING = 5
