package com.artur282.aurea.player

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.media.AudioDeviceCallback
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.view.View
import android.view.Window
import android.view.WindowManager
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import com.artur282.aurea.R
import com.artur282.aurea.core.model.SidecarUtterance
import com.artur282.aurea.core.readalong.ReadAlongParagraph
import com.artur282.aurea.data.BookmarkEntity
import com.artur282.aurea.data.JobState
import com.artur282.aurea.ui.kit.PaletaPortada
import com.artur282.aurea.ui.kit.PortadaLibro
import com.artur282.aurea.ui.kit.TrazoTinta
import com.artur282.aurea.ui.kit.calcularPaletaPortada
import com.artur282.aurea.ui.theme.AureaTheme
import com.artur282.aurea.ui.theme.EstiloTiempo
import com.artur282.aurea.ui.theme.coloresAurea
import com.artur282.aurea.ui.theme.sombraDura
import kotlin.math.roundToInt

/** Tag de la pantalla para los tests instrumentados. */
const val TAG_REPRODUCTOR = "reproductor"

/** Tag del botón que muestra u oculta los controles en Read-along. */
const val TAG_ALTERNAR_CONTROLES = "reproductor_alternar_controles"

/** Hojas que la pantalla puede enseñar por encima del contenido. */
/** Ancho máximo de la carátula; el alto disponible puede reducirla. */
private val ANCHO_PORTADA = 236.dp

private enum class HojaReproductor {
    NINGUNA,
    VELOCIDAD,
    SUENO,
    CAPITULOS,
    COLA,
    MARCADORES,
    HISTORIAL,
}

/**
 * Pantalla del reproductor (Portada ⇄ Read-along). La portada enseña el
 * degradado Palette de la carátula, metadatos, scrubber, transporte
 * (±10/30 s, anterior/siguiente, play/pausa) y la fila
 * Velocidad · Sueño · Capítulos · Cola · Marcadores · Historial. Read-along
 * pinta el sidecar del capítulo activo: frase resaltada, tap para saltar y
 * auto-scroll que cede. Marcadores abre la hoja de creación y lista; Historial
 * lista los últimos saltos manuales y permite volver al anterior. El candado
 * entra al modo bolsillo: overlay negro con brillo mínimo y dos controles
 * gigantes.
 */
@Composable
fun PantallaReproductor(
    viewModel: ReproductorViewModel,
    readAlong: ReadAlongViewModel,
    marcadores: MarcadoresViewModel,
    modifier: Modifier = Modifier,
) {
    val state by viewModel.uiState.collectAsState()
    val readAlongState by readAlong.uiState.collectAsState()
    val listaMarcadores by marcadores.marcadores.collectAsState()
    val sentenceStartMs = remember(readAlongState.paragraphs, readAlongState.activeIndex) {
        activeSentenceStart(readAlongState.paragraphs, readAlongState.activeIndex)
    }
    LaunchedEffect(sentenceStartMs) { viewModel.onActiveSentenceStart(sentenceStartMs) }
    AudioDeviceReconnectEffect(onReconnected = viewModel::onHeadphonesReconnected)
    ContenidoReproductor(
        state = state,
        readAlongState = readAlongState,
        marcadores = listaMarcadores,
        onFraseTap = readAlong::onFraseTap,
        onUsuarioToca = readAlong::onInteraccionUsuario,
        onAutoScroll = readAlong::onAutoScroll,
        onPlayPause = viewModel::onPlayPause,
        onSeekTo = viewModel::onSeekTo,
        onRetroceder = viewModel::onRetroceder,
        onAvanzar = viewModel::onAvanzar,
        onAnterior = viewModel::onPrevious,
        onSiguiente = viewModel::onNext,
        onCapitulo = viewModel::onCapitulo,
        onSpeed = viewModel::onSpeed,
        onRebobinar = viewModel::onRebobinar,
        onSleep = viewModel::onSleep,
        onSleepFinDeFrase = viewModel::onSleepFinDeFrase,
        onCrearMarcador = marcadores::onCrear,
        onBorrarMarcador = marcadores::onBorrar,
        onActualizarNota = marcadores::onActualizarNota,
        onIrAMarcador = { marcador ->
            viewModel.registrarSaltoAMarcador()
            marcadores.onIrA(marcador)
        },
        onSaltoDelHistorial = viewModel::onSaltoDelHistorial,
        onVolverSalto = viewModel::volverAlSaltoAnterior,
        onPocketMode = viewModel::onPocketMode,
        onPocketRewind = viewModel::onPocketRewind,
        modifier = modifier.testTag(TAG_REPRODUCTOR),
    )
}

/**
 * Parte presentacional: estado inmutable y callbacks, sin ViewModel. Es la
 * puerta que usan los tests instrumentados y las previsualizaciones.
 */
@Composable
fun ContenidoReproductor(
    state: ReproductorUiState,
    readAlongState: ReadAlongUiState,
    marcadores: List<BookmarkEntity>,
    onFraseTap: (Long) -> Unit,
    onUsuarioToca: () -> Unit,
    onAutoScroll: (Boolean) -> Unit,
    onPlayPause: () -> Unit,
    onSeekTo: (Long) -> Unit,
    onRetroceder: () -> Unit,
    onAvanzar: () -> Unit,
    onAnterior: () -> Unit,
    onSiguiente: () -> Unit,
    onCapitulo: (Int) -> Unit,
    onSpeed: (Float) -> Unit,
    onRebobinar: (Int) -> Unit,
    onSleep: (TemporizadorApagado, Boolean) -> Unit,
    onSleepFinDeFrase: (Long) -> Unit = { onSleep(TemporizadorApagado.FinDeCapitulo, false) },
    onCrearMarcador: (Int, Long, String?) -> Unit,
    onBorrarMarcador: (Long) -> Unit,
    onActualizarNota: (Long, String?) -> Unit,
    onIrAMarcador: (BookmarkEntity) -> Unit,
    onPocketMode: (Boolean) -> Unit = {},
    onPocketRewind: () -> Unit = {},
    onSaltoDelHistorial: (Salto) -> Unit = {},
    onVolverSalto: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    var pestana by rememberSaveable { mutableIntStateOf(0) }
    var hoja by rememberSaveable { mutableStateOf(HojaReproductor.NINGUNA) }
    // Read-along entra con los controles plegados para que el texto gane el
    // alto; Portada los muestra siempre. El botón de abajo los devuelve.
    var controlesVisibles by rememberSaveable { mutableStateOf(true) }
    LaunchedEffect(pestana) { controlesVisibles = pestana == 0 }
    val controlesPlegados = pestana == 1 && !controlesVisibles
    val paleta by produceState<PaletaPortada?>(initialValue = null, key1 = state.coverPath) {
        value = calcularPaletaPortada(state.coverPath)
    }
    val finDeFraseMs = remember(readAlongState.paragraphs, readAlongState.activeIndex) {
        finDeFraseActiva(readAlongState.paragraphs, readAlongState.activeIndex)
    }

    if (state.pocketMode) {
        PocketModeOverlay(
            isPlaying = state.isPlaying,
            onPlayPause = onPlayPause,
            onRewind = onPocketRewind,
            onUnlock = { onPocketMode(false) },
            modifier = modifier.fillMaxSize(),
        )
        return
    }

    Box(modifier = modifier.fillMaxSize()) {
        FondoPaleta(paleta)
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 16.dp),
        ) {
            FilaPestanas(
                seleccionada = pestana,
                onSeleccionar = { elegida -> pestana = elegida },
            )
            if (pestana == 0) {
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                ) {
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth(),
                        contentAlignment = Alignment.Center,
                    ) {
                        CaratulaHero(state = state)
                    }
                    MetadatosPortada(state)
                }
            } else {
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                ) {
                    CabeceraReadAlong(state)
                    ReadAlongView(
                        state = readAlongState,
                        onFraseTap = onFraseTap,
                        onUsuarioToca = onUsuarioToca,
                        onAutoScroll = onAutoScroll,
                        onCapituloAnterior = onAnterior,
                        onCapituloSiguiente = onSiguiente,
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth(),
                    )
                }
            }
            if (!controlesPlegados) {
                RielProgreso(
                    positionMs = state.positionMs,
                    durationMs = state.durationMs,
                    habilitado = state.hasMedia,
                    onSeekTo = onSeekTo,
                )
                Transporte(
                    isPlaying = state.isPlaying,
                    onPlayPause = onPlayPause,
                    onRetroceder = onRetroceder,
                    onAvanzar = onAvanzar,
                    onAnterior = onAnterior,
                    onSiguiente = onSiguiente,
                )
                FilaAcciones(
                    state = state,
                    totalMarcadores = marcadores.size,
                    marcadoresHabilitados = readAlongState.paragraphs.isNotEmpty() &&
                        readAlongState.aviso == null,
                    onAbrir = { elegida -> hoja = elegida },
                )
            }
            if (pestana == 1) {
                BotonAlternarControles(
                    visibles = !controlesPlegados,
                    onClick = { controlesVisibles = !controlesVisibles },
                )
            }
            Spacer(Modifier.height(8.dp))
        }
        PocketLockButton(
            onClick = { onPocketMode(true) },
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(top = 4.dp, end = 8.dp),
        )
    }

    when (hoja) {
        HojaReproductor.VELOCIDAD -> HojaVelocidad(
            velocidadActual = state.speed,
            rebobinadoActual = state.rebobinadoSegundos,
            onSpeed = onSpeed,
            onRebobinar = onRebobinar,
            onCerrar = { hoja = HojaReproductor.NINGUNA },
        )

        HojaReproductor.SUENO -> HojaTemporizador(
            activo = state.sleepActivo,
            restanteMs = state.sleepRestanteMs,
            fadeActivo = state.fadeActivo,
            onSleep = onSleep,
            onCerrar = { hoja = HojaReproductor.NINGUNA },
            finDeFraseMs = finDeFraseMs,
            onSleepFinDeFrase = onSleepFinDeFrase,
            contexto = listOfNotNull(
                state.bookTitle,
                state.chapterTitle?.let { "Cap. ${state.chapterIndex + 1}: $it" },
            ).joinToString(" • ").takeIf { it.isNotBlank() },
        )

        HojaReproductor.CAPITULOS -> HojaCapitulos(
            capitulos = state.chapters,
            chapterIndex = state.chapterIndex,
            onCapitulo = onCapitulo,
            onCerrar = { hoja = HojaReproductor.NINGUNA },
        )

        HojaReproductor.COLA -> HojaCola(
            capitulos = state.chapters,
            chapterIndex = state.chapterIndex,
            positionMs = state.positionMs,
            isPlaying = state.isPlaying,
            onPlayPause = onPlayPause,
            onCapitulo = onCapitulo,
            onCerrar = { hoja = HojaReproductor.NINGUNA },
        )

        HojaReproductor.MARCADORES -> HojaMarcadores(
            marcadores = marcadores,
            paragraphs = readAlongState.paragraphs,
            activeIndex = readAlongState.activeIndex,
            chapterIndex = state.chapterIndex,
            positionMs = state.positionMs,
            onCrear = onCrearMarcador,
            onBorrar = onBorrarMarcador,
            onActualizarNota = onActualizarNota,
            onIrA = { marcador ->
                onIrAMarcador(marcador)
                hoja = HojaReproductor.NINGUNA
            },
            onCerrar = { hoja = HojaReproductor.NINGUNA },
            bookTitle = state.bookTitle,
            chapters = state.chapters,
        )

        HojaReproductor.HISTORIAL -> HojaHistorial(
            saltos = state.historial,
            capitulos = state.chapters,
            onVolver = onVolverSalto,
            onSalto = { salto ->
                onSaltoDelHistorial(salto)
                hoja = HojaReproductor.NINGUNA
            },
            onCerrar = { hoja = HojaReproductor.NINGUNA },
        )

        HojaReproductor.NINGUNA -> Unit
    }
}

/**
 * Degradado ambiental del reproductor: del color vibrante de la portada al
 * `background` del tema. Sin portada legible cae en el ámbar de la marca.
 */
@Composable
private fun FondoPaleta(paleta: PaletaPortada?) {
    val esquema = MaterialTheme.colorScheme
    val vibrante = paleta?.vibrante ?: esquema.primary
    val dominante = paleta?.dominante ?: esquema.surfaceContainerHigh
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    0f to vibrante.copy(alpha = 0.12f),
                    0.45f to dominante.copy(alpha = 0.06f),
                    1f to esquema.background,
                ),
            ),
    )
}

/**
 * Control segmentado Portada ⇄ Read-along. El riel lleva el filete de tinta de
 * la dirección Papel y cada segmento tiene ancho mínimo fijo: el pulgar no
 * cambia de tamaño al alternar y la pestaña activa se lee de un vistazo.
 */
@Composable
private fun FilaPestanas(seleccionada: Int, onSeleccionar: (Int) -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 8.dp),
        horizontalArrangement = Arrangement.Center,
    ) {
        Row(
            modifier = Modifier
                .clip(RoundedCornerShape(12.dp))
                .background(MaterialTheme.colorScheme.surfaceContainer)
                .border(
                    width = TrazoTinta,
                    color = MaterialTheme.coloresAurea.borde.copy(alpha = 0.45f),
                    shape = RoundedCornerShape(12.dp),
                )
                .padding(3.dp),
            horizontalArrangement = Arrangement.spacedBy(3.dp),
        ) {
            Pestana(
                texto = "Portada",
                icono = R.drawable.ic_album,
                activa = seleccionada == 0,
                onClick = { onSeleccionar(0) },
            )
            Pestana(
                texto = "Read-along",
                icono = R.drawable.ic_menu_book,
                activa = seleccionada == 1,
                onClick = { onSeleccionar(1) },
            )
        }
    }
}

@Composable
private fun Pestana(
    texto: String,
    icono: Int,
    activa: Boolean,
    onClick: () -> Unit,
) {
    Surface(
        shape = RoundedCornerShape(9.dp),
        color = if (activa) MaterialTheme.colorScheme.primary else Color.Transparent,
        contentColor = if (activa) {
            MaterialTheme.colorScheme.onPrimary
        } else {
            MaterialTheme.colorScheme.onSurfaceVariant
        },
        modifier = Modifier
            .widthIn(min = 96.dp)
            .selectable(
                selected = activa,
                role = Role.Tab,
                onClick = onClick,
            ),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center,
        ) {
            Icon(
                painter = painterResource(icono),
                contentDescription = null,
                modifier = Modifier.size(16.dp),
            )
            Spacer(Modifier.width(6.dp))
            Text(
                text = texto,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = if (activa) FontWeight.Bold else FontWeight.Medium,
            )
        }
    }
}

/**
 * Plegado de controles del Read-along: una píldora centrada que devuelve el
 * riel, el transporte y las acciones, o los esconde otra vez. Vive en el lugar
 * que dejan libre, así que nunca tapa el texto.
 */
@Composable
private fun BotonAlternarControles(visibles: Boolean, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 6.dp),
        horizontalArrangement = Arrangement.Center,
    ) {
        Surface(
            onClick = onClick,
            shape = RoundedCornerShape(12.dp),
            color = MaterialTheme.colorScheme.surfaceContainer,
            contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
            border = BorderStroke(TrazoTinta, MaterialTheme.coloresAurea.borde.copy(alpha = 0.45f)),
            modifier = Modifier.testTag(TAG_ALTERNAR_CONTROLES),
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Icon(
                    painter = painterResource(
                        if (visibles) R.drawable.ic_expand_more else R.drawable.ic_expand_less,
                    ),
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                )
                Text(
                    text = if (visibles) "Ocultar controles" else "Mostrar controles",
                    style = MaterialTheme.typography.labelLarge,
                )
            }
        }
    }
}

/**
 * Carátula grande con halo ambiental y chapas de estado; se ajusta al alto
 * disponible para que los metadatos nunca queden fuera de pantalla.
 */
@Composable
private fun CaratulaHero(state: ReproductorUiState) {
    BoxWithConstraints(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = Alignment.Center,
    ) {
        // La carátula nunca excede el alto disponible: con alto fijo se salía
        // de su caja y el título quedaba encima de la imagen.
        val ancho = minOf(ANCHO_PORTADA, maxHeight * (3f / 4f))
        Box(
            modifier = Modifier
                .width(ancho)
                .aspectRatio(3f / 4f)
                .rotate(-2f)
                .sombraDura(
                    color = MaterialTheme.coloresAurea.sombra,
                    desplazamiento = 6.dp,
                    radio = 10.dp,
                ),
        ) {
            PortadaLibro(
                coverPath = state.coverPath,
                titulo = state.bookTitle.orEmpty(),
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Crop,
                recorte = 10,
            )
            Box(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = 8.dp)
                    .size(width = 62.dp, height = 16.dp)
                    .background(
                        MaterialTheme.colorScheme.tertiary.copy(alpha = 0.72f),
                        RoundedCornerShape(1.dp),
                    ),
            )
            ChapaPortada(
                texto = "EN DISPOSITIVO",
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(8.dp),
                puntoColor = MaterialTheme.coloresAurea.exito,
            )
        }
    }
}

/** Título, autor, capítulo y sello de generación local. */
@Composable
private fun MetadatosPortada(state: ReproductorUiState) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(bottom = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            text = state.bookTitle ?: "Sin libro",
            style = MaterialTheme.typography.headlineMedium,
            textAlign = TextAlign.Center,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
        state.author?.let { autor ->
            Text(
                text = autor,
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.primary,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(top = 2.dp),
            )
        }
        Text(
            text = subtituloDeReproduccion(state),
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(top = 2.dp),
        )
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            modifier = Modifier.padding(top = 6.dp),
        ) {
            Icon(
                painter = painterResource(R.drawable.ic_check_circle),
                contentDescription = null,
                tint = MaterialTheme.colorScheme.tertiary,
                modifier = Modifier.size(14.dp),
            )
            Text(
                text = "Generado en dispositivo • Sin conexión",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun ChapaPortada(
    texto: String,
    modifier: Modifier = Modifier,
    icono: Int? = null,
    puntoColor: Color? = null,
) {
    Surface(
        shape = RoundedCornerShape(3.dp),
        color = MaterialTheme.colorScheme.surfaceContainer.copy(alpha = 0.92f),
        border = BorderStroke(TrazoTinta, MaterialTheme.coloresAurea.borde),
        modifier = modifier,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            if (puntoColor != null) {
                Box(
                    modifier = Modifier
                        .size(6.dp)
                        .background(puntoColor, CircleShape),
                )
            }
            icono?.let {
                Icon(
                    painter = painterResource(it),
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.secondary,
                    modifier = Modifier.size(13.dp),
                )
            }
            Text(
                text = texto,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurface,
            )
        }
    }
}

@Composable
private fun CabeceraReadAlong(state: ReproductorUiState) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(bottom = 6.dp),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(6.dp)
                    .background(MaterialTheme.colorScheme.primary, CircleShape),
            )
            Text(
                text = contextoDeCapitulo(state),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.primary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Text(
            text = state.bookTitle ?: "Sin libro",
            style = MaterialTheme.typography.titleMedium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(top = 2.dp),
        )
        Text(
            text = listOfNotNull(state.author, state.chapterTitle).joinToString(" — "),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

private fun contextoDeCapitulo(state: ReproductorUiState): String {
    val capitulo = "Capítulo ${state.chapterIndex + 1}"
    return if (state.chapters.isNotEmpty()) {
        "$capitulo de ${state.chapters.size}".uppercase()
    } else {
        capitulo.uppercase()
    }
}

private fun subtituloDeReproduccion(state: ReproductorUiState): String {
    state.error?.let { return it }
    if (!state.hasMedia) return "Este libro todavía no tiene capítulos listos para sonar."
    val capitulo = "Capítulo ${state.chapterIndex + 1}"
    return state.chapterTitle?.let { "$capitulo: $it" } ?: capitulo
}

/**
 * Scrubber con riel de 6 dp, caché local pintada bajo el progreso, tiempo
 * transcurrido/restante y pulgar que crece de 16 a 24 dp mientras se arrastra.
 * El audio es local, así que todo el riel va "cargado": no hay buffer de red.
 */
@Composable
private fun RielProgreso(
    positionMs: Long,
    durationMs: Long,
    habilitado: Boolean,
    onSeekTo: (Long) -> Unit,
) {
    var arrastrando by remember { mutableStateOf(false) }
    var fraccionArrastre by remember { mutableFloatStateOf(0f) }
    val duracionMs = durationMs.coerceAtLeast(1L)
    val fraccion = if (arrastrando) {
        fraccionArrastre
    } else {
        (positionMs.toFloat() / duracionMs).coerceIn(0f, 1f)
    }
    val tamanoPulgar by animateDpAsState(
        targetValue = if (arrastrando) 24.dp else 16.dp,
        label = "pulgar-scrubber",
    )
    val esquema = MaterialTheme.colorScheme
    val posicionMostrada = if (arrastrando) (fraccion * duracionMs).toLong() else positionMs
    val haptics = LocalHapticFeedback.current

    Column(modifier = Modifier.fillMaxWidth()) {
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp)
                .semantics {
                    progressBarRangeInfo = ProgressBarRangeInfo(fraccion, 0f..1f)
                    setProgress { objetivo ->
                        val destino = objetivo.coerceIn(0f, 1f) * duracionMs
                        onSeekTo(destino.toLong())
                        true
                    }
                }
                .pointerInput(habilitado, duracionMs) {
                    if (!habilitado) return@pointerInput
                    detectTapGestures { punto ->
                        val destino = (punto.x / size.width).coerceIn(0f, 1f) * duracionMs
                        onSeekTo(destino.toLong())
                    }
                }
                .pointerInput(habilitado, duracionMs) {
                    if (!habilitado) return@pointerInput
                    var lastMark = -1
                    detectHorizontalDragGestures(
                        onDragStart = { punto ->
                            arrastrando = true
                            fraccionArrastre = (punto.x / size.width).coerceIn(0f, 1f)
                            lastMark = hapticMark((fraccionArrastre * duracionMs).toLong())
                        },
                        onDragEnd = {
                            onSeekTo((fraccionArrastre * duracionMs).toLong())
                            arrastrando = false
                        },
                        onDragCancel = { arrastrando = false },
                    ) { change, _ ->
                        fraccionArrastre = (change.position.x / size.width).coerceIn(0f, 1f)
                        val mark = hapticMark((fraccionArrastre * duracionMs).toLong())
                        if (mark != lastMark) {
                            lastMark = mark
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        }
                    }
                },
            contentAlignment = Alignment.CenterStart,
        ) {
            val anchoRiel = maxWidth
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(6.dp)
                    .background(esquema.surfaceContainerHighest, CircleShape),
            )
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(6.dp)
                    .background(esquema.primary.copy(alpha = 0.28f), CircleShape),
            )
            Box(
                modifier = Modifier
                    .fillMaxWidth(fraccion)
                    .height(6.dp)
                    .background(esquema.primary, CircleShape),
            )
            Box(
                modifier = Modifier
                    .offset(x = (anchoRiel - tamanoPulgar) * fraccion)
                    .size(tamanoPulgar)
                    .background(esquema.primary, CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                Box(
                    modifier = Modifier
                        .size(tamanoPulgar * 0.35f)
                        .background(esquema.onPrimary, CircleShape),
                )
            }
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = formatearTiempo(posicionMostrada),
                style = EstiloTiempo,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                val restanteMs = (durationMs - posicionMostrada).coerceAtLeast(0L)
                Text(
                    text = "-${formatearTiempo(restanteMs)}",
                    style = EstiloTiempo,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    text = "•",
                    style = EstiloTiempo,
                    color = MaterialTheme.colorScheme.outline,
                )
                Text(
                    text = formatearTiempo(durationMs),
                    style = EstiloTiempo,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun Transporte(
    isPlaying: Boolean,
    onPlayPause: () -> Unit,
    onRetroceder: () -> Unit,
    onAvanzar: () -> Unit,
    onAnterior: () -> Unit,
    onSiguiente: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 8.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        BotonTransporte(
            icono = R.drawable.ic_replay_10,
            descripcion = "Retroceder 10 segundos",
            onClick = onRetroceder,
        )
        BotonTransporte(
            icono = R.drawable.ic_skip_previous,
            descripcion = "Capítulo anterior",
            tamanoIcono = 26,
            onClick = onAnterior,
        )
        Surface(
            onClick = onPlayPause,
            shape = RoundedCornerShape(14.dp),
            color = MaterialTheme.colorScheme.primary,
            contentColor = MaterialTheme.colorScheme.onPrimary,
            border = BorderStroke(TrazoTinta, MaterialTheme.coloresAurea.borde),
            modifier = Modifier
                .size(64.dp)
                .sombraDura(
                    color = MaterialTheme.coloresAurea.sombra,
                    desplazamiento = 3.dp,
                    radio = 14.dp,
                ),
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    painter = painterResource(
                        if (isPlaying) R.drawable.ic_pause_fill1 else R.drawable.ic_play_arrow_fill1,
                    ),
                    contentDescription = if (isPlaying) "Pausar" else "Reproducir",
                    modifier = Modifier.size(30.dp),
                )
            }
        }
        BotonTransporte(
            icono = R.drawable.ic_skip_next,
            descripcion = "Capítulo siguiente",
            tamanoIcono = 26,
            onClick = onSiguiente,
        )
        BotonTransporte(
            icono = R.drawable.ic_forward_30,
            descripcion = "Avanzar 30 segundos",
            onClick = onAvanzar,
        )
    }
}

@Composable
private fun BotonTransporte(
    icono: Int,
    descripcion: String,
    onClick: () -> Unit,
    tamanoIcono: Int = 24,
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(10.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        contentColor = MaterialTheme.colorScheme.onSurface,
        border = BorderStroke(TrazoTinta, MaterialTheme.coloresAurea.borde),
        modifier = Modifier.size(44.dp),
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(
                painter = painterResource(icono),
                contentDescription = descripcion,
                modifier = Modifier.size(tamanoIcono.dp),
            )
        }
    }
}

@Composable
private fun FilaAcciones(
    state: ReproductorUiState,
    totalMarcadores: Int,
    marcadoresHabilitados: Boolean,
    onAbrir: (HojaReproductor) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            AccionRapida(
                etiqueta = "Velocidad",
                textoCentral = formatearVelocidad(state.speed),
                onClick = { onAbrir(HojaReproductor.VELOCIDAD) },
                modifier = Modifier.weight(1f),
            )
            AccionRapida(
                etiqueta = "Sueño",
                icono = painterResource(R.drawable.ic_bedtime),
                badge = badgeDeSueno(state),
                activa = state.sleepActivo != TemporizadorApagado.Inactivo,
                onClick = { onAbrir(HojaReproductor.SUENO) },
                modifier = Modifier.weight(1f),
            )
            AccionRapida(
                etiqueta = "Capítulos",
                icono = painterResource(R.drawable.ic_format_list_bulleted),
                onClick = { onAbrir(HojaReproductor.CAPITULOS) },
                modifier = Modifier.weight(1f),
            )
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            AccionRapida(
                etiqueta = "Cola",
                icono = painterResource(R.drawable.ic_queue_music),
                onClick = { onAbrir(HojaReproductor.COLA) },
                modifier = Modifier.weight(1f),
            )
            AccionRapida(
                etiqueta = "Marcadores",
                icono = painterResource(R.drawable.ic_bookmarks),
                badge = totalMarcadores.takeIf { it > 0 }?.toString(),
                enabled = marcadoresHabilitados,
                onClick = { onAbrir(HojaReproductor.MARCADORES) },
                modifier = Modifier.weight(1f),
            )
            AccionRapida(
                etiqueta = "Historial",
                icono = painterResource(R.drawable.ic_history),
                badge = state.historial.size.takeIf { it > 0 }?.toString(),
                activa = state.puedeVolver,
                onClick = { onAbrir(HojaReproductor.HISTORIAL) },
                modifier = Modifier.weight(1f),
            )
        }
        if (!marcadoresHabilitados) {
            Text(
                text = "Los marcadores necesitan texto sincronizado del capítulo.",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

/** Texto del badge del temporizador: "20m", "fin" o "frase" según la pausa. */
private fun badgeDeSueno(state: ReproductorUiState): String? = when (val activo = state.sleepActivo) {
    TemporizadorApagado.Inactivo -> null
    TemporizadorApagado.FinDeCapitulo -> "fin"
    TemporizadorApagado.FinDeFrase -> "frase"
    is TemporizadorApagado.Duracion -> {
        val minutos = state.sleepRestanteMs
            ?.let { (it / MS_POR_MINUTO.toFloat()).roundToInt() }
            ?: activo.minutos
        "${minutos.coerceAtLeast(1)}m"
    }
}

private const val MS_POR_MINUTO = 60_000L

@Composable
private fun AccionRapida(
    etiqueta: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icono: Painter? = null,
    textoCentral: String? = null,
    badge: String? = null,
    activa: Boolean = false,
    enabled: Boolean = true,
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = modifier,
    ) {
        Box {
            Surface(
                onClick = onClick,
                enabled = enabled,
                shape = RoundedCornerShape(8.dp),
                color = MaterialTheme.colorScheme.surfaceContainer,
                border = BorderStroke(TrazoTinta, MaterialTheme.coloresAurea.borde),
                contentColor = when {
                    !enabled -> MaterialTheme.colorScheme.outline
                    icono != null -> if (activa) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.onSurface
                    }

                    else -> MaterialTheme.colorScheme.primary
                },
                modifier = Modifier
                    .size(48.dp)
                    .semantics { contentDescription = etiqueta },
            ) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    if (icono != null) {
                        Icon(
                            painter = icono,
                            contentDescription = null,
                            modifier = Modifier.size(22.dp),
                        )
                    } else if (textoCentral != null) {
                        Text(
                            text = textoCentral,
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                }
            }
            if (badge != null) {
                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary,
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .offset(x = 6.dp, y = (-4).dp),
                ) {
                    Text(
                        text = badge,
                        style = MaterialTheme.typography.labelSmall,
                        modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp),
                    )
                }
            }
        }
        Text(
            text = etiqueta,
            style = MaterialTheme.typography.labelSmall,
            color = if (enabled) {
                MaterialTheme.colorScheme.onSurfaceVariant
            } else {
                MaterialTheme.colorScheme.outline
            },
            maxLines = 1,
            modifier = Modifier.padding(top = 4.dp),
        )
    }
}

/**
 * "18:42" o "1:02:03" según la duración; figuras tabulares en la UI para que
 * los dígitos no bailen con cada tick.
 */
internal fun formatearTiempo(ms: Long): String {
    val totalSegundos = (ms / 1000).coerceAtLeast(0)
    val horas = totalSegundos / 3600
    val minutos = (totalSegundos % 3600) / 60
    val segundos = totalSegundos % 60
    return if (horas > 0) {
        "%d:%02d:%02d".format(horas, minutos, segundos)
    } else {
        "%d:%02d".format(minutos, segundos)
    }
}

/**
 * Marca temporal del riel que dispara la háptica: cada minuto de audio.
 * Deslizar dentro del mismo minuto no vuelve a vibrar.
 */
private const val HAPTIC_MARK_MS = 60_000L

private fun hapticMark(positionMs: Long): Int = (positionMs / HAPTIC_MARK_MS).toInt()

/** Brillo mínimo de ventana mientras dura el modo bolsillo. */
private const val POCKET_BRIGHTNESS = 0.01f

/** `startMs` de la frase activa del read-along, si se conoce. */
private fun activeSentenceStart(
    paragraphs: List<ReadAlongParagraph>,
    activeIndex: Int?,
): Long? {
    val index = activeIndex ?: return null
    return paragraphs.asSequence()
        .flatMap { paragraph -> paragraph.utterances }
        .firstOrNull { utterance -> utterance.index == index }
        ?.startMs
        ?.takeIf { startMs -> startMs >= 0L }
}

/** Botón de candado del reproductor: entra al modo bolsillo. */
@Composable
private fun PocketLockButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        onClick = onClick,
        shape = CircleShape,
        color = MaterialTheme.colorScheme.surfaceContainer.copy(alpha = 0.9f),
        contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
        border = BorderStroke(TrazoTinta, MaterialTheme.coloresAurea.borde),
        modifier = modifier
            .size(48.dp)
            .semantics { contentDescription = "Modo bolsillo" },
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(
                painter = painterResource(R.drawable.ic_lock),
                contentDescription = null,
                modifier = Modifier.size(18.dp),
            )
        }
    }
}

/**
 * Overlay del modo bolsillo: ventana propia a pantalla completa, fondo negro
 * puro, brillo al mínimo y sólo dos controles gigantes (retroceder 15 s y
 * play/pausa). La salida es deliberada: «Desbloquear» exige una pulsación
 * sostenida; atrás y los toques fuera de los controles no salen.
 */
@Composable
private fun PocketModeOverlay(
    isPlaying: Boolean,
    onPlayPause: () -> Unit,
    onRewind: () -> Unit,
    onUnlock: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Dialog(
        onDismissRequest = {},
        properties = DialogProperties(
            dismissOnBackPress = false,
            dismissOnClickOutside = false,
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false,
        ),
    ) {
        PocketWindowEffect()
        val guard = remember { PocketUnlockGuard() }
        var pressing by remember { mutableStateOf(false) }
        Box(
            modifier = modifier
                .fillMaxSize()
                .background(Color.Black)
                .pointerInput(Unit) { detectTapGestures { } },
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .safeDrawingPadding()
                    .padding(horizontal = 24.dp, vertical = 20.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Spacer(Modifier.weight(1f))
                Row(
                    horizontalArrangement = Arrangement.spacedBy(36.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    PocketControl(
                        icon = R.drawable.ic_restart_alt,
                        description = "Retroceder 15 segundos",
                        label = "15 s",
                        onClick = onRewind,
                    )
                    PocketControl(
                        icon = if (isPlaying) {
                            R.drawable.ic_pause_fill1
                        } else {
                            R.drawable.ic_play_arrow_fill1
                        },
                        description = if (isPlaying) "Pausar" else "Reproducir",
                        size = 128.dp,
                        filled = true,
                        onClick = onPlayPause,
                    )
                }
                Spacer(Modifier.weight(1f))
                Surface(
                    shape = RoundedCornerShape(30.dp),
                    color = Color.White.copy(alpha = if (pressing) 0.16f else 0.07f),
                    contentColor = Color.White,
                    modifier = Modifier
                        .semantics {
                            contentDescription = "Desbloquear modo bolsillo"
                            onClick(label = "Desbloquear") {
                                onUnlock()
                                true
                            }
                        }
                        .pointerInput(guard) {
                            detectTapGestures(
                                onPress = {
                                    pressing = true
                                    guard.onPress()
                                    val released = tryAwaitRelease()
                                    pressing = false
                                    if (released && guard.onRelease()) {
                                        onUnlock()
                                    } else {
                                        guard.onCancel()
                                    }
                                },
                            )
                        },
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 24.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.ic_lock),
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                        )
                        Text(text = "Desbloquear", style = MaterialTheme.typography.labelLarge)
                    }
                }
                Text(
                    text = "Mantén pulsado para salir",
                    style = MaterialTheme.typography.labelMedium,
                    color = Color.White.copy(alpha = 0.55f),
                    modifier = Modifier.padding(top = 10.dp),
                )
            }
        }
    }
}

/** Control circular gigante y de alto contraste del modo bolsillo. */
@Composable
private fun PocketControl(
    icon: Int,
    description: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    label: String? = null,
    size: Dp = 108.dp,
    filled: Boolean = false,
) {
    Surface(
        onClick = onClick,
        shape = CircleShape,
        color = if (filled) Color.White else Color.White.copy(alpha = 0.08f),
        contentColor = if (filled) Color.Black else Color.White,
        modifier = modifier
            .size(size)
            .semantics { contentDescription = description },
    ) {
        Box(contentAlignment = Alignment.Center) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Icon(
                    painter = painterResource(icon),
                    contentDescription = null,
                    modifier = Modifier.size(size * 0.38f),
                )
                if (label != null) {
                    Text(
                        text = label,
                        style = MaterialTheme.typography.titleMedium,
                        modifier = Modifier.padding(top = 2.dp),
                    )
                }
            }
        }
    }
}

/**
 * Baja el brillo de la ventana al mínimo mientras dura el modo bolsillo,
 * oculta las barras del sistema y restaura ambos al salir.
 */
@Composable
private fun PocketWindowEffect() {
    val view = LocalView.current
    DisposableEffect(view) {
        // El overlay vive en su propia ventana (Dialog): el brillo y las barras
        // se tocan ahí; si no se puede resolver, cae en la ventana Activity.
        val window = view.findWindow()
        val controller = window?.let { WindowCompat.getInsetsController(it, view) }
        val previousBrightness = window?.attributes?.screenBrightness
        val previousBehavior = controller?.systemBarsBehavior
        if (window != null) {
            val attributes = window.attributes
            attributes.screenBrightness = POCKET_BRIGHTNESS
            window.attributes = attributes
        }
        controller?.apply {
            systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            hide(WindowInsetsCompat.Type.systemBars())
        }
        onDispose {
            if (window != null) {
                val attributes = window.attributes
                attributes.screenBrightness = previousBrightness
                    ?: WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE
                window.attributes = attributes
            }
            controller?.apply {
                previousBehavior?.let { systemBarsBehavior = it }
                show(WindowInsetsCompat.Type.systemBars())
            }
        }
    }
}

/**
 * Avisa cuando se conecta un auricular mientras el reproductor está abierto,
 * para que el ViewModel arme el rebobinado de la próxima reanudación. Sólo
 * mira el tipo de dispositivo: no pide permisos ni toca el audio.
 */
@Composable
private fun AudioDeviceReconnectEffect(onReconnected: () -> Unit) {
    val context = LocalContext.current
    val current = rememberUpdatedState(onReconnected)
    DisposableEffect(context) {
        val audio = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
        val callback = object : AudioDeviceCallback() {
            override fun onAudioDevicesAdded(addedDevices: Array<out AudioDeviceInfo>) {
                if (addedDevices.any { device -> device.isHeadphoneSink() }) current.value()
            }
        }
        audio?.registerAudioDeviceCallback(callback, null)
        onDispose {
            audio?.unregisterAudioDeviceCallback(callback)
        }
    }
}

private fun AudioDeviceInfo.isHeadphoneSink(): Boolean {
    if (!isSink) return false
    return when (type) {
        AudioDeviceInfo.TYPE_WIRED_HEADPHONES,
        AudioDeviceInfo.TYPE_WIRED_HEADSET,
        AudioDeviceInfo.TYPE_USB_HEADSET,
        AudioDeviceInfo.TYPE_BLUETOOTH_A2DP -> true

        else -> false
    }
}

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

/** Ventana del overlay: la del Dialog si existe, si no la de la Activity. */
private fun View.findWindow(): Window? {
    var current: View? = this
    while (current != null) {
        if (current is DialogWindowProvider) return current.window
        current = current.parent as? View
    }
    return context.findActivity()?.window
}

/**
 * Guarda de la salida deliberada del modo bolsillo: un toque suelto no
 * desbloquea; sólo una pulsación sostenida [holdMs]. El reloj se inyecta para
 * probarla sin esperas reales.
 */
internal class PocketUnlockGuard(
    private val clock: () -> Long = System::currentTimeMillis,
    private val holdMs: Long = HOLD_TO_UNLOCK_MS,
) {

    private var pressedAtMs: Long? = null

    /** Empieza la pulsación del botón «Desbloquear». */
    fun onPress() {
        pressedAtMs = clock()
    }

    /** Suelta el botón: `true` sólo si se mantuvo al menos [holdMs]. */
    fun onRelease(): Boolean {
        val pressedAt = pressedAtMs ?: return false
        pressedAtMs = null
        return clock() - pressedAt >= holdMs
    }

    /** El gesto se canceló (arrastre, interrupción): no desbloquea. */
    fun onCancel() {
        pressedAtMs = null
    }

    companion object {

        /** Pulsación sostenida necesaria para salir del modo bolsillo. */
        const val HOLD_TO_UNLOCK_MS = 1_200L
    }
}

@Preview(showBackground = true)
@Composable
private fun PreviewReproductor() {
    AureaTheme {
        ContenidoReproductor(
            state = ReproductorUiState(
                bookId = "1",
                chapterIndex = 11,
                chapterTitle = "La biblioteca de Babel",
                bookTitle = "Ficciones",
                author = "Jorge Luis Borges",
                positionMs = 1_122_000,
                durationMs = 2_710_000,
                isPlaying = true,
                speed = 1.25f,
                hasMedia = true,
                rebobinadoSegundos = 10,
                chapters = listOf(
                    ChapterItem(0, "Tlön, Uqbar, Orbis Tertius", JobState.DONE, 100, 1_200_000),
                    ChapterItem(1, "El Sur", JobState.DONE, 100, 840_000),
                    ChapterItem(2, "El Aleph", JobState.RUNNING, 72, null),
                ),
            ),
            readAlongState = ReadAlongUiState(
                paragraphs = listOf(
                    ReadAlongParagraph(
                        index = 0,
                        utterances = listOf(
                            SidecarUtterance(
                                index = 0,
                                paragraphIndex = 0,
                                startMs = 0,
                                endMs = 1_500,
                                text = "Muerto, no faltarán manos piadosas que me tiren por la barandilla.",
                                charStart = 0,
                                charEnd = 68,
                            ),
                            SidecarUtterance(
                                index = 1,
                                paragraphIndex = 0,
                                startMs = 1_500,
                                endMs = 4_000,
                                text = "El universo (que otros llaman la Biblioteca) se compone de un " +
                                    "número indefinido de galerías hexagonales.",
                                charStart = 69,
                                charEnd = 184,
                            ),
                        ),
                    ),
                ),
                activeIndex = 1,
                activeParagraph = 0,
            ),
            marcadores = listOf(
                BookmarkEntity(
                    id = 1,
                    bookId = "1",
                    chapterIndex = 11,
                    sentenceIndex = 1,
                    positionMs = 1_122_000,
                    note = "La Biblioteca como metáfora del universo.",
                    createdAt = 0,
                ),
            ),
            onFraseTap = {},
            onUsuarioToca = {},
            onAutoScroll = {},
            onPlayPause = {},
            onSeekTo = {},
            onRetroceder = {},
            onAvanzar = {},
            onAnterior = {},
            onSiguiente = {},
            onCapitulo = {},
            onSpeed = {},
            onRebobinar = {},
            onSleep = { _, _ -> },
            onCrearMarcador = { _, _, _ -> },
            onBorrarMarcador = {},
            onActualizarNota = { _, _ -> },
            onIrAMarcador = {},
        )
    }
}
