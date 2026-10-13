package com.artur282.audilibros.biblioteca

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.artur282.audilibros.R
import com.artur282.audilibros.data.LibraryRow
import com.artur282.audilibros.ui.kit.BarraProgreso
import com.artur282.audilibros.ui.kit.PortadaLibro
import com.artur282.audilibros.ui.theme.coloresAudilibros

/**
 * Tarjeta de la rejilla según la lámina `biblioteca_audilibros`: carátula 2:3
 * plana con degradado inferior y píldora de estado, título y autor debajo. La
 * portada la carga Coil; la selección la decide la pantalla ([selected]).
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun TarjetaLibro(
    row: LibraryRow,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    selected: Boolean = false,
    modifier: Modifier = Modifier,
) {
    val estado = estadoDe(row)
    Column(
        modifier = modifier.combinedClickable(onClick = onClick, onLongClick = onLongClick),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(2f / 3f)
                .clip(RoundedCornerShape(8.dp)),
        ) {
            PortadaLibro(
                coverPath = row.book.coverPath,
                titulo = row.book.title,
                modifier = Modifier.fillMaxSize(),
                recorte = 8,
            )
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(
                                Color.Transparent,
                                MaterialTheme.colorScheme.surfaceContainerLowest.copy(alpha = 0.9f),
                            ),
                        ),
                    ),
            )
            if (row.book.favorite) {
                EstrellaFavorito(Modifier.align(Alignment.TopEnd).padding(6.dp))
            }
            if (selected) {
                MarcaSeleccion(Modifier.align(Alignment.TopStart).padding(6.dp))
            }
            PildoraDeEstado(
                estado = estado,
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(6.dp),
            )
            if (estado is EstadoLibro.Convirtiendo) {
                BarraProgreso(
                    progreso = estado.progreso / 100f,
                    altura = 4.dp,
                    color = MaterialTheme.colorScheme.primary,
                    pista = MaterialTheme.colorScheme.scrim,
                    modifier = Modifier.align(Alignment.BottomCenter),
                )
            }
        }
        Text(
            text = row.book.title,
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(top = 6.dp),
        )
        Text(
            text = row.book.author ?: "Autor desconocido",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/** Píldora de estado pegada al pie de la carátula. */
@Composable
private fun PildoraDeEstado(estado: EstadoLibro, modifier: Modifier = Modifier) {
    val estilo = estiloDe(estado) ?: return
    Surface(
        shape = CircleShape,
        color = estilo.fondo,
        modifier = modifier,
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(3.dp),
            modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp),
        ) {
            if (estilo.icono != null) {
                Icon(
                    painter = painterResource(estilo.icono),
                    contentDescription = null,
                    tint = estilo.texto,
                    modifier = Modifier.size(12.dp),
                )
            }
            Text(
                text = estilo.textoEtiqueta,
                style = MaterialTheme.typography.labelSmall,
                color = estilo.texto,
            )
        }
    }
}

private data class EstiloEstado(
    val textoEtiqueta: String,
    val fondo: Color,
    val texto: Color,
    val icono: Int?,
)

@Composable
private fun estiloDe(estado: EstadoLibro): EstiloEstado? = when (estado) {
    is EstadoLibro.Convirtiendo -> EstiloEstado(
        textoEtiqueta = "${estado.progreso}%",
        fondo = MaterialTheme.colorScheme.scrim.copy(alpha = 0.75f),
        texto = MaterialTheme.colorScheme.primary,
        icono = R.drawable.ic_progress_activity,
    )
    EstadoLibro.RequiereOcr -> EstiloEstado(
        textoEtiqueta = "Aviso OCR",
        fondo = MaterialTheme.colorScheme.errorContainer,
        texto = MaterialTheme.colorScheme.onErrorContainer,
        icono = R.drawable.ic_warning,
    )
    EstadoLibro.Listo -> EstiloEstado(
        textoEtiqueta = "Listo",
        fondo = MaterialTheme.colorScheme.tertiaryContainer,
        texto = MaterialTheme.colorScheme.onTertiaryContainer,
        icono = R.drawable.ic_check,
    )
    EstadoLibro.Escuchado -> EstiloEstado(
        textoEtiqueta = "Escuchado",
        fondo = MaterialTheme.colorScheme.surfaceContainerHigh,
        texto = MaterialTheme.colorScheme.onSurfaceVariant,
        icono = R.drawable.ic_done_all,
    )
    EstadoLibro.SinConvertir, EstadoLibro.SinCapitulos -> null
    EstadoLibro.Continuar -> null
}

@Composable
internal fun EstrellaFavorito(modifier: Modifier = Modifier) {
    Icon(
        painter = painterResource(R.drawable.ic_star_fill1),
        contentDescription = "Favorito",
        tint = MaterialTheme.colorScheme.primary,
        modifier = modifier
            .background(MaterialTheme.colorScheme.scrim.copy(alpha = 0.6f), CircleShape)
            .padding(3.dp)
            .size(16.dp),
    )
}

@Composable
internal fun MarcaSeleccion(modifier: Modifier = Modifier) {
    Icon(
        painter = painterResource(R.drawable.ic_check_circle_fill1),
        contentDescription = "Seleccionado",
        tint = MaterialTheme.colorScheme.primary,
        modifier = modifier
            .background(MaterialTheme.colorScheme.surface, CircleShape)
            .size(20.dp),
    )
}

/** Color del estado para usos fuera de la tarjeta (detalle, filas). */
@Composable
internal fun colorDe(estado: EstadoLibro): Color = when (estado) {
    is EstadoLibro.Convirtiendo -> MaterialTheme.coloresAudilibros.info
    EstadoLibro.Listo -> MaterialTheme.coloresAudilibros.exito
    EstadoLibro.Continuar -> MaterialTheme.colorScheme.primary
    EstadoLibro.Escuchado -> MaterialTheme.coloresAudilibros.exito
    EstadoLibro.RequiereOcr -> MaterialTheme.colorScheme.error
    EstadoLibro.SinConvertir, EstadoLibro.SinCapitulos -> MaterialTheme.colorScheme.onSurfaceVariant
}
