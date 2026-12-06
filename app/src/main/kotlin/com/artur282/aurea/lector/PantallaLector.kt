package com.artur282.aurea.lector

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.artur282.aurea.R
import com.artur282.aurea.ui.kit.BadgeEstado
import com.artur282.aurea.ui.kit.BloqueShimmer
import com.artur282.aurea.ui.kit.BotonTonal
import com.artur282.aurea.ui.kit.CabeceraSeccion
import com.artur282.aurea.ui.kit.ChipFiltro
import com.artur282.aurea.ui.kit.EstadoVacio
import com.artur282.aurea.ui.kit.HojaBase
import com.artur282.aurea.ui.kit.RadioTarjeta
import com.artur282.aurea.ui.kit.TarjetaSeccion

/** Tag de la pantalla de lectura para los tests instrumentados. */
const val TAG_LECTOR = "lector"

/** Tag de la lista de párrafos para los tests instrumentados. */
const val TAG_LECTOR_TEXTO = "lector_texto"

/** Tag de la hoja de capítulos del lector para los tests instrumentados. */
const val TAG_HOJA_CAPITULOS_LECTOR = "lector_hoja_capitulos"

/** Tag del acceso «Aa» a la hoja «Lectura» para los tests instrumentados. */
const val TAG_AA_LECTOR = "lector_aa"

/** Tag del párrafo [posicion] para los tests instrumentados. */
fun tagParrafoLector(posicion: Int): String = "lector_parrafo_$posicion"

/** Tag del chip «Escuchar desde aquí» del párrafo [posicion]. */
fun tagEscucharDesdeAqui(posicion: Int): String = "lector_escuchar_$posicion"

/** Tag del acceso fijo «Escuchar desde aquí» para los tests instrumentados. */
const val TAG_ESCUCHAR_DESDE_AQUI_FIJO = "lector_escuchar_fijo"

/** Ancho máximo de la columna de lectura para que las líneas no se estiren. */
private val ANCHO_LECTURA = 640.dp

/**
 * Espacio que reserva la lista al final para que el acceso fijo no tape el
 * último párrafo ni su botón de escucha.
 */
private val ALTO_ACCESO_ESCUCHA = 96.dp

/**
 * Índice del párrafo que se ve arriba en la lista, acotado a [total] párrafos.
 * Devuelve `null` si no hay párrafos. Es la resolución pura del acceso fijo
 * «Escuchar desde aquí»: un capítulo nuevo con el scroll del anterior nunca
 * produce un índice fuera de la lista.
 */
internal fun indiceDelPrimerParrafoVisible(firstVisibleItemIndex: Int, total: Int): Int? =
    if (total <= 0) null else firstVisibleItemIndex.coerceIn(0, total - 1)

/**
 * Modo lectura con ViewModel: cabecera compacta con capítulo, navegación y
 * acceso «Aa» a la hoja «Lectura», texto por párrafos con tipografía, margen y
 * paleta persistidos, hoja de capítulos, botón «Escuchar desde aquí» por
 * párrafo y, cuando el capítulo tiene audio, un acceso fijo al párrafo que se
 * ve arriba.
 */
@Composable
fun PantallaLector(
    viewModel: LectorViewModel,
    modifier: Modifier = Modifier,
) {
    val state by viewModel.uiState.collectAsState()
    var ajustesAbiertos by rememberSaveable { mutableStateOf(false) }
    var capitulosAbiertos by rememberSaveable { mutableStateOf(false) }

    ContenidoLector(
        state = state,
        onParrafoTap = viewModel::onParrafoTap,
        onAnterior = viewModel::onAnterior,
        onSiguiente = viewModel::onSiguiente,
        onAbrirCapitulos = { capitulosAbiertos = true },
        onAbrirAjustes = { ajustesAbiertos = true },
        modifier = modifier,
    )
    if (ajustesAbiertos) {
        HojaLectura(
            tamanoSp = state.tamanoSp,
            interlineado = state.interlineado,
            margenDp = state.margenLateralDp,
            paleta = state.paleta,
            onTamano = viewModel::onTamanoTexto,
            onInterlineado = viewModel::onInterlineado,
            onMargen = viewModel::onMargenLateral,
            onPaleta = viewModel::onPaleta,
            onCerrar = { ajustesAbiertos = false },
        )
    }
    if (capitulosAbiertos) {
        HojaCapitulosLector(
            capitulos = state.capitulos,
            chapterIndex = state.chapterIndex,
            onCapitulo = { index ->
                capitulosAbiertos = false
                viewModel.onCapitulo(index)
            },
            onCerrar = { capitulosAbiertos = false },
        )
    }
}

/**
 * Parte presentacional: estado inmutable y callbacks, sin ViewModel. Es la
 * puerta que usan los tests instrumentados y las previsualizaciones.
 *
 * El dueño del scroll es este composable: el `LazyListState` se hoistea aquí
 * para que el acceso fijo «Escuchar desde aquí» sepa qué párrafo se ve arriba,
 * y se pasa a la lista sin que nadie más lo mueva.
 */
@Composable
fun ContenidoLector(
    state: LectorUiState,
    onParrafoTap: (Int) -> Unit,
    onAnterior: () -> Unit,
    onSiguiente: () -> Unit,
    onAbrirCapitulos: () -> Unit,
    onAbrirAjustes: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val listaState = rememberLazyListState()
    Column(
        modifier = modifier
            .fillMaxSize()
            .testTag(TAG_LECTOR),
    ) {
        CabeceraLector(
            state = state,
            onAnterior = onAnterior,
            onSiguiente = onSiguiente,
            onAbrirCapitulos = onAbrirCapitulos,
            onAbrirAjustes = onAbrirAjustes,
        )
        when {
            state.cargando -> CargandoTexto()
            state.error != null -> AvisoLectura(state.error)
            state.parrafos.isEmpty() -> LectorVacio()
            else -> Box(modifier = Modifier.weight(1f)) {
                ListaParrafos(
                    state = state,
                    onParrafoTap = onParrafoTap,
                    colores = coloresDeLectura(state.paleta),
                    listaState = listaState,
                    modifier = Modifier.fillMaxSize(),
                )
                if (state.audioDisponible) {
                    AccesoEscuchaFija(
                        listaState = listaState,
                        totalParrafos = state.parrafos.size,
                        onParrafoTap = onParrafoTap,
                        modifier = Modifier.align(Alignment.BottomCenter),
                    )
                }
            }
        }
    }
}

@Composable
private fun CabeceraLector(
    state: LectorUiState,
    onAnterior: () -> Unit,
    onSiguiente: () -> Unit,
    onAbrirCapitulos: () -> Unit,
    onAbrirAjustes: () -> Unit,
) {
    val capitulo = state.capitulos.firstOrNull { it.index == state.chapterIndex }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 8.dp, vertical = 4.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = onAnterior, enabled = state.hayAnterior) {
                Icon(
                    painter = painterResource(R.drawable.ic_arrow_back),
                    contentDescription = "Capítulo anterior",
                )
            }
            Column(
                modifier = Modifier.weight(1f),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(
                    text = capitulo?.title ?: "Capítulo ${state.chapterIndex + 1}",
                    style = MaterialTheme.typography.titleSmall,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.Center,
                )
                state.titulo?.let { titulo ->
                    Text(
                        text = titulo,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            IconButton(onClick = onSiguiente, enabled = state.haySiguiente) {
                Icon(
                    painter = painterResource(R.drawable.ic_arrow_forward),
                    contentDescription = "Capítulo siguiente",
                )
            }
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            ChipFiltro(
                texto = "Capítulos",
                seleccionado = false,
                onClick = onAbrirCapitulos,
                icono = painterResource(R.drawable.ic_format_list_bulleted),
            )
            ChipFiltro(
                texto = "Aa",
                seleccionado = false,
                onClick = onAbrirAjustes,
                icono = painterResource(R.drawable.ic_text_fields),
                modifier = Modifier.testTag(TAG_AA_LECTOR),
            )
            if (state.reproduciendo) {
                BadgeEstado(
                    texto = "Sonando",
                    color = MaterialTheme.colorScheme.primary,
                )
            }
        }
        if (!state.audioDisponible && state.parrafos.isNotEmpty()) {
            NotaSinAudio()
        }
    }
}

/**
 * Texto del capítulo: párrafos en una columna de ancho de lectura, con
 * `SelectionContainer` para copiar, el margen lateral elegido, la paleta de
 * fondo/tinta y el botón de salto al audio si toca. El `LazyListState` llega
 * hoisteado y, con audio, se reserva abajo el alto del acceso fijo para que no
 * tape el último párrafo.
 */
@Composable
private fun ListaParrafos(
    state: LectorUiState,
    onParrafoTap: (Int) -> Unit,
    colores: ColoresDeLectura,
    listaState: LazyListState,
    modifier: Modifier = Modifier,
) {
    LazyColumn(
        state = listaState,
        modifier = modifier
            .fillMaxWidth()
            .background(colores.fondo)
            .testTag(TAG_LECTOR_TEXTO),
        contentPadding = PaddingValues(
            top = 8.dp,
            bottom = if (state.audioDisponible) ALTO_ACCESO_ESCUCHA else 8.dp,
        ),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        itemsIndexed(state.parrafos) { posicion, texto ->
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = state.margenLateralDp.dp),
                contentAlignment = Alignment.TopCenter,
            ) {
                ParrafoLector(
                    posicion = posicion,
                    texto = texto,
                    tamanoSp = state.tamanoSp,
                    interlineado = state.interlineado,
                    colorTexto = colores.texto,
                    audioDisponible = state.audioDisponible,
                    onParrafoTap = onParrafoTap,
                    modifier = Modifier.widthIn(max = ANCHO_LECTURA),
                )
            }
        }
    }
}

/**
 * Acceso fijo del lector: apunta al párrafo que se ve arriba y reanuda el audio
 * en él con el mismo `onParrafoTap` que los botones por párrafo. Lee el scroll
 * dentro de este composable, así que desplazarse sólo recompone la barra cuando
 * cambia de párrafo, y no escribe progreso por hacer scroll.
 */
@Composable
private fun AccesoEscuchaFija(
    listaState: LazyListState,
    totalParrafos: Int,
    onParrafoTap: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val indice = indiceDelPrimerParrafoVisible(
        firstVisibleItemIndex = listaState.firstVisibleItemIndex,
        total = totalParrafos,
    ) ?: return
    Surface(
        onClick = { onParrafoTap(indice) },
        shape = RoundedCornerShape(RadioTarjeta),
        color = MaterialTheme.colorScheme.primaryContainer,
        contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
        shadowElevation = 6.dp,
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 8.dp)
            .testTag(TAG_ESCUCHAR_DESDE_AQUI_FIJO),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                painter = painterResource(R.drawable.ic_play_arrow_fill1),
                contentDescription = null,
                modifier = Modifier.size(20.dp),
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Escuchar desde aquí",
                    style = MaterialTheme.typography.titleSmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = "Párrafo ${indice + 1}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.72f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
private fun ParrafoLector(
    posicion: Int,
    texto: String,
    tamanoSp: Int,
    interlineado: Float,
    colorTexto: Color,
    audioDisponible: Boolean,
    onParrafoTap: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .testTag(tagParrafoLector(posicion))
            .padding(vertical = 6.dp),
    ) {
        SelectionContainer {
            Text(
                text = texto,
                color = colorTexto,
                style = MaterialTheme.typography.bodyLarge.copy(
                    fontSize = tamanoSp.sp,
                    lineHeight = (tamanoSp * interlineado).sp,
                ),
                modifier = Modifier.fillMaxWidth(),
            )
        }
        if (audioDisponible) {
            BotonTonal(
                texto = "Escuchar desde aquí",
                onClick = { onParrafoTap(posicion) },
                icono = painterResource(R.drawable.ic_play_arrow_fill1),
                modifier = Modifier
                    .padding(top = 8.dp)
                    .testTag(tagEscucharDesdeAqui(posicion)),
            )
        }
    }
}

@Composable
private fun NotaSinAudio() {
    TarjetaSeccion(modifier = Modifier.padding(top = 4.dp)) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Icon(
                painter = painterResource(R.drawable.ic_info),
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(18.dp),
            )
            Text(
                text = "Sin audio convertido: este capítulo todavía no tiene audio; " +
                    "el texto sigue disponible.",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun AvisoLectura(texto: String) {
    Surface(
        shape = RoundedCornerShape(RadioTarjeta),
        color = MaterialTheme.colorScheme.errorContainer,
        modifier = Modifier
            .fillMaxWidth()
            .padding(16.dp),
    ) {
        Row(
            modifier = Modifier.padding(16.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Icon(
                painter = painterResource(R.drawable.ic_warning),
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onErrorContainer,
                modifier = Modifier.size(20.dp),
            )
            Text(
                text = texto,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onErrorContainer,
            )
        }
    }
}

@Composable
private fun LectorVacio() {
    EstadoVacio(
        icono = painterResource(R.drawable.ic_menu_book),
        titulo = "Este capítulo no tiene texto",
        texto = "Prueba con otro capítulo desde «Capítulos».",
        modifier = Modifier.fillMaxSize(),
    )
}

@Composable
private fun CargandoTexto() {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        repeat(6) { linea ->
            BloqueShimmer(
                modifier = Modifier
                    .fillMaxWidth(if (linea == 5) 0.55f else 1f)
                    .height(14.dp),
            )
        }
    }
}

/** Hoja de capítulos del lector: todos navegables, el actual resaltado. */
@Composable
internal fun HojaCapitulosLector(
    capitulos: List<CapituloDeLectura>,
    chapterIndex: Int,
    onCapitulo: (Int) -> Unit,
    onCerrar: () -> Unit,
) {
    HojaBase(
        onDismiss = onCerrar,
        modifier = Modifier.testTag(TAG_HOJA_CAPITULOS_LECTOR),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .padding(bottom = 24.dp),
        ) {
            CabeceraSeccion(
                titulo = "Capítulos",
                contador = capitulos.size,
                modifier = Modifier.padding(bottom = 8.dp),
            )
            LazyColumn(
                modifier = Modifier.heightIn(max = 420.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                items(capitulos, key = { it.index }) { capitulo ->
                    FilaCapituloLector(
                        capitulo = capitulo,
                        actual = capitulo.index == chapterIndex,
                        onClick = { onCapitulo(capitulo.index) },
                    )
                }
            }
        }
    }
}

@Composable
private fun FilaCapituloLector(
    capitulo: CapituloDeLectura,
    actual: Boolean,
    onClick: () -> Unit,
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(RadioTarjeta),
        color = if (actual) {
            MaterialTheme.colorScheme.primaryContainer
        } else {
            Color.Transparent
        },
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "${capitulo.index + 1}",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.width(24.dp),
            )
            Text(
                text = capitulo.title ?: "Capítulo ${capitulo.index + 1}",
                style = MaterialTheme.typography.bodyLarge,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
        }
    }
}
