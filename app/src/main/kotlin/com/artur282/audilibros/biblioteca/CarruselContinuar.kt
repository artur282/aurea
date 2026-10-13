package com.artur282.audilibros.biblioteca

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.artur282.audilibros.R
import com.artur282.audilibros.data.LibraryRow
import com.artur282.audilibros.data.ProgressEntity
import com.artur282.audilibros.player.formatearTiempo
import com.artur282.audilibros.ui.kit.BarraProgreso
import com.artur282.audilibros.ui.kit.PortadaLibro
import com.artur282.audilibros.ui.kit.RadioTarjeta

/**
 * Etiqueta de una tarjeta del carrusel: capítulo y porcentaje del capítulo
 * cuando se conoce su duración (como en la lámina `biblioteca_audilibros`),
 * tiempo exacto como respaldo y «Terminado» si el libro ya se escuchó entero.
 * Función pura para poder probarla sin componer la fila.
 */
fun etiquetaContinuar(progress: ProgressEntity?, chapterDurationMs: Long?): String? {
    if (progress == null) return null
    if (progress.completed) return "Terminado"
    val capitulo = progress.chapterIndex + 1
    val porcentaje = chapterDurationMs
        ?.takeIf { it > 0 }
        ?.let { (progress.positionMs * 100 / it).coerceIn(0, 100) }
    return if (porcentaje == null) {
        "Capítulo $capitulo · ${formatearTiempo(progress.positionMs)}"
    } else {
        "Cap. $capitulo · $porcentaje %"
    }
}

/**
 * Carrusel «Continuar escuchando» (decisión de `docs/diseno-ui.md` §1): sólo
 * aparecen libros con `progress` guardado, el de `updatedAt` más reciente
 * primero. Tarjeta horizontal de 270 dp con carátula, capítulo, barra de
 * progreso y botón de reproducir; tap → Reproductor, que reanuda desde Room.
 */
@Composable
fun CarruselContinuar(
    rows: List<LibraryRow>,
    onClick: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    LazyRow(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        items(rows, key = { it.book.id }) { row ->
            TarjetaContinuar(row) { onClick(row.book.id) }
        }
    }
}

@Composable
private fun TarjetaContinuar(row: LibraryRow, onClick: () -> Unit) {
    val progreso = porcentajeDe(row)
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(RadioTarjeta),
        color = MaterialTheme.colorScheme.surfaceContainer,
        modifier = Modifier.width(270.dp),
    ) {
        Box {
            Row(
                modifier = Modifier.padding(10.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                PortadaLibro(
                    coverPath = row.book.coverPath,
                    titulo = row.book.title,
                    modifier = Modifier
                        .width(80.dp)
                        .aspectRatio(2f / 3f),
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = row.book.title,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = row.book.author ?: "Autor desconocido",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = etiquetaContinuar(row.progress, row.progressChapterDurationMs).orEmpty(),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(top = 6.dp),
                    )
                    if (progreso != null) {
                        BarraProgreso(
                            progreso = progreso,
                            modifier = Modifier.padding(top = 8.dp, end = 44.dp),
                        )
                    }
                }
            }
            Surface(
                onClick = onClick,
                shape = CircleShape,
                color = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(10.dp)
                    .size(44.dp),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        painter = painterResource(R.drawable.ic_play_arrow_fill1),
                        contentDescription = "Reproducir ${row.book.title}",
                        modifier = Modifier.size(24.dp),
                    )
                }
            }
        }
    }
}

private fun porcentajeDe(row: LibraryRow): Float? {
    val progress = row.progress ?: return null
    if (progress.completed) return 1f
    val duracion = row.progressChapterDurationMs?.takeIf { it > 0 } ?: return null
    return (progress.positionMs.toFloat() / duracion).coerceIn(0f, 1f)
}
