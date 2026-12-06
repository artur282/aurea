package com.artur282.aurea.player

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.unit.dp
import com.artur282.aurea.R
import com.artur282.aurea.core.markdown.QuotesMarkdown
import com.artur282.aurea.core.readalong.ReadAlongParagraph
import com.artur282.aurea.data.BookmarkEntity
import com.artur282.aurea.ui.kit.AsaDeArrastre
import com.artur282.aurea.ui.kit.BotonContorno
import com.artur282.aurea.ui.kit.BotonPrimario
import com.artur282.aurea.ui.kit.ChipFiltro
import com.artur282.aurea.ui.kit.RadioHoja
import com.artur282.aurea.ui.kit.RadioTarjeta
import com.artur282.aurea.ui.theme.EstiloTiempo

/** Tag de la hoja de marcadores para los tests instrumentados. */
const val TAG_HOJA_MARCADORES = "hoja-marcadores"

/** Tag del campo de nota al crear un marcador. */
const val TAG_NOTA_MARCADOR = "nota-marcador"

/** Tag del botón que guarda el marcador nuevo. */
const val TAG_BOTON_GUARDAR_MARCADOR = "boton-guardar-marcador"

/** Tag del botón que exporta las citas en Markdown. */
const val TAG_EXPORTAR_CITAS = "exportar-citas"

/** Ajuste fino del tiempo de la marca: −5, −1, +1 y +5 segundos. */
private val AJUSTES_MS = listOf(-5_000L, -1_000L, 1_000L, 5_000L)

/**
 * Hoja de marcadores del reproductor: arriba la marca actual (frase activa,
 * ajuste ±1/5 s y nota opcional) y debajo la lista del libro, la más reciente
 * primero. Guardar usa la frase que corresponde a la posición ajustada; el
 * ajuste sólo mueve la marca, no la reproducción.
 *
 * «Exportar citas» arma un Markdown con libro, capítulo, tiempo, cita y nota
 * ([QuotesMarkdown]) y lo guarda con SAF (`text/markdown`). La cita se
 * resuelve con los [paragraphs] del capítulo activo; los marcadores de otros
 * capítulos conservan tiempo y nota.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HojaMarcadores(
    marcadores: List<BookmarkEntity>,
    paragraphs: List<ReadAlongParagraph>,
    activeIndex: Int?,
    chapterIndex: Int,
    positionMs: Long,
    onCrear: (Int, Long, String?) -> Unit,
    onBorrar: (Long) -> Unit,
    onActualizarNota: (Long, String?) -> Unit,
    onIrA: (BookmarkEntity) -> Unit,
    onCerrar: () -> Unit,
    bookTitle: String? = null,
    chapters: List<ChapterItem> = emptyList(),
) {
    val posicionBase = remember { positionMs }
    val indiceBase = remember { activeIndex }
    var ajusteMs by remember { mutableLongStateOf(0L) }
    var nota by remember { mutableStateOf("") }
    var etiquetas by remember { mutableStateOf(emptySet<String>()) }

    val contexto = LocalContext.current
    val citas = remember(marcadores, chapters, chapterIndex, paragraphs) {
        citasParaExportar(marcadores, chapters, chapterIndex, paragraphs)
    }
    var markdownPendiente by remember { mutableStateOf<String?>(null) }
    var mensajeExportacion by remember { mutableStateOf<String?>(null) }
    val exportarCitas = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("text/markdown"),
    ) { uri ->
        val contenido = markdownPendiente
        markdownPendiente = null
        if (uri != null && contenido != null) {
            mensajeExportacion = runCatching {
                contexto.contentResolver.openOutputStream(uri)?.use { salida ->
                    salida.write(contenido.toByteArray(Charsets.UTF_8))
                } ?: error("No se pudo abrir el archivo")
            }.fold(
                onSuccess = { "Citas exportadas." },
                onFailure = { error ->
                    "No se pudieron exportar las citas: " +
                        (error.message ?: "error de escritura")
                },
            )
        }
    }

    val posicionPendiente = (posicionBase + ajusteMs).coerceAtLeast(0L)
    val frasePendiente = fraseEn(paragraphs, posicionPendiente) ?: indiceBase

    ModalBottomSheet(
        onDismissRequest = onCerrar,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        shape = RoundedCornerShape(topStart = RadioHoja, topEnd = RadioHoja),
        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
        dragHandle = { AsaDeArrastre() },
        modifier = Modifier.testTag(TAG_HOJA_MARCADORES),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            CabeceraHoja(capitulo = chapterIndex)
            SeccionInstante(
                posicionMs = posicionPendiente,
                onAjustar = { delta -> ajusteMs = (ajusteMs + delta).coerceAtLeast(-posicionBase) },
            )
            SeccionFragmento(textoFrase = textoDeFrase(paragraphs, frasePendiente))
            CampoNota(
                nota = nota,
                onNotaChange = { texto ->
                    if (texto.length <= MarcadoresViewModel.MAX_CARACTERES_NOTA) nota = texto
                },
            )
            SeccionEtiquetas(
                seleccionadas = etiquetas,
                onAlternar = { etiqueta ->
                    etiquetas = if (etiqueta in etiquetas) {
                        etiquetas - etiqueta
                    } else {
                        etiquetas + etiqueta
                    }
                },
            )
            BotonPrimario(
                texto = "Guardar marcador (${formatearTiempo(posicionPendiente)})",
                onClick = {
                    val frase = frasePendiente
                    if (frase != null) {
                        onCrear(frase, posicionPendiente, nota)
                        nota = ""
                        ajusteMs = 0L
                        etiquetas = emptySet()
                    }
                },
                icono = painterResource(R.drawable.ic_check),
                habilitado = frasePendiente != null,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag(TAG_BOTON_GUARDAR_MARCADOR),
            )
            if (frasePendiente == null) {
                Text(
                    text = "Este capítulo no tiene texto sincronizado en esta posición; no se " +
                        "puede guardar un marcador.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            HorizontalDivider()
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("Tus marcadores", style = MaterialTheme.typography.titleMedium)
                BotonContorno(
                    texto = "Exportar citas",
                    onClick = {
                        markdownPendiente = QuotesMarkdown.build(
                            bookTitle = bookTitle.orEmpty(),
                            entries = citas,
                        )
                        mensajeExportacion = null
                        exportarCitas.launch(nombreArchivoDeCitas(bookTitle))
                    },
                    icono = painterResource(R.drawable.ic_markdown),
                    habilitado = marcadores.isNotEmpty(),
                    modifier = Modifier.testTag(TAG_EXPORTAR_CITAS),
                )
            }
            mensajeExportacion?.let { mensaje ->
                Text(
                    text = mensaje,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            ListaMarcadores(
                marcadores = marcadores,
                onIrA = onIrA,
                onBorrar = onBorrar,
                onActualizarNota = onActualizarNota,
            )
        }
    }
}

@Composable
private fun CabeceraHoja(capitulo: Int) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Surface(
            shape = CircleShape,
            color = MaterialTheme.colorScheme.primary.copy(alpha = 0.15f),
        ) {
            Icon(
                painter = painterResource(R.drawable.ic_bookmark_fill1),
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier
                    .padding(10.dp)
                    .size(22.dp),
            )
        }
        Column(modifier = Modifier.weight(1f)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text("Nuevo marcador", style = MaterialTheme.typography.titleLarge)
                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.secondaryContainer,
                ) {
                    Text(
                        text = "Cap. ${capitulo + 1}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun SeccionInstante(
    posicionMs: Long,
    onAjustar: (Long) -> Unit,
) {
    Surface(
        shape = RoundedCornerShape(RadioTarjeta),
        color = MaterialTheme.colorScheme.surfaceContainer,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Icon(
                        painter = painterResource(R.drawable.ic_schedule),
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(16.dp),
                    )
                    Text(
                        text = "Instante de audio",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Text(
                    text = "Audio sincronizado",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary,
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    AJUSTES_MS.take(2).forEach { delta ->
                        BotonDeAjuste(delta = delta, onAjustar = onAjustar)
                    }
                }
                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.primary.copy(alpha = 0.15f),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(8.dp)
                                .background(MaterialTheme.colorScheme.primary, CircleShape),
                        )
                        Text(
                            text = formatearTiempo(posicionMs),
                            style = EstiloTiempo,
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    AJUSTES_MS.drop(2).forEach { delta ->
                        BotonDeAjuste(delta = delta, onAjustar = onAjustar)
                    }
                }
            }
        }
    }
}

@Composable
private fun BotonDeAjuste(delta: Long, onAjustar: (Long) -> Unit) {
    Surface(
        onClick = { onAjustar(delta) },
        shape = RoundedCornerShape(8.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
    ) {
        Text(
            text = etiquetaAjuste(delta),
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
        )
    }
}

@Composable
private fun SeccionFragmento(textoFrase: String?) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Icon(
                painter = painterResource(R.drawable.ic_menu_book),
                contentDescription = null,
                tint = MaterialTheme.colorScheme.tertiary,
                modifier = Modifier.size(16.dp),
            )
            Text(
                text = "Fragmento de texto narrado",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        if (textoFrase == null) {
            Text(
                text = "Sin texto sincronizado en esta posición.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            return@Column
        }
        Surface(
            shape = RoundedCornerShape(RadioTarjeta),
            color = MaterialTheme.colorScheme.surfaceContainer,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Row(modifier = Modifier.height(IntrinsicSize.Min)) {
                Box(
                    modifier = Modifier
                        .width(4.dp)
                        .fillMaxHeight()
                        .background(MaterialTheme.colorScheme.primary, CircleShape),
                )
                Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        text = "«$textoFrase»",
                        style = MaterialTheme.typography.bodyMedium,
                        fontStyle = FontStyle.Italic,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                }
            }
        }
    }
}

@Composable
private fun CampoNota(
    nota: String,
    onNotaChange: (String) -> Unit,
) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_edit_note),
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(16.dp),
                )
                Text(
                    text = "Nota personal (opcional)",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Text(
                text = "${nota.length}/${MarcadoresViewModel.MAX_CARACTERES_NOTA}",
                style = EstiloTiempo,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        OutlinedTextField(
            value = nota,
            onValueChange = onNotaChange,
            placeholder = {
                Text(
                    text = "Añade una reflexión, idea o cita clave…",
                    color = MaterialTheme.colorScheme.outline,
                )
            },
            minLines = 3,
            modifier = Modifier
                .fillMaxWidth()
                .testTag(TAG_NOTA_MARCADOR),
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SeccionEtiquetas(
    seleccionadas: Set<String>,
    onAlternar: (String) -> Unit,
) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Icon(
                painter = painterResource(R.drawable.ic_label),
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(16.dp),
            )
            Text(
                text = "Etiquetas temáticas",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            ETIQUETAS_TEMATICAS.forEach { etiqueta ->
                ChipFiltro(
                    texto = etiqueta.texto,
                    seleccionado = etiqueta.texto in seleccionadas,
                    onClick = { onAlternar(etiqueta.texto) },
                    icono = painterResource(etiqueta.icono),
                )
            }
        }
    }
}

private fun etiquetaAjuste(deltaMs: Long): String {
    val segundos = deltaMs / 1_000
    return if (segundos > 0) "+$segundos s" else "$segundos s"
}

private fun textoDeFrase(paragraphs: List<ReadAlongParagraph>, index: Int?): String? =
    index?.let { buscado ->
        paragraphs
            .flatMap { it.utterances }
            .firstOrNull { frase -> frase.index == buscado }
    }?.text

private data class EtiquetaTematica(val texto: String, val icono: Int)

private val ETIQUETAS_TEMATICAS = listOf(
    EtiquetaTematica("Cita destacada", R.drawable.ic_star_fill1),
    EtiquetaTematica("Idea propia", R.drawable.ic_light_mode),
    EtiquetaTematica("Referencia", R.drawable.ic_auto_stories),
    EtiquetaTematica("Vocabulario", R.drawable.ic_spellcheck),
)
