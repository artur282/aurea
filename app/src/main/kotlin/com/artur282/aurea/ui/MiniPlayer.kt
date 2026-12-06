package com.artur282.aurea.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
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
import com.artur282.aurea.playback.PlayerUiState
import com.artur282.aurea.player.formatearTiempo
import com.artur282.aurea.ui.kit.PortadaLibro
import com.artur282.aurea.ui.kit.TrazoTinta
import com.artur282.aurea.ui.theme.coloresAurea
import com.artur282.aurea.ui.theme.sombraDura

/** Tag del mini-player para los tests instrumentados. */
const val TAG_MINI_PLAYER = "mini-player"

/**
 * Etiqueta derivada del mini-player; null cuando no hay nada que mostrar.
 * Es una función pura para probarla en JVM sin componer la barra.
 */
data class MiniPlayerUiState(
    val titulo: String,
    val subtitulo: String,
    val isPlaying: Boolean,
)

/**
 * null sin medio cargado; con medio, libro (o capítulo) y «Capítulo N ·
 * mm:ss / mm:ss» cuando se conoce la duración, o el título del capítulo como
 * respaldo.
 */
fun estadoMiniPlayer(state: PlayerUiState, bookTitle: String?): MiniPlayerUiState? {
    if (!state.hasMedia || state.bookId == null) return null
    val capitulo = "Capítulo " + (state.chapterIndex + 1)
    val tiempos = if (state.durationMs > 0L) {
        formatearTiempo(state.positionMs) + " / " + formatearTiempo(state.durationMs)
    } else {
        null
    }
    return MiniPlayerUiState(
        titulo = bookTitle ?: state.title ?: "Reproduciendo",
        subtitulo = when {
            tiempos != null -> "$capitulo · $tiempos"
            state.title != null -> "$capitulo · " + state.title
            else -> capitulo
        },
        isPlaying = state.isPlaying,
    )
}

/**
 * Barra compacta de «ahora suena» de la dirección Papel: verde bosque, borde
 * de tinta y sombra dura. No aplica el inset de navegación: lo resuelve el
 * contenedor del shell (la barra inferior lo consume o el shell le deja aire),
 * así el mini-player y la barra inferior nunca lo suman dos veces.
 */
@Composable
fun MiniPlayer(
    state: PlayerUiState,
    bookTitle: String?,
    coverPath: String?,
    onClick: () -> Unit,
    onToggle: () -> Unit,
    onCerrar: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val ui = estadoMiniPlayer(state, bookTitle) ?: return
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.primary,
        contentColor = MaterialTheme.colorScheme.onPrimary,
        border = BorderStroke(TrazoTinta, MaterialTheme.coloresAurea.borde),
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 10.dp, vertical = 6.dp)
            .sombraDura(
                color = MaterialTheme.coloresAurea.sombra,
                desplazamiento = 2.dp,
                radio = 12.dp,
            )
            .testTag(TAG_MINI_PLAYER),
    ) {
        Column {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(3.dp)
                    .background(MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.25f)),
            ) {
                if (state.durationMs > 0L) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(
                                (state.positionMs.toFloat() / state.durationMs).coerceIn(0f, 1f),
                            )
                            .height(3.dp)
                            .background(MaterialTheme.colorScheme.tertiary),
                    )
                }
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(58.dp)
                    .padding(start = 10.dp, end = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(11.dp),
            ) {
                PortadaLibro(
                    coverPath = coverPath,
                    titulo = ui.titulo,
                    modifier = Modifier.size(38.dp),
                    recorte = 6,
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = ui.titulo,
                        style = MaterialTheme.typography.titleSmall,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = ui.subtitulo,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.72f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Surface(
                    onClick = onToggle,
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.onPrimary,
                    contentColor = MaterialTheme.colorScheme.primary,
                    border = BorderStroke(TrazoTinta, MaterialTheme.coloresAurea.borde),
                    modifier = Modifier.size(44.dp),
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            painter = painterResource(
                                if (ui.isPlaying) {
                                    R.drawable.ic_pause_circle_fill1
                                } else {
                                    R.drawable.ic_play_circle_fill1
                                },
                            ),
                            contentDescription = if (ui.isPlaying) "Pausar" else "Reproducir",
                            modifier = Modifier.size(26.dp),
                        )
                    }
                }
                // Cerrar detiene la reproducción y descarta el mini player: la
                // tarjeta entera ya abre el reproductor, así que la flecha
                // anterior era un segundo target para lo mismo.
                IconButton(onClick = onCerrar, modifier = Modifier.size(44.dp)) {
                    Icon(
                        painter = painterResource(R.drawable.ic_close),
                        contentDescription = "Cerrar reproductor",
                        tint = MaterialTheme.colorScheme.onPrimary,
                        modifier = Modifier.size(22.dp),
                    )
                }
            }
        }
    }
}
