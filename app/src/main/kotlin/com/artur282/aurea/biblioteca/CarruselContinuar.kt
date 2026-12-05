package com.artur282.aurea.biblioteca

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.artur282.aurea.R
import com.artur282.aurea.data.LibraryRow
import com.artur282.aurea.data.ProgressEntity
import com.artur282.aurea.player.formatearTiempo
import com.artur282.aurea.ui.kit.PortadaLibro
import com.artur282.aurea.ui.kit.TrazoTinta
import com.artur282.aurea.ui.theme.EstiloItalica
import com.artur282.aurea.ui.theme.EstiloSello
import com.artur282.aurea.ui.theme.coloresAurea
import com.artur282.aurea.ui.theme.sombraDura

/**
 * Etiqueta de una tarjeta del carrusel: capítulo y porcentaje del capítulo
 * cuando se conoce su duración, tiempo exacto como respaldo y «Terminado» si
 * el libro ya se escuchó entero. Función pura para poder probarla sin componer.
 */
fun etiquetaContinuar(progress: ProgressEntity?, chapterDurationMs: Long?): String? {
    if (progress == null) return null
    if (progress.completed) return "Terminado"
    val capitulo = progress.chapterIndex + 1
    val porcentaje = chapterDurationMs
        ?.takeIf { it > 0 }
        ?.let { (progress.positionMs * 100 / it).coerceIn(0, 100) }
    return if (porcentaje == null) {
        "Capítulo $capitulo · " + formatearTiempo(progress.positionMs)
    } else {
        "Cap. $capitulo · $porcentaje %"
    }
}

/**
 * Carrusel «Seguir leyendo»: tarjetas horizontales tipo ficha de biblioteca,
 * con portada, sello, ondas de audio y botón de reproducir.
 */
@Composable
fun CarruselContinuar(
    rows: List<LibraryRow>,
    onClick: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    LazyRow(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        items(rows, key = { it.book.id }) { row ->
            TarjetaContinuar(row) { onClick(row.book.id) }
        }
    }
}

@Composable
private fun TarjetaContinuar(row: LibraryRow, onClick: () -> Unit) {
    val progreso = porcentajeDe(row) ?: 0f
    val forma = RoundedCornerShape(12.dp)
    Surface(
        onClick = onClick,
        shape = forma,
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(TrazoTinta, MaterialTheme.coloresAurea.borde),
        modifier = Modifier
            .width(310.dp)
            .sombraDura(
                color = MaterialTheme.coloresAurea.sombra,
                desplazamiento = 3.dp,
                radio = 12.dp,
            ),
    ) {
        Box {
            Row(
                modifier = Modifier.padding(12.dp),
                horizontalArrangement = Arrangement.spacedBy(14.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                PortadaLibro(
                    coverPath = row.book.coverPath,
                    titulo = row.book.title,
                    modifier = Modifier
                        .width(74.dp)
                        .aspectRatio(2f / 3f),
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "SEGUIR LEYENDO",
                        style = EstiloSello,
                        color = MaterialTheme.colorScheme.secondary,
                    )
                    Text(
                        text = row.book.title,
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(top = 6.dp),
                    )
                    Text(
                        text = row.book.author ?: "Autor desconocido",
                        style = EstiloItalica.copy(fontSize = MaterialTheme.typography.bodySmall.fontSize),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    OndasDeAudio(
                        progreso = progreso,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 12.dp, end = 44.dp),
                    )
                    Text(
                        text = etiquetaContinuar(row.progress, row.progressChapterDurationMs).orEmpty(),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.secondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(top = 6.dp, end = 44.dp),
                    )
                }
            }
            Surface(
                onClick = onClick,
                shape = CircleShape,
                color = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
                border = BorderStroke(TrazoTinta, MaterialTheme.coloresAurea.borde),
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(12.dp)
                    .size(42.dp),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        painter = painterResource(R.drawable.ic_play_arrow_fill1),
                        contentDescription = "Reproducir " + row.book.title,
                        modifier = Modifier.size(22.dp),
                    )
                }
            }
        }
    }
}

private val ALTURAS_ONDA = listOf(8, 14, 20, 10, 16, 24, 12, 18, 10, 22, 14, 8, 18, 26, 12, 16, 10, 20, 14, 8, 22, 12, 18, 10)

@Composable
private fun OndasDeAudio(progreso: Float, modifier: Modifier = Modifier) {
    val corte = (progreso.coerceIn(0f, 1f) * ALTURAS_ONDA.size).toInt()
    Row(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        ALTURAS_ONDA.forEachIndexed { indice, altura ->
            Box(
                modifier = Modifier
                    .weight(1f)
                    .height(altura.dp)
                    .background(
                        color = if (indice < corte) {
                            MaterialTheme.colorScheme.secondary
                        } else {
                            MaterialTheme.colorScheme.surfaceVariant
                        },
                        shape = RoundedCornerShape(1.dp),
                    ),
            )
        }
    }
}

private fun porcentajeDe(row: LibraryRow): Float? {
    val progress = row.progress ?: return null
    if (progress.completed) return 1f
    val duracion = row.progressChapterDurationMs?.takeIf { it > 0 } ?: return null
    return (progress.positionMs.toFloat() / duracion).coerceIn(0f, 1f)
}
