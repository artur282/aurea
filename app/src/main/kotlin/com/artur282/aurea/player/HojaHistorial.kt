package com.artur282.aurea.player

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.artur282.aurea.R
import com.artur282.aurea.ui.kit.BotonPrimario
import com.artur282.aurea.ui.kit.EstadoVacio
import com.artur282.aurea.ui.kit.HojaBase
import com.artur282.aurea.ui.kit.TrazoTinta
import com.artur282.aurea.ui.theme.EstiloTiempo
import com.artur282.aurea.ui.theme.coloresAurea

/** Tag de la hoja de historial para los tests instrumentados. */
const val TAG_HOJA_HISTORIAL = "hoja-historial"

/** Tag del botón que vuelve al último salto manual. */
const val TAG_VOLVER_SALTO = "volver-salto"

/**
 * Hoja del historial de saltos manuales: «Volver al salto anterior» quita la
 * entrada más reciente y mueve el audio al punto que guarda; debajo, la lista
 * (la más reciente primero) muestra capítulo, tiempo y etiqueta. Tocar una
 * fila salta a ese punto y cierra. Aplicar el historial no registra un salto
 * nuevo, así que se puede seguir retrocediendo.
 */
@Composable
fun HojaHistorial(
    saltos: List<Salto>,
    capitulos: List<ChapterItem>,
    onVolver: () -> Unit,
    onSalto: (Salto) -> Unit,
    onCerrar: () -> Unit,
) {
    HojaBase(
        onDismiss = onCerrar,
        modifier = Modifier.testTag(TAG_HOJA_HISTORIAL),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            CabeceraHistorial(onCerrar)
            if (saltos.isEmpty()) {
                EstadoVacio(
                    icono = painterResource(R.drawable.ic_history),
                    titulo = "Sin saltos todavía",
                    texto = "Cuando muevas el audio, cambies de capítulo o saltes a un " +
                        "marcador, el punto anterior queda aquí.",
                )
            } else {
                BotonPrimario(
                    texto = "Volver al salto anterior",
                    onClick = onVolver,
                    icono = painterResource(R.drawable.ic_restart_alt),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp)
                        .testTag(TAG_VOLVER_SALTO),
                )
                Text(
                    text = "SALTOS RECIENTES",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 16.dp),
                )
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 420.dp)
                        .padding(horizontal = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    items(saltos) { salto ->
                        FilaSalto(
                            salto = salto,
                            capitulo = capituloDe(salto, capitulos),
                            onClick = { onSalto(salto) },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun CabeceraHistorial(onCerrar: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 16.dp, end = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text("Historial de saltos", style = MaterialTheme.typography.titleLarge)
            Text(
                text = "Vuelve al punto donde estabas antes de cada salto.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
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

@Composable
private fun FilaSalto(
    salto: Salto,
    capitulo: String,
    onClick: () -> Unit,
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(10.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        border = BorderStroke(
            TrazoTinta,
            MaterialTheme.coloresAurea.borde.copy(alpha = 0.45f),
        ),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(30.dp)
                    .background(
                        MaterialTheme.colorScheme.primary.copy(alpha = 0.12f),
                        CircleShape,
                    ),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_history),
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(16.dp),
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = capitulo,
                    style = MaterialTheme.typography.labelLarge,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = salto.etiqueta,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                )
            }
            Text(
                text = formatearTiempo(salto.positionMs),
                style = EstiloTiempo,
                color = MaterialTheme.colorScheme.primary,
            )
        }
    }
}

/** «Capítulo N · Título» cuando el capítulo sigue en la lista; si no, su número. */
private fun capituloDe(salto: Salto, capitulos: List<ChapterItem>): String {
    val titulo = capitulos.firstOrNull { it.index == salto.chapterIndex }?.title
    return if (titulo != null) {
        "Capítulo ${salto.chapterIndex + 1} · $titulo"
    } else {
        "Capítulo ${salto.chapterIndex + 1}"
    }
}