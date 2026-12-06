package com.artur282.aurea.biblioteca

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.artur282.aurea.R
import com.artur282.aurea.data.LibraryRow
import com.artur282.aurea.ui.kit.BadgeEstado
import com.artur282.aurea.ui.kit.BarraProgreso
import com.artur282.aurea.ui.kit.PortadaLibro
import com.artur282.aurea.ui.theme.EstiloItalica
import com.artur282.aurea.ui.theme.coloresAurea
import com.artur282.aurea.ui.theme.sombraDura
import com.artur282.aurea.ui.kit.TrazoTinta
import kotlin.math.roundToInt

/**
 * Tarjeta de la rejilla de la dirección Papel: carátula 2:3 con borde de tinta
 * y sombra dura, sello de estado arriba a la derecha, título en Bricolage y
 * autor en cursiva.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun TarjetaLibro(
    row: LibraryRow,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    onReproducir: () -> Unit = {},
    selected: Boolean = false,
    modifier: Modifier = Modifier,
) {
    val estado = estadoDe(row)
    val avance = progresoDeEscucha(row)
    Column(
        modifier = modifier.combinedClickable(
            onClick = onClick,
            onLongClick = onLongClick,
            onLongClickLabel = "Seleccionar libro",
        ),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(2f / 3f)
                .sombraDura(
                    color = MaterialTheme.coloresAurea.sombra,
                    desplazamiento = 3.dp,
                    radio = 8.dp,
                ),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .clip(RoundedCornerShape(8.dp)),
            ) {
                PortadaLibro(
                    coverPath = row.book.coverPath,
                    titulo = row.book.title,
                    modifier = Modifier.fillMaxSize(),
                    recorte = 8,
                )
            }
            if (selected) {
                MarcaSeleccion(Modifier.align(Alignment.TopStart).padding(6.dp))
            }
            PildoraDeEstado(
                estado = estado,
                avance = avance,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(6.dp),
            )
            when {
                estado is EstadoLibro.Convirtiendo -> BarraProgreso(
                    progreso = estado.progreso / 100f,
                    altura = 4.dp,
                    color = MaterialTheme.colorScheme.secondary,
                    pista = MaterialTheme.colorScheme.surfaceVariant,
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(horizontal = 6.dp, vertical = 6.dp),
                )
                avance != null -> BarraProgreso(
                    progreso = avance,
                    altura = 4.dp,
                    color = MaterialTheme.colorScheme.primary,
                    pista = MaterialTheme.colorScheme.surfaceVariant,
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(horizontal = 6.dp, vertical = 6.dp),
                )
            }
            if (row.doneChapters > 0 && estado !is EstadoLibro.Convirtiendo) {
                BotonEscuchar(
                    titulo = row.book.title,
                    onClick = onReproducir,
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(end = 6.dp, bottom = 18.dp),
                )
            }
        }
        Row(
            modifier = Modifier.padding(top = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = row.book.title,
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            if (row.book.favorite) {
                EstrellaFavorito(Modifier.padding(start = 4.dp))
            }
        }
        Text(
            text = row.book.author ?: "Autor desconocido",
            style = EstiloItalica.copy(fontSize = MaterialTheme.typography.bodySmall.fontSize),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/** Tag del botón de escucha de la tarjeta del libro [bookId]. */
fun tagEscucharTarjeta(bookId: String): String = "biblioteca_escuchar_$bookId"

/**
 * Botón de escucha sobre la portada: reanuda sin entrar al detalle. Sólo
 * aparece cuando el libro ya tiene audio; el toque en la tarjeta sigue abriendo
 * el detalle y la pulsación larga sigue seleccionando.
 */
@Composable
private fun BotonEscuchar(
    titulo: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        onClick = onClick,
        shape = CircleShape,
        color = MaterialTheme.colorScheme.primary,
        contentColor = MaterialTheme.colorScheme.onPrimary,
        border = androidx.compose.foundation.BorderStroke(
            TrazoTinta,
            MaterialTheme.coloresAurea.borde,
        ),
        modifier = modifier.size(34.dp),
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(
                painter = painterResource(R.drawable.ic_play_arrow_fill1),
                contentDescription = "Escuchar $titulo",
                modifier = Modifier.size(18.dp),
            )
        }
    }
}

@Composable
private fun PildoraDeEstado(
    estado: EstadoLibro,
    avance: Float?,
    modifier: Modifier = Modifier,
) {
    val estilo = estiloDe(estado, avance) ?: return
    BadgeEstado(
        texto = estilo.textoEtiqueta,
        color = estilo.color,
        modifier = modifier,
    )
}

private data class EstiloEstado(
    val textoEtiqueta: String,
    val color: Color,
)

@Composable
private fun estiloDe(estado: EstadoLibro, avance: Float?): EstiloEstado? = when (estado) {
    is EstadoLibro.Convirtiendo -> EstiloEstado(
        textoEtiqueta = estado.progreso.toString() + "%",
        color = MaterialTheme.coloresAurea.info,
    )
    EstadoLibro.RequiereOcr -> EstiloEstado(
        textoEtiqueta = "OCR",
        color = MaterialTheme.colorScheme.error,
    )
    EstadoLibro.Listo -> null
    EstadoLibro.Escuchado -> EstiloEstado(
        textoEtiqueta = "Escuchado",
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    EstadoLibro.SinConvertir, EstadoLibro.SinCapitulos -> null
    // El porcentaje del carrusel en la portada: un libro empezado nunca queda
    // sin señal. El mínimo de 1 % evita el «0 %» del que acaba de abrir.
    EstadoLibro.Continuar -> avance?.let { ratio ->
        EstiloEstado(
            textoEtiqueta = (ratio * 100).roundToInt().coerceAtLeast(1).toString() + "%",
            color = MaterialTheme.colorScheme.primary,
        )
    }
}

@Composable
internal fun EstrellaFavorito(modifier: Modifier = Modifier) {
    Icon(
        painter = painterResource(R.drawable.ic_star_fill1),
        contentDescription = "Favorito",
        tint = MaterialTheme.colorScheme.tertiary,
        modifier = modifier
            .background(MaterialTheme.colorScheme.surfaceContainer.copy(alpha = 0.9f), CircleShape)
            .padding(3.dp)
            .size(15.dp),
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
    is EstadoLibro.Convirtiendo -> MaterialTheme.coloresAurea.info
    EstadoLibro.Listo -> MaterialTheme.coloresAurea.exito
    EstadoLibro.Continuar -> MaterialTheme.colorScheme.primary
    EstadoLibro.Escuchado -> MaterialTheme.coloresAurea.exito
    EstadoLibro.RequiereOcr -> MaterialTheme.colorScheme.error
    EstadoLibro.SinConvertir, EstadoLibro.SinCapitulos -> MaterialTheme.colorScheme.onSurfaceVariant
}
