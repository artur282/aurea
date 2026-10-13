package com.artur282.audilibros.player

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.artur282.audilibros.R
import com.artur282.audilibros.ui.kit.BarraProgreso
import com.artur282.audilibros.ui.kit.ChipFiltro
import com.artur282.audilibros.ui.kit.EstadoVacio
import com.artur282.audilibros.ui.kit.HojaBase

/**
 * Hoja de la cola real de reproducción: el capítulo en curso con su progreso
 * y, a continuación, los capítulos `DONE` que van a sonar. Tocar cualquiera
 * salta a él; los capítulos sin convertir no están en la cola.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun HojaCola(
    capitulos: List<ChapterItem>,
    chapterIndex: Int,
    onCapitulo: (Int) -> Unit,
    onCerrar: () -> Unit,
    positionMs: Long = 0L,
    isPlaying: Boolean = false,
    onPlayPause: () -> Unit = {},
) {
    val cola = capitulos.filter { it.navigable }
    val actual = cola.firstOrNull { it.index == chapterIndex }
    val posteriores = cola.filter { it.index != chapterIndex }
    val siguientes = posteriores.count { it.index > chapterIndex }
    var soloSiguientes by rememberSaveable { mutableStateOf(false) }
    val visibles = if (soloSiguientes) posteriores.filter { it.index > chapterIndex } else posteriores

    HojaBase(onDismiss = onCerrar) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            CabeceraCola(
                total = cola.size,
                restanteMs = tiempoRestante(cola, chapterIndex, positionMs),
                onCerrar = onCerrar,
            )
            if (cola.isEmpty()) {
                EstadoVacio(
                    icono = painterResource(R.drawable.ic_queue_music),
                    titulo = "Cola vacía",
                    texto = "No hay capítulos listos: convierte alguno para escucharlo.",
                )
            } else {
                FlowRow(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    ChipFiltro(
                        texto = "Todos (${cola.size})",
                        seleccionado = !soloSiguientes,
                        onClick = { soloSiguientes = false },
                    )
                    ChipFiltro(
                        texto = "A continuación ($siguientes)",
                        seleccionado = soloSiguientes,
                        onClick = { soloSiguientes = true },
                    )
                }
                actual?.let { capitulo ->
                    TarjetaEnCurso(
                        capitulo = capitulo,
                        positionMs = positionMs,
                        isPlaying = isPlaying,
                        onPlayPause = onPlayPause,
                        onClick = {
                            onCapitulo(capitulo.index)
                            onCerrar()
                        },
                    )
                }
                if (visibles.isNotEmpty()) {
                    Text(
                        text = "A CONTINUACIÓN EN LA LISTA",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 16.dp),
                    )
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 360.dp)
                            .padding(horizontal = 16.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        items(visibles, key = { it.index }) { capitulo ->
                            FilaCapituloNavegable(
                                capitulo = capitulo,
                                actual = false,
                                onClick = {
                                    onCapitulo(capitulo.index)
                                    onCerrar()
                                },
                            )
                        }
                    }
                } else {
                    Text(
                        text = "No hay más capítulos listos en la cola.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 16.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun CabeceraCola(total: Int, restanteMs: Long?, onCerrar: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 16.dp, end = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Surface(shape = CircleShape, color = MaterialTheme.colorScheme.surfaceContainerHigh) {
            Icon(
                painter = painterResource(R.drawable.ic_queue_music),
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier
                    .padding(10.dp)
                    .size(22.dp),
            )
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = "Cola de reproducción",
                style = MaterialTheme.typography.titleLarge,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            val detalle = buildString {
                append(if (total == 1) "1 capítulo en la cola" else "$total capítulos en la cola")
                restanteMs?.let { append(" • ${formatearTiempo(it)} restantes") }
            }
            Text(
                text = detalle,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.primary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        IconButton(onClick = onCerrar) {
            Icon(
                painter = painterResource(R.drawable.ic_close),
                contentDescription = "Cerrar",
            )
        }
    }
}

/**
 * Tarjeta del capítulo en curso: acento lateral, progreso, tiempos y control
 * rápido de play/pausa. Toda la tarjeta es clicable para saltar a él.
 */
@Composable
private fun TarjetaEnCurso(
    capitulo: ChapterItem,
    positionMs: Long,
    isPlaying: Boolean,
    onPlayPause: () -> Unit,
    onClick: () -> Unit,
) {
    val duracionMs = capitulo.durationMs?.takeIf { it > 0 }
    val fraccion = duracionMs?.let { (positionMs.toFloat() / it).coerceIn(0f, 1f) } ?: 0f
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
            .testTag(tagCapituloFila(capitulo.index))
            .clickable(onClick = onClick),
    ) {
        Row(modifier = Modifier.height(IntrinsicSize.Min)) {
            Box(
                modifier = Modifier
                    .fillMaxHeight()
                    .width(4.dp)
                    .background(MaterialTheme.colorScheme.primary),
            )
            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.primary.copy(alpha = 0.15f),
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.ic_graphic_eq),
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier
                                .padding(8.dp)
                                .size(20.dp),
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Cap. ${capitulo.index + 1}: ${capitulo.title}",
                            style = MaterialTheme.typography.titleSmall,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = estadoDeCapitulo(capitulo),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    Surface(
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.primary.copy(alpha = 0.2f),
                    ) {
                        Text(
                            text = "Reproduciendo",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                        )
                    }
                }
                if (duracionMs != null) {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        BarraProgreso(progreso = fraccion)
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text(
                                text = formatearTiempo(positionMs),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary,
                            )
                            Text(
                                text = formatearTiempo(duracionMs),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }
            Box(
                modifier = Modifier
                    .padding(end = 12.dp)
                    .align(Alignment.CenterVertically),
            ) {
                Surface(
                    onClick = onPlayPause,
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary,
                    modifier = Modifier.size(44.dp),
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            painter = painterResource(
                                if (isPlaying) {
                                    R.drawable.ic_pause_fill1
                                } else {
                                    R.drawable.ic_play_arrow_fill1
                                },
                            ),
                            contentDescription = if (isPlaying) "Pausar" else "Reproducir",
                            modifier = Modifier.size(22.dp),
                        )
                    }
                }
            }
        }
    }
}

/** Tiempo restante de la cola: lo que queda del actual + lo que sigue. */
private fun tiempoRestante(
    cola: List<ChapterItem>,
    chapterIndex: Int,
    positionMs: Long,
): Long? {
    val actual = cola.firstOrNull { it.index == chapterIndex }
    val posteriores = cola.filter { it.index > chapterIndex }
    val restanteActual = actual?.durationMs?.let { (it - positionMs).coerceAtLeast(0L) }
    if (restanteActual == null && posteriores.isEmpty()) return null
    val total = (restanteActual ?: 0L) + posteriores.sumOf { it.durationMs ?: 0L }
    return total.takeIf { it > 0L }
}
