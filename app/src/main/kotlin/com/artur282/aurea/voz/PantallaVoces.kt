package com.artur282.aurea.voz

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.artur282.aurea.R
import com.artur282.aurea.tts.KokoroSpanishVoices
import com.artur282.aurea.ui.kit.BadgeEstado
import com.artur282.aurea.ui.kit.BarraProgreso
import com.artur282.aurea.ui.kit.BotonContorno
import com.artur282.aurea.ui.kit.BotonPrimario
import com.artur282.aurea.ui.kit.BotonTonal
import com.artur282.aurea.ui.kit.CabeceraSeccion
import com.artur282.aurea.ui.kit.ChipFiltro
import com.artur282.aurea.ui.kit.EstadoVacio
import com.artur282.aurea.ui.kit.TarjetaSeccion
import com.artur282.aurea.ui.theme.AureaTheme
import com.artur282.aurea.ui.theme.coloresAurea
import com.artur282.aurea.voz.catalogo.FAMILIA_PIPER
import com.artur282.aurea.voz.catalogo.GeneroDeVoz
import com.artur282.aurea.voz.catalogo.VocesRemotas
import com.artur282.aurea.voz.catalogo.MuestraDeVoz
import com.artur282.aurea.voz.catalogo.OrigenDeVoz
import com.artur282.aurea.voz.catalogo.VozRemota
import com.artur282.aurea.voz.descarga.FaseDeDescarga
import com.artur282.aurea.voz.descarga.ProgresoDeDescarga

/** Tag de la lista de voces para los tests instrumentados. */
const val TAG_LISTA_VOCES = "lista-voces"

/** Tag del botón de importación de la cabecera. */
const val TAG_IMPORTAR_VOZ = "importar-voz"

/** Tag de la sección de voces en línea para los tests instrumentados. */
const val TAG_SECCION_ONLINE = "voces-en-linea"

/** Tag del botón «Descargar» de una voz remota. */
fun tagDescargarVoz(id: String): String = "descargar-$id"

/** Tag del botón «Muestra»/«Detener» de una muestra remota. */
fun tagMuestraDeVoz(url: String): String = "muestra-$url"

/** Tag del botón «Probar»/«Detener» de la prueba local de una voz. */
fun tagProbarVoz(id: String): String = "probar-$id"

/** Tag del buscador del catálogo en línea. */
const val TAG_BUSQUEDA_VOCES = "busqueda-voces"

/** Tag de los chips de género; `null` es el chip «Todos». */
fun tagGeneroDeVoz(genero: GeneroDeVoz?): String = "genero-${genero?.name ?: "TODOS"}"

/** Tag de los chips de país; `null` es el chip «Todos». */
fun tagPaisDeVoz(pais: String?): String = "pais-${pais ?: "TODOS"}"

/** Acciones de la sección de voces en línea, agrupadas para la UI. */
data class AccionesVocesOnline(
    val onDescargar: (String) -> Unit = {},
    val onDescargaAlternativa: (String) -> Unit = {},
    val onCancelarDescarga: () -> Unit = {},
    val onReproducirMuestra: (String) -> Unit = {},
    val onDetenerMuestra: () -> Unit = {},
    val onBuscar: (String) -> Unit = {},
    val onGenero: (GeneroDeVoz?) -> Unit = {},
    val onPais: (String?) -> Unit = {},
)

/**
 * Catálogo de voces (fase 4, T6; voces en línea en la fase 7, T3) según la
 * lámina `cat_logo_de_voces`: cabecera con importación, resumen de espacio,
 * chips de filtro, tarjetas de voz instalada (con borrado y tamaño) y
 * repositorio de voces descargables.
 *
 * «Probar» no navega ni toca la red: sintetiza en el dispositivo una frase
 * corta con la config de **esa** voz (ver [VocesViewModel.onProbarVoz]) y la
 * alterna con «Detener» mientras suena. La descarga es la única red de la
 * pantalla y es siempre manual; la conversión y la reproducción siguen siendo
 * 100 % offline.
 *
 * [onProbarVoz] ya no se invoca: se conserva con valor por defecto mientras el
 * shell termina de migrar la navegación al detalle avanzado, para no romper a
 * los llamadores en vuelo. La prueba real es local y vive en el ViewModel.
 */
@Composable
fun PantallaVoces(
    viewModel: VocesViewModel,
    modifier: Modifier = Modifier,
    onProbarVoz: () -> Unit = {},
) {
    val state by viewModel.uiState.collectAsState()
    val importLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocumentTree(),
    ) { treeUri ->
        if (treeUri != null) viewModel.importar(treeUri)
    }

    ContenidoVoces(
        state = state,
        onOrden = viewModel::onOrden,
        onImportar = { importLauncher.launch(null) },
        onProbarVoz = viewModel::onProbarVoz,
        onDetenerPreview = viewModel::detenerPreview,
        onMarcarPredeterminada = viewModel::marcarPredeterminada,
        onPedirBorrado = viewModel::pedirBorrado,
        accionesOnline = AccionesVocesOnline(
            onDescargar = viewModel::onDescargarVoz,
            onDescargaAlternativa = viewModel::onDescargaAlternativa,
            onCancelarDescarga = viewModel::onCancelarDescarga,
            onReproducirMuestra = viewModel::onReproducirMuestra,
            onDetenerMuestra = viewModel::onDetenerMuestra,
            onBuscar = viewModel::onBuscarOnline,
            onGenero = viewModel::onFiltrarGeneroOnline,
            onPais = viewModel::onFiltrarPaisOnline,
        ),
        modifier = modifier,
    )

    state.aBorrar?.let { voz ->
        DialogoBorradoVoz(
            voz = voz,
            onConfirmar = viewModel::confirmarBorrado,
            onCancelar = viewModel::cancelarBorrado,
        )
    }
}

/** Parte presentacional: estado inmutable y callbacks, sin ViewModel. */
@Composable
internal fun ContenidoVoces(
    state: VocesUiState,
    onOrden: (VoiceOrder) -> Unit,
    onImportar: () -> Unit,
    onProbarVoz: (String) -> Unit,
    onDetenerPreview: () -> Unit,
    onMarcarPredeterminada: (String) -> Unit,
    onPedirBorrado: (VoiceInfo) -> Unit,
    accionesOnline: AccionesVocesOnline = AccionesVocesOnline(),
    modifier: Modifier = Modifier,
) {
    var soloInstaladas by rememberSaveable { mutableStateOf(false) }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .testTag(TAG_LISTA_VOCES),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item(key = "cabecera") {
            CabeceraVoces(state = state, onImportar = onImportar)
        }
        item(key = "resumen") {
            ResumenVoces(state = state)
        }
        if (state.cargando) {
            item(key = "cargando") { CargandoVoces() }
        } else if (state.vacia) {
            item(key = "vacia") { VocesVacias(onImportar = onImportar) }
        } else {
            item(key = "titulo-instaladas") {
                CabeceraSeccion(
                    titulo = "Voces en el dispositivo",
                    contador = state.voces.size,
                    trailing = { OrdenDeVoces(orden = state.orden, onOrden = onOrden) },
                )
            }
            items(state.voces, key = { it.id }) { voz ->
                TarjetaVoz(
                    voz = voz,
                    predeterminada = state.predeterminada == voz.id,
                    probando = state.previewLocalSonando == voz.id,
                    preparando = state.previewLocalSonando == voz.id &&
                        state.previewLocalPreparando,
                    onProbar = { onProbarVoz(voz.id) },
                    onDetener = onDetenerPreview,
                    onMarcarPredeterminada = { onMarcarPredeterminada(voz.id) },
                    onBorrar = { onPedirBorrado(voz) },
                )
            }
            state.previewLocalError?.let { mensaje ->
                item(key = "error-preview") {
                    Text(
                        text = mensaje,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                    )
                }
            }
        }
        item(key = "online") {
            SeccionVocesOnline(
                state = state,
                soloInstaladas = soloInstaladas,
                onSoloInstaladas = { soloInstaladas = it },
                acciones = accionesOnline,
            )
        }
    }
}

/** Cabecera de la lámina: motor local, importación SAF y su progreso. */
@Composable
private fun CabeceraVoces(
    state: VocesUiState,
    onImportar: () -> Unit,
) {
    TarjetaSeccion {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Surface(shape = CircleShape, color = MaterialTheme.colorScheme.primaryContainer) {
                Icon(
                    painter = painterResource(R.drawable.ic_record_voice_over),
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onPrimaryContainer,
                    modifier = Modifier
                        .padding(10.dp)
                        .size(24.dp),
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Voces ONNX",
                    style = MaterialTheme.typography.titleSmall,
                )
                Text(
                    text = "El motor corre en el dispositivo: sin red al convertir ni al " +
                        "reproducir. Las descargas son manuales y bajo demanda.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        BotonPrimario(
            texto = "Importar voz",
            onClick = onImportar,
            icono = painterResource(R.drawable.ic_upload_file),
            habilitado = state.importando == null,
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 12.dp)
                .testTag(TAG_IMPORTAR_VOZ),
        )
        state.importando?.let { progreso ->
            Text(
                text = "Importando… ${progreso.copiedFiles}/${progreso.totalFiles} " +
                    "ficheros (${formatVoiceSize(progreso.copiedBytes)} de " +
                    "${formatVoiceSize(progreso.totalBytes)})",
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.padding(top = 8.dp),
            )
        }
        state.error?.let { mensaje ->
            Text(
                text = "Error: $mensaje",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error,
                modifier = Modifier.padding(top = 8.dp),
            )
        }
    }
}

/**
 * Resumen del gestor: cuántas voces hay, cuánto ocupan de verdad en disco, el
 * paquete compartido de Kokoro (una descarga sirve para las tres), cómo se
 * ordena/filtra y cómo se importa. Es la explicación que faltaba para no
 * confundir «3 voces» con «3 paquetes de 126 MB».
 */
@Composable
private fun ResumenVoces(state: VocesUiState) {
    TarjetaSeccion {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_hard_drive),
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.secondary,
                    modifier = Modifier
                        .padding(8.dp)
                        .size(20.dp),
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Voces en el dispositivo",
                    style = MaterialTheme.typography.titleSmall,
                )
                Text(
                    text = resumenDeEspacio(state),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        if (state.kokoroBytes > 0L) {
            Text(
                text = "Paquete compartido: las ${KokoroSpanishVoices.ALL.size} voces Kokoro " +
                    "viven en un solo paquete de ${formatVoiceSize(state.kokoroBytes)}; " +
                    "descargarlo una vez sirve para las tres.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 10.dp),
            )
        }
        Text(
            text = "Orden por nombre o tamaño; el catálogo en línea se filtra por texto, " +
                "género y país.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(top = 6.dp),
        )
        Text(
            text = "Importar: una carpeta con el modelo .onnx, tokens.txt y espeak-ng-data/.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(top = 6.dp),
        )
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.padding(top = 10.dp),
        ) {
            Icon(
                painter = painterResource(R.drawable.ic_wifi),
                contentDescription = null,
                tint = MaterialTheme.colorScheme.secondary,
                modifier = Modifier.size(16.dp),
            )
            Text(
                text = "Descargas solo por Wi-Fi",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

/** «3 listas · 126,2 MB en disco», con las incompletas sólo si las hay. */
private fun resumenDeEspacio(state: VocesUiState): String = buildString {
    append(state.instaladas.size)
    append(if (state.instaladas.size == 1) " lista" else " listas")
    if (state.incompletas > 0) {
        append(" · ")
        append(state.incompletas)
        append(if (state.incompletas == 1) " incompleta" else " incompletas")
    }
    append(" · ")
    append(formatVoiceSize(state.totalBytes))
    append(" en disco")
}

/** Chips de orden de la lista instalada (Nombre / Tamaño). */
@Composable
private fun OrdenDeVoces(
    orden: VoiceOrder,
    onOrden: (VoiceOrder) -> Unit,
) {
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        VoiceOrder.entries.forEach { opcion ->
            ChipFiltro(
                texto = etiquetaDe(opcion),
                seleccionado = orden == opcion,
                onClick = { onOrden(opcion) },
            )
        }
    }
}

@Composable
private fun TarjetaVoz(
    voz: VoiceInfo,
    predeterminada: Boolean,
    probando: Boolean,
    preparando: Boolean,
    onProbar: () -> Unit,
    onDetener: () -> Unit,
    onMarcarPredeterminada: () -> Unit,
    onBorrar: () -> Unit,
) {
    TarjetaSeccion {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            AvatarDeVoz(nombre = voz.name)
            Column(modifier = Modifier.weight(1f)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text(
                        text = voz.name,
                        style = MaterialTheme.typography.titleMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    if (predeterminada) {
                        BadgeEstado(
                            texto = "Predeterminada",
                            color = MaterialTheme.colorScheme.secondary,
                        )
                    }
                }
                Text(
                    text = detalleDe(voz),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            IconButton(onClick = onBorrar) {
                Icon(
                    painter = painterResource(R.drawable.ic_delete),
                    contentDescription = "Borrar ${voz.name}",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.padding(top = 10.dp),
        ) {
            if (voz.installed) {
                BotonTonal(
                    texto = if (probando) "Detener" else "Probar",
                    onClick = if (probando) onDetener else onProbar,
                    icono = painterResource(
                        if (probando) {
                            R.drawable.ic_pause_fill1
                        } else {
                            R.drawable.ic_play_arrow_fill1
                        },
                    ),
                    modifier = Modifier.testTag(tagProbarVoz(voz.id)),
                )
                if (!predeterminada) {
                    TextButton(onClick = onMarcarPredeterminada) {
                        Text("Usar como predeterminada")
                    }
                }
            } else {
                BadgeEstado(
                    texto = "Incompleta: falta una pieza",
                    color = MaterialTheme.colorScheme.error,
                )
            }
        }
        if (voz.installed && probando) {
            Text(
                text = if (preparando) "Preparando la muestra…" else "Sonando…",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.secondary,
                modifier = Modifier.padding(top = 6.dp),
            )
        }
    }
}

/** Iniciales de la voz sobre la superficie alta, como en la lámina. */
@Composable
private fun AvatarDeVoz(nombre: String) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        modifier = Modifier.size(44.dp),
    ) {
        Box(contentAlignment = Alignment.Center) {
            Text(
                text = inicialesDe(nombre),
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.secondary,
            )
        }
    }
}

@Composable
private fun SeccionVocesOnline(
    state: VocesUiState,
    soloInstaladas: Boolean,
    onSoloInstaladas: (Boolean) -> Unit,
    acciones: AccionesVocesOnline,
) {
    val visibles = state.catalogoOnlineVisible.filter { !soloInstaladas || it.instalada }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 8.dp)
            .testTag(TAG_SECCION_ONLINE),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        CabeceraSeccion(
            titulo = "Voces en línea",
            contador = visibles.size,
        )
        Text(
            text = "De las fuentes oficiales de sherpa-onnx, con checksum verificado " +
                "antes de instalar. Las voces se prueban en el dispositivo al instalarlas.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        CampoDeBusqueda(
            texto = state.filtroOnline.texto,
            onBuscar = acciones.onBuscar,
        )
        FilaDeChipsOnline(
            state = state,
            soloInstaladas = soloInstaladas,
            onSoloInstaladas = onSoloInstaladas,
            acciones = acciones,
        )
        FiltroDeGenero(
            seleccionado = state.filtroOnline.genero,
            onGenero = acciones.onGenero,
        )
        Text(
            text = "${visibles.size} de ${state.catalogoRemoto.size} voces",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        if (visibles.isEmpty()) {
            Text(
                text = "Ninguna voz coincide con el filtro.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        } else {
            visibles.forEach { estado ->
                TarjetaVozRemota(
                    estado = estado,
                    muestraSonando = state.muestraSonando,
                    vocesEnPaquete = state.catalogoRemoto.count {
                        it.voz.packageId == estado.voz.packageId
                    },
                    acciones = acciones,
                )
            }
        }
    }
}

/** Fila de chips del catálogo: Todos, Instaladas y los países publicados. */
@Composable
private fun FilaDeChipsOnline(
    state: VocesUiState,
    soloInstaladas: Boolean,
    onSoloInstaladas: (Boolean) -> Unit,
    acciones: AccionesVocesOnline,
) {
    val sinFiltros = !soloInstaladas &&
        state.filtroOnline.pais == null &&
        state.filtroOnline.genero == null
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        ChipFiltro(
            texto = "Todos",
            seleccionado = sinFiltros,
            onClick = {
                acciones.onPais(null)
                acciones.onGenero(null)
                onSoloInstaladas(false)
            },
        )
        ChipFiltro(
            texto = "Instaladas (${state.catalogoRemoto.count { it.instalada }})",
            seleccionado = soloInstaladas,
            onClick = { onSoloInstaladas(!soloInstaladas) },
        )
        state.paisesOnline.forEach { pais ->
            ChipFiltro(
                texto = pais,
                seleccionado = state.filtroOnline.pais == pais,
                onClick = { acciones.onPais(pais) },
                modifier = Modifier.testTag(tagPaisDeVoz(pais)),
            )
        }
    }
}

@Composable
private fun CampoDeBusqueda(
    texto: String,
    onBuscar: (String) -> Unit,
) {
    OutlinedTextField(
        value = texto,
        onValueChange = onBuscar,
        modifier = Modifier
            .fillMaxWidth()
            .testTag(TAG_BUSQUEDA_VOCES),
        singleLine = true,
        leadingIcon = {
            Icon(
                painter = painterResource(R.drawable.ic_search),
                contentDescription = null,
            )
        },
        placeholder = { Text("Buscar por nombre o idioma") },
    )
}

@Composable
private fun FiltroDeGenero(
    seleccionado: GeneroDeVoz?,
    onGenero: (GeneroDeVoz?) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(
            text = "Género",
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            ChipFiltro(
                texto = "Todos",
                seleccionado = seleccionado == null,
                onClick = { onGenero(null) },
                modifier = Modifier.testTag(tagGeneroDeVoz(null)),
            )
            GeneroDeVoz.entries.forEach { genero ->
                ChipFiltro(
                    texto = genero.etiqueta,
                    seleccionado = seleccionado == genero,
                    onClick = { onGenero(genero) },
                    modifier = Modifier.testTag(tagGeneroDeVoz(genero)),
                )
            }
        }
    }
}

@Composable
private fun TarjetaVozRemota(
    estado: EstadoVozRemota,
    muestraSonando: String?,
    vocesEnPaquete: Int,
    acciones: AccionesVocesOnline,
) {
    val voz = estado.voz
    TarjetaSeccion {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                modifier = Modifier.size(44.dp),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        painter = painterResource(R.drawable.ic_cloud_download),
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.secondary,
                        modifier = Modifier.size(22.dp),
                    )
                }
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = voz.nombre,
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = detalleDeVozRemota(voz),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (estado.instalada) {
                BadgeEstado(
                    texto = "Instalada",
                    color = MaterialTheme.coloresAurea.exito,
                )
            }
        }
        Row(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            modifier = Modifier.padding(top = 8.dp),
        ) {
            BadgeEstado(
                texto = voz.idioma,
                color = MaterialTheme.coloresAurea.info,
            )
            if (voz.genero != GeneroDeVoz.SIN_DATO) {
                BadgeEstado(
                    texto = voz.genero.etiqueta,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        MuestrasDeVoz(
            muestras = voz.muestras,
            muestraSonando = muestraSonando,
            acciones = acciones,
        )
        estado.descarga?.let { progreso ->
            FilaDeDescarga(progreso = progreso, onCancelar = acciones.onCancelarDescarga)
        }
        estado.error?.let { mensaje ->
            Text(
                text = "No se pudo descargar: $mensaje",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error,
                modifier = Modifier.padding(top = 8.dp),
            )
            if (!estado.instalada && estado.descarga == null) {
                TextButton(onClick = { acciones.onDescargar(voz.id) }) {
                    Text("Reintentar")
                }
            }
            if (estado.ofreceAlternativa) {
                TextButton(onClick = { acciones.onDescargaAlternativa(voz.id) }) {
                    Text("Probar desde HuggingFace")
                }
            }
        }
        if (!estado.instalada && vocesEnPaquete > 1) {
            Text(
                text = "Paquete compartido: una descarga de ${formatVoiceSize(voz.sizeBytes)} " +
                    "sirve para estas $vocesEnPaquete voces; se instala una sola vez.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 8.dp),
            )
        }
        if (!estado.instalada && estado.descarga == null) {
            BotonPrimario(
                texto = "Descargar",
                onClick = { acciones.onDescargar(voz.id) },
                icono = painterResource(R.drawable.ic_download),
                modifier = Modifier
                    .padding(top = 8.dp)
                    .testTag(tagDescargarVoz(voz.id)),
            )
        }
    }
}

@Composable
private fun MuestrasDeVoz(
    muestras: List<MuestraDeVoz>,
    muestraSonando: String?,
    acciones: AccionesVocesOnline,
) {
    if (muestras.isEmpty()) {
        Text(
            text = "Sin muestra remota publicada: se prueba en el dispositivo al " +
                "instalar el paquete.",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(top = 8.dp),
        )
        return
    }
    Column(
        verticalArrangement = Arrangement.spacedBy(4.dp),
        modifier = Modifier.padding(top = 8.dp),
    ) {
        muestras.forEach { muestra ->
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (muestras.size > 1) {
                    Text(
                        text = muestra.titulo,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                BotonDeMuestra(
                    muestra = muestra,
                    sonando = muestraSonando == muestra.url,
                    acciones = acciones,
                )
            }
        }
    }
}

@Composable
private fun BotonDeMuestra(
    muestra: MuestraDeVoz,
    sonando: Boolean,
    acciones: AccionesVocesOnline,
) {
    BotonContorno(
        texto = if (sonando) "Detener" else "Muestra",
        onClick = {
            if (sonando) acciones.onDetenerMuestra() else acciones.onReproducirMuestra(muestra.url)
        },
        icono = painterResource(R.drawable.ic_volume_up),
        modifier = Modifier.testTag(tagMuestraDeVoz(muestra.url)),
    )
}

@Composable
private fun FilaDeDescarga(
    progreso: ProgresoDeDescarga,
    onCancelar: () -> Unit,
) {
    Column(
        verticalArrangement = Arrangement.spacedBy(6.dp),
        modifier = Modifier.padding(top = 10.dp),
    ) {
        Text(
            text = etiquetaDeProgreso(progreso),
            style = MaterialTheme.typography.bodySmall,
        )
        if (progreso.hayTotal) {
            BarraProgreso(
                progreso = progreso.bytes.toFloat() / progreso.totalBytes,
                color = MaterialTheme.colorScheme.secondary,
            )
        } else {
            LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = if (progreso.hayTotal && progreso.fase != FaseDeDescarga.EXTRAYENDO) {
                    "${formatVoiceSize(progreso.bytes)} de " +
                        formatVoiceSize(progreso.totalBytes)
                } else {
                    formatVoiceSize(progreso.bytes)
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.weight(1f),
            )
            TextButton(onClick = onCancelar) { Text("Cancelar") }
        }
    }
}

@Composable
private fun CargandoVoces() {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 48.dp),
        contentAlignment = Alignment.Center,
    ) {
        CircularProgressIndicator()
    }
}

@Composable
private fun VocesVacias(onImportar: () -> Unit) {
    EstadoVacio(
        icono = painterResource(R.drawable.ic_record_voice_over),
        titulo = "No hay voces instaladas",
        texto = "Importa una carpeta con el modelo .onnx, tokens.txt y " +
            "espeak-ng-data/, o descarga una voz del catálogo en línea.",
        accion = {
            BotonPrimario(
                texto = "Importar primera voz",
                onClick = onImportar,
                icono = painterResource(R.drawable.ic_add),
            )
        },
    )
}

@Composable
private fun DialogoBorradoVoz(
    voz: VoiceInfo,
    onConfirmar: () -> Unit,
    onCancelar: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onCancelar,
        icon = {
            Icon(
                painter = painterResource(R.drawable.ic_warning),
                contentDescription = null,
            )
        },
        title = { Text("Borrar «${voz.name}»") },
        text = {
            Text(text = textoDeBorrado(voz))
        },
        confirmButton = {
            TextButton(onClick = onConfirmar) { Text("Borrar") }
        },
        dismissButton = {
            TextButton(onClick = onCancelar) { Text("Cancelar") }
        },
    )
}

/** El paquete Kokoro se comparte entre las 3 voces; cada Piper es uno solo. */
private fun textoDeBorrado(voz: VoiceInfo): String =
    if (esPaqueteKokoroCompartido(voz.id)) {
        "Se borrará el paquete Kokoro compartido (${formatVoiceSize(voz.sizeBytes)}) " +
            "y las 3 voces saldrán del catálogo. Tus libros y su audio " +
            "convertido no se tocan."
    } else {
        "Se borrará «${voz.name}» (${formatVoiceSize(voz.sizeBytes)}) del dispositivo. " +
            "Tus libros y su audio convertido no se tocan."
    }

private fun detalleDe(voz: VoiceInfo): String = listOfNotNull(
    voz.language ?: "Idioma sin identificar",
    formatVoiceSize(voz.sizeBytes),
    // Piper es monohablante: «Hablante 0» no aporta nada.
    etiquetaHablante(voz.speakerId).takeIf { voz.family != FAMILIA_PIPER },
    "Paquete compartido".takeIf { esPaqueteKokoroCompartido(voz.id) },
    if (voz.installed) "Instalada" else "Incompleta",
).joinToString(" · ")

private fun detalleDeVozRemota(voz: VozRemota): String = listOfNotNull(
    voz.idioma,
    formatVoiceSize(voz.sizeBytes),
    voz.speakerId?.let { "Hablante $it" },
).joinToString(" · ")

private fun etiquetaDeProgreso(progreso: ProgresoDeDescarga): String = buildString {
    append(
        when (progreso.fase) {
            FaseDeDescarga.DESCARGANDO -> "Descargando"
            FaseDeDescarga.VERIFICANDO -> "Verificando checksum"
            FaseDeDescarga.EXTRAYENDO -> "Extrayendo"
        },
    )
    if (progreso.hayTotal && progreso.fase == FaseDeDescarga.DESCARGANDO) {
        val porcentaje = progreso.bytes * 100 / progreso.totalBytes
        append(" · $porcentaje %")
    }
    if (progreso.archivosTotales > 0) {
        append(" · ${progreso.archivosHechos}/${progreso.archivosTotales} ficheros")
    }
}

private fun etiquetaDe(orden: VoiceOrder): String = when (orden) {
    VoiceOrder.NOMBRE -> "Nombre"
    VoiceOrder.TAMANO -> "Tamaño"
}

/** Dos letras del nombre del modelo para el avatar de la tarjeta. */
internal fun inicialesDe(nombre: String): String {
    val palabra = nombre.split('-', '_', ' ', '·')
        .firstOrNull { token -> token.length > 2 && token.any { it.isLetter() } }
        ?: nombre
    return palabra.filter { it.isLetter() }
        .take(2)
        .uppercase()
        .ifEmpty { "?" }
}

@Preview(showBackground = true)
@Composable
private fun PreviewVoces() {
    AureaTheme {
        val paquete = KokoroSpanishVoices.PACKAGE_ID
        val instaladas = KokoroSpanishVoices.ALL.map { voz ->
            VoiceInfo(
                id = KokoroSpanishVoices.idFor(paquete, voz.speakerId),
                name = "Kokoro · " + voz.name,
                language = "es",
                sizeBytes = 181_000_000,
                speakerId = voz.speakerId,
                installed = true,
            )
        }
        ContenidoVoces(
            state = VocesUiState(
                cargando = false,
                predeterminada = instaladas.first().id,
                voces = instaladas,
                catalogoRemoto = VocesRemotas.TODAS.map { voz ->
                    EstadoVozRemota(voz = voz, instalada = true)
                },
            ),
            onOrden = {},
            onImportar = {},
            onProbarVoz = {},
            onDetenerPreview = {},
            onMarcarPredeterminada = {},
            onPedirBorrado = {},
        )
    }
}
