package com.artur282.aurea.player

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.DragInteraction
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
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withLink
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.artur282.aurea.AureaApp
import com.artur282.aurea.R
import com.artur282.aurea.core.readalong.ReadAlongParagraph
import com.artur282.aurea.data.settings.AjustesDeLectura
import com.artur282.aurea.ui.kit.BloqueShimmer
import com.artur282.aurea.ui.kit.EstadoVacio
import com.artur282.aurea.ui.kit.TrazoTinta
import com.artur282.aurea.ui.theme.coloresAurea
import kotlinx.coroutines.flow.collect

/** Tag de la lista de párrafos para los tests instrumentados. */
const val TAG_READ_ALONG = "read_along"

/** Tag del chip de auto-scroll para los tests instrumentados. */
const val TAG_CHIP_AUTO_SCROLL = "read_along_chip"

/** Tag del botón «Volver al audio actual» para los tests instrumentados. */
const val TAG_VOLVER_AL_AUDIO = "read_along_volver_al_audio"

/** Tag del párrafo [posicion] para los tests instrumentados. */
fun tagParrafoReadAlong(posicion: Int): String = "read_along_parrafo_$posicion"

/**
 * Read-along con ViewModel: el texto sale del sidecar del capítulo que suena,
 * la frase activa se resalta desde la posición y el toque salta a su audio.
 */
@Composable
fun PantallaReadAlong(
    viewModel: ReadAlongViewModel,
    modifier: Modifier = Modifier,
) {
    val state by viewModel.uiState.collectAsState()
    ReadAlongView(
        state = state,
        onFraseTap = viewModel::onFraseTap,
        onUsuarioToca = viewModel::onInteraccionUsuario,
        onAutoScroll = viewModel::onAutoScroll,
        onVolverAlAudio = viewModel::onVolverAlAudio,
        modifier = modifier,
    )
}

/**
 * Parte presentacional: estado inmutable y callbacks, sin ViewModel. Es la
 * puerta que usan los tests instrumentados y las previsualizaciones.
 */
@Composable
fun ReadAlongView(
    state: ReadAlongUiState,
    onFraseTap: (Long) -> Unit,
    onUsuarioToca: () -> Unit,
    onAutoScroll: (Boolean) -> Unit,
    onVolverAlAudio: () -> Unit = { onAutoScroll(true) },
    onCapituloAnterior: (() -> Unit)? = null,
    onCapituloSiguiente: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    val app = LocalContext.current.applicationContext as AureaApp
    val tamanoSp by app.settings.tamanoTextoSp.collectAsState(
        initial = AjustesDeLectura.TAMANO_POR_DEFECTO,
    )
    val interlineado by app.settings.interlineado.collectAsState(
        initial = AjustesDeLectura.INTERLINEADO_POR_DEFECTO,
    )
    when {
        state.aviso != null -> AvisoSinTexto(aviso = state.aviso, modifier = modifier)
        state.paragraphs.isEmpty() -> CargandoTexto(modifier)
        else -> LectorReadAlong(
            state = state,
            onFraseTap = onFraseTap,
            onUsuarioToca = onUsuarioToca,
            onAutoScroll = onAutoScroll,
            onVolverAlAudio = onVolverAlAudio,
            onCapituloAnterior = onCapituloAnterior,
            onCapituloSiguiente = onCapituloSiguiente,
            tamanoSp = tamanoSp,
            interlineado = interlineado,
            modifier = modifier,
        )
    }
}

@Composable
private fun LectorReadAlong(
    state: ReadAlongUiState,
    onFraseTap: (Long) -> Unit,
    onUsuarioToca: () -> Unit,
    onAutoScroll: (Boolean) -> Unit,
    onVolverAlAudio: () -> Unit,
    onCapituloAnterior: (() -> Unit)?,
    onCapituloSiguiente: (() -> Unit)?,
    tamanoSp: Int,
    interlineado: Float,
    modifier: Modifier = Modifier,
) {
    val listState = rememberLazyListState()
    val usuarioTocaActual = rememberUpdatedState(onUsuarioToca)
    val mostrarVolver = !state.autoScroll && state.activeParagraph != null

    LaunchedEffect(listState) {
        listState.interactionSource.interactions.collect { interaccion ->
            if (interaccion is DragInteraction.Start) usuarioTocaActual.value()
        }
    }
    LaunchedEffect(state.autoScroll, state.activeParagraph, state.paragraphs) {
        if (!state.autoScroll) return@LaunchedEffect
        val destino = state.activeParagraph ?: return@LaunchedEffect
        listState.animateScrollToItem(destino)
    }

    Column(modifier = modifier) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(
                onClick = { onCapituloAnterior?.invoke() },
                enabled = onCapituloAnterior != null,
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_arrow_back),
                    contentDescription = "Capítulo anterior",
                )
            }
            ChipAutoScroll(autoScroll = state.autoScroll, onAutoScroll = onAutoScroll)
            IconButton(
                onClick = { onCapituloSiguiente?.invoke() },
                enabled = onCapituloSiguiente != null,
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_arrow_forward),
                    contentDescription = "Capítulo siguiente",
                )
            }
        }
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
        ) {
            LazyColumn(
                state = listState,
                modifier = Modifier
                    .fillMaxSize()
                    .testTag(TAG_READ_ALONG),
                contentPadding = PaddingValues(
                    top = 8.dp,
                    bottom = if (mostrarVolver) 76.dp else 8.dp,
                ),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                itemsIndexed(
                    state.paragraphs,
                    key = { _, parrafo -> parrafo.index },
                ) { posicion, parrafo ->
                    ParrafoReadAlong(
                        parrafo = parrafo,
                        activo = posicion == state.activeParagraph,
                        posterior = state.activeParagraph?.let { posicion > it } ?: false,
                        activeIndex = state.activeIndex,
                        tamanoSp = tamanoSp,
                        interlineado = interlineado,
                        onFraseTap = onFraseTap,
                        modifier = Modifier.testTag(tagParrafoReadAlong(posicion)),
                    )
                }
            }
            if (mostrarVolver) {
                BotonVolverAlAudio(
                    onClick = onVolverAlAudio,
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(bottom = 16.dp),
                )
            }
        }
    }
}

/** Botón flotante que reanuda el seguimiento y vuelve al párrafo que suena. */
@Composable
private fun BotonVolverAlAudio(onClick: () -> Unit, modifier: Modifier = Modifier) {
    Surface(
        onClick = onClick,
        shape = CircleShape,
        color = MaterialTheme.colorScheme.primaryContainer,
        contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
        border = BorderStroke(
            TrazoTinta,
            MaterialTheme.coloresAurea.borde.copy(alpha = 0.4f),
        ),
        shadowElevation = 6.dp,
        modifier = modifier.testTag(TAG_VOLVER_AL_AUDIO),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
        ) {
            Icon(
                painter = painterResource(R.drawable.ic_play_arrow_fill1),
                contentDescription = null,
                modifier = Modifier.size(16.dp),
            )
            Text(
                text = "Volver al audio actual",
                style = MaterialTheme.typography.labelLarge,
            )
        }
    }
}

/**
 * Un párrafo con todas sus frases: la activa va en una "píldora" ámbar y
 * tocarla salta a su `startMs`; los párrafos que no suenan se atenúan —más
 * los que todavía no han llegado— como en la lámina.
 */
@Composable
private fun ParrafoReadAlong(
    parrafo: ReadAlongParagraph,
    activo: Boolean,
    posterior: Boolean,
    activeIndex: Int?,
    tamanoSp: Int,
    interlineado: Float,
    onFraseTap: (Long) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colorScheme = MaterialTheme.colorScheme
    val texto = buildAnnotatedString {
        parrafo.utterances.forEachIndexed { posicion, frase ->
            if (posicion > 0) append(" ")
            val resaltada = frase.index == activeIndex
            withLink(
                LinkAnnotation.Clickable(
                    tag = "frase-${frase.index}",
                    styles = TextLinkStyles(
                        style = SpanStyle(
                            background = if (resaltada) {
                                colorScheme.tertiaryContainer
                            } else {
                                Color.Transparent
                            },
                            color = if (resaltada) colorScheme.onTertiaryContainer else Color.Unspecified,
                            fontWeight = if (resaltada) FontWeight.Medium else null,
                        ),
                    ),
                    linkInteractionListener = { onFraseTap(frase.startMs) },
                ),
            ) {
                append(frase.text)
            }
        }
    }
    val atenuacion = when {
        activo -> 1f
        posterior -> 0.45f
        else -> 0.62f
    }
    Text(
        text = texto,
        color = if (activo) colorScheme.onSurface else colorScheme.onSurfaceVariant,
        style = MaterialTheme.typography.bodyLarge.copy(
            fontSize = tamanoSp.sp,
            lineHeight = (tamanoSp * interlineado).sp,
        ),
        modifier = modifier
            .fillMaxWidth()
            .alpha(atenuacion)
            .padding(vertical = 2.dp)
            .semantics { selected = activo },
    )
}

@Composable
private fun ChipAutoScroll(autoScroll: Boolean, onAutoScroll: (Boolean) -> Unit) {
    Surface(
        shape = CircleShape,
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(
            TrazoTinta,
            MaterialTheme.coloresAurea.borde.copy(alpha = 0.4f),
        ),
        modifier = Modifier
            .padding(bottom = 8.dp)
            .clickable { onAutoScroll(!autoScroll) }
            .testTag(TAG_CHIP_AUTO_SCROLL),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(6.dp)
                    .background(
                        color = if (autoScroll) {
                            MaterialTheme.colorScheme.tertiary
                        } else {
                            MaterialTheme.colorScheme.outline
                        },
                        shape = CircleShape,
                    ),
            )
            Text(
                text = if (autoScroll) "Auto-scroll activo" else "Auto-scroll pausado",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun CargandoTexto(modifier: Modifier = Modifier) {
    Column(
        modifier = modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        repeat(4) { linea ->
            BloqueShimmer(
                modifier = Modifier
                    .fillMaxWidth(if (linea == 3) 0.6f else 1f)
                    .height(16.dp),
            )
        }
        Text(
            text = "Cargando el texto sincronizado…",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun AvisoSinTexto(aviso: AvisoReadAlong, modifier: Modifier = Modifier) {
    when (aviso) {
        AvisoReadAlong.SIN_SIDECAR -> EstadoVacio(
            icono = painterResource(R.drawable.ic_menu_book),
            titulo = "Sin texto sincronizado",
            texto = "Este capítulo todavía no tiene texto sincronizado. " +
                "Aparecerá aquí en cuanto se convierta.",
            modifier = modifier,
        )

        AvisoReadAlong.SIDECAR_ILEGIBLE -> EstadoVacio(
            icono = painterResource(R.drawable.ic_warning),
            titulo = "Texto ilegible",
            texto = "No se pudo leer el texto sincronizado de este capítulo; " +
                "no se muestra nada para no inventarlo.",
            modifier = modifier,
        )
    }
}
