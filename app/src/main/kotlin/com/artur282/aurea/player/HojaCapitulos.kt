package com.artur282.aurea.player

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.artur282.aurea.R
import com.artur282.aurea.data.JobState
import com.artur282.aurea.ui.kit.EstadoVacio
import com.artur282.aurea.ui.kit.HojaBase
import com.artur282.aurea.ui.theme.coloresAurea
import kotlinx.coroutines.launch

/** Tag de las filas de capítulo para los tests instrumentados. */
fun tagCapituloFila(index: Int): String = "capitulo-$index"

/**
 * Hoja con el índice completo del libro. Todos los capítulos muestran su
 * estado y un indicador discreto (check para listo, círculo tenue para
 * pendiente); sólo los `DONE` navegan (`seekToChapter`), el capítulo en curso
 * se resalta y los pendientes/en curso avisan de su estado sin saltar.
 */
@Composable
fun HojaCapitulos(
    capitulos: List<ChapterItem>,
    chapterIndex: Int,
    onCapitulo: (Int) -> Unit,
    onCerrar: () -> Unit,
) {
    val listState = rememberLazyListState()
    val alcance = rememberCoroutineScope()
    val posicionActual = capitulos.indexOfFirst { it.index == chapterIndex }

    LaunchedEffect(chapterIndex, capitulos.size) {
        if (posicionActual >= 0) listState.scrollToItem(posicionActual)
    }

    HojaBase(onDismiss = onCerrar) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            CabeceraCapitulos(
                total = capitulos.size,
                duracionTotalMs = capitulos.mapNotNull { it.durationMs }.sum(),
                onCerrar = onCerrar,
            )
            if (posicionActual >= 0) {
                BannerEnCurso(
                    capitulo = capitulos[posicionActual],
                    onLocalizar = { alcance.launch { listState.animateScrollToItem(posicionActual) } },
                )
            }
            if (capitulos.isEmpty()) {
                EstadoVacio(
                    icono = painterResource(R.drawable.ic_format_list_bulleted),
                    titulo = "Sin capítulos",
                    texto = "Este libro no tiene capítulos registrados.",
                )
            } else {
                LazyColumn(
                    state = listState,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 420.dp)
                        .padding(horizontal = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    items(capitulos, key = { it.index }) { capitulo ->
                        FilaCapituloNavegable(
                            capitulo = capitulo,
                            actual = capitulo.index == chapterIndex,
                            onClick = {
                                onCapitulo(capitulo.index)
                                onCerrar()
                            },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun CabeceraCapitulos(total: Int, duracionTotalMs: Long, onCerrar: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 16.dp, end = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(
            text = "Capítulos",
            style = MaterialTheme.typography.titleLarge,
            modifier = Modifier.weight(1f),
        )
        if (duracionTotalMs > 0L) {
            BadgeCabecera(
                texto = formatearTiempo(duracionTotalMs),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        BadgeCabecera(
            texto = "$total caps",
            color = MaterialTheme.colorScheme.primary,
        )
        IconButton(onClick = onCerrar) {
            Icon(
                painter = painterResource(R.drawable.ic_close),
                contentDescription = "Cerrar",
            )
        }
    }
}

@Composable
private fun BadgeCabecera(texto: String, color: Color) {
    Surface(shape = CircleShape, color = MaterialTheme.colorScheme.surfaceContainerHighest) {
        Text(
            text = texto,
            style = MaterialTheme.typography.labelSmall,
            color = color,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp),
        )
    }
}

@Composable
private fun BannerEnCurso(
    capitulo: ChapterItem,
    onLocalizar: () -> Unit,
) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(6.dp)
                    .background(MaterialTheme.colorScheme.primary, CircleShape),
            )
            Text(
                text = "Capítulo ${capitulo.index + 1} en reproducción",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            Row(
                modifier = Modifier.clickable(onClick = onLocalizar),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(
                    text = "Localizar",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary,
                )
                Icon(
                    painter = painterResource(R.drawable.ic_my_location),
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(14.dp),
                )
            }
        }
    }
}

/**
 * Fila compartida por las hojas de capítulos y cola: resalta el capítulo en
 * curso y sólo es clicable si el capítulo está listo.
 */
@Composable
internal fun FilaCapituloNavegable(
    capitulo: ChapterItem,
    actual: Boolean,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .testTag(tagCapituloFila(capitulo.index))
            .clip(RoundedCornerShape(16.dp))
            .background(
                if (actual) {
                    MaterialTheme.colorScheme.surfaceContainerHigh
                } else {
                    MaterialTheme.colorScheme.surfaceContainerLow.copy(alpha = 0.7f)
                },
            )
            .clickable(enabled = capitulo.navigable, onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Surface(
            shape = if (actual) CircleShape else RoundedCornerShape(10.dp),
            color = MaterialTheme.colorScheme.surfaceContainerHighest,
            modifier = Modifier.size(32.dp),
        ) {
            Box(contentAlignment = Alignment.Center) {
                Text(
                    text = "${capitulo.index + 1}",
                    style = MaterialTheme.typography.labelMedium,
                    color = if (actual) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                )
            }
        }
        Column(modifier = Modifier.weight(1f)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Text(
                    text = "Cap. ${capitulo.index + 1}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.outline,
                )
                capitulo.durationMs?.takeIf { it > 0 }?.let { duracion ->
                    Box(
                        modifier = Modifier
                            .size(3.dp)
                            .background(MaterialTheme.colorScheme.outline, CircleShape),
                    )
                    Text(
                        text = formatearTiempo(duracion),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            Text(
                text = capitulo.title,
                style = MaterialTheme.typography.titleSmall,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = estadoDeCapitulo(capitulo),
                style = MaterialTheme.typography.bodySmall,
                color = colorDeEstado(capitulo),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        IndicadorEstadoCapitulo(indicadorDeCapitulo(capitulo))
        if (actual) EtiquetaCapitulo(capitulo = capitulo, actual = true)
    }
}

/**
 * Indicador visual de una fila del índice: check sólo cuando el capítulo está
 * listo para reproducir; el resto queda pendiente. El estado textual y la
 * navegación no cambian.
 */
@Composable
private fun IndicadorEstadoCapitulo(indicador: IndicadorCapitulo) {
    when (indicador) {
        IndicadorCapitulo.LISTO -> Icon(
            painter = painterResource(R.drawable.ic_check_circle),
            contentDescription = "Listo para reproducir",
            tint = MaterialTheme.coloresAurea.exito,
            modifier = Modifier.size(18.dp),
        )
        IndicadorCapitulo.PENDIENTE -> Icon(
            painter = painterResource(R.drawable.ic_radio_button_unchecked),
            contentDescription = "Capítulo pendiente",
            tint = MaterialTheme.colorScheme.outline.copy(alpha = 0.5f),
            modifier = Modifier.size(16.dp),
        )
    }
}

@Composable
private fun EtiquetaCapitulo(capitulo: ChapterItem, actual: Boolean) {
    val color = colorDeEstado(capitulo, actual)
    Surface(shape = CircleShape, color = color.copy(alpha = 0.16f)) {
        Text(
            text = if (actual) "Reproduciendo" else estadoDeCapitulo(capitulo),
            style = MaterialTheme.typography.labelSmall,
            color = color,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
        )
    }
}

@Composable
private fun colorDeEstado(capitulo: ChapterItem, actual: Boolean = false): Color = when {
    actual -> MaterialTheme.colorScheme.primary
    capitulo.state == JobState.DONE -> MaterialTheme.coloresAurea.exito
    capitulo.state == JobState.RUNNING -> MaterialTheme.coloresAurea.info
    capitulo.state == JobState.FAILED -> MaterialTheme.colorScheme.error
    else -> MaterialTheme.colorScheme.onSurfaceVariant
}

/** Indicador del índice: listo para reproducir o todavía pendiente. */
internal enum class IndicadorCapitulo {
    LISTO,
    PENDIENTE,
}

/** Mapea el estado de conversión al indicador discreto de la fila. */
internal fun indicadorDeCapitulo(capitulo: ChapterItem): IndicadorCapitulo =
    when (capitulo.state) {
        JobState.DONE -> IndicadorCapitulo.LISTO
        JobState.PENDING,
        JobState.RUNNING,
        JobState.FAILED,
        JobState.EVICTED,
        null -> IndicadorCapitulo.PENDIENTE
    }

/** Estado honesto del capítulo para las hojas. */
internal fun estadoDeCapitulo(capitulo: ChapterItem): String = when (capitulo.state) {
    JobState.DONE -> "Listo"
    JobState.RUNNING -> "Convirtiendo ${capitulo.progress} %"
    JobState.FAILED -> "Error"
    JobState.EVICTED -> "Liberado"
    JobState.PENDING -> "En cola"
    null -> "Sin convertir"
}
