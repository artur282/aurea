package com.artur282.audilibros.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.artur282.audilibros.R
import com.artur282.audilibros.playback.PlayerUiState
import com.artur282.audilibros.player.formatearTiempo
import com.artur282.audilibros.ui.kit.PortadaLibro

/** Tag del mini-player para los tests instrumentados. */
const val TAG_MINI_PLAYER = "mini-player"

/**
 * Etiqueta derivada del mini-player; `null` cuando no hay nada que mostrar.
 * Es una función pura para probarla en JVM sin componer la barra.
 */
data class MiniPlayerUiState(
    val titulo: String,
    val subtitulo: String,
    val isPlaying: Boolean,
)

/**
 * `null` sin medio cargado; con medio, libro (o capítulo) y «Capítulo N ·
 * mm:ss / mm:ss» cuando se conoce la duración (como la lámina), o el título
 * del capítulo como respaldo.
 */
fun estadoMiniPlayer(state: PlayerUiState, bookTitle: String?): MiniPlayerUiState? {
    if (!state.hasMedia || state.bookId == null) return null
    val capitulo = "Capítulo ${state.chapterIndex + 1}"
    val tiempos = if (state.durationMs > 0L) {
        "${formatearTiempo(state.positionMs)} / ${formatearTiempo(state.durationMs)}"
    } else {
        null
    }
    return MiniPlayerUiState(
        titulo = bookTitle ?: state.title ?: "Reproduciendo",
        subtitulo = when {
            tiempos != null -> "$capitulo · $tiempos"
            state.title != null -> "$capitulo · ${state.title}"
            else -> capitulo
        },
        isPlaying = state.isPlaying,
    )
}

/**
 * Barra compacta de «ahora suena» según la lámina: tarjeta de 12 dp con línea
 * de progreso arriba, carátula de 48 dp, título y tiempo, pausa y abrir el
 * reproductor. Tocar la barra abre el reproductor; el botón central alterna sin
 * salir de la pantalla actual.
 */
@Composable
fun MiniPlayer(
    state: PlayerUiState,
    bookTitle: String?,
    coverPath: String?,
    onClick: () -> Unit,
    onToggle: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val ui = estadoMiniPlayer(state, bookTitle) ?: return
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 8.dp, vertical = 4.dp)
            // Con edge-to-edge la barra de gestos queda debajo del mini-player:
            // se reserva su alto para que los controles sigan alcanzables.
            .navigationBarsPadding()
            .testTag(TAG_MINI_PLAYER),
    ) {
        Column {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(2.dp)
                    .background(MaterialTheme.colorScheme.surfaceVariant),
            ) {
                if (state.durationMs > 0L) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(
                                (state.positionMs.toFloat() / state.durationMs).coerceIn(0f, 1f),
                            )
                            .height(2.dp)
                            .background(MaterialTheme.colorScheme.primary),
                    )
                }
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(64.dp)
                    .padding(start = 12.dp, end = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                PortadaLibro(
                    coverPath = coverPath,
                    titulo = ui.titulo,
                    modifier = Modifier.size(48.dp),
                    recorte = 8,
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = ui.titulo,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = ui.subtitulo,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                IconButton(onClick = onToggle) {
                    Icon(
                        painter = painterResource(
                            if (ui.isPlaying) {
                                R.drawable.ic_pause_circle_fill1
                            } else {
                                R.drawable.ic_play_circle_fill1
                            },
                        ),
                        contentDescription = if (ui.isPlaying) "Pausar" else "Reproducir",
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(32.dp),
                    )
                }
                IconButton(onClick = onClick) {
                    Icon(
                        painter = painterResource(R.drawable.ic_keyboard_arrow_up),
                        contentDescription = "Abrir reproductor",
                        modifier = Modifier.size(26.dp),
                    )
                }
            }
        }
    }
}
