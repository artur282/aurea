package com.artur282.aurea.ui.ajustes

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.artur282.aurea.R
import com.artur282.aurea.ui.kit.BloqueShimmer
import com.artur282.aurea.ui.kit.BotonContorno
import com.artur282.aurea.ui.kit.BotonPrimario
import com.artur282.aurea.ui.kit.EstadoVacio
import com.artur282.aurea.ui.kit.RadioTarjeta
import com.artur282.aurea.ui.theme.coloresAurea

/** Tag de la pantalla del diccionario para los tests instrumentados. */
const val TAG_DICCIONARIO_PRONUNCIACION = "diccionario-pronunciacion"

/** Tag del botón «Probar» para los tests instrumentados (el título repite el texto). */
const val TAG_BOTON_PROBAR = "diccionario-probar"

/** Tag del botón «Guardar diccionario» para los tests instrumentados. */
const val TAG_BOTON_GUARDAR = "diccionario-guardar"

/**
 * Pantalla «Diccionario de pronunciación» (rediseño fase 8): cabecera de estado
 * local, buscador, filas de regla escrita→fonética con probar/editar/borrar y
 * la tarjeta «Probar» que enseña el texto normalizado.
 *
 * El diccionario es local y manual (reglas de texto a texto); no hay asistente
 * de IA. Las reglas se aplican **al reconvertir un capítulo**: los capítulos ya
 * convertidos conservan su audio (decisión del plan).
 */
@Composable
fun PantallaDiccionario(
    viewModel: DiccionarioViewModel,
    modifier: Modifier = Modifier,
) {
    val state by viewModel.uiState.collectAsState()
    val contexto = LocalContext.current
    val exportarJson = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/json"),
    ) { uri ->
        if (uri != null) {
            runCatching {
                contexto.contentResolver.openOutputStream(uri)?.use { salida ->
                    salida.write(viewModel.jsonParaExportar().toByteArray(Charsets.UTF_8))
                } ?: error("No se pudo abrir el archivo")
            }.onFailure { error ->
                viewModel.onErrorImportacion(
                    "No se pudo exportar: " + (error.message ?: "error de escritura"),
                )
            }
        }
    }
    val importarJson = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri != null) {
            runCatching {
                contexto.contentResolver.openInputStream(uri)
                    ?.bufferedReader(Charsets.UTF_8)
                    ?.use { it.readText() }
                    ?: error("No se pudo abrir el archivo")
            }.onSuccess(viewModel::onImportarJson)
                .onFailure { error ->
                    viewModel.onErrorImportacion(
                        "No se pudo importar: " + (error.message ?: "error de lectura"),
                    )
                }
        }
    }
    ContenidoDiccionario(
        state = state,
        onAgregarRegla = viewModel::onAgregarRegla,
        onCambiarPatron = viewModel::onCambiarPatron,
        onCambiarReemplazo = viewModel::onCambiarReemplazo,
        onEliminarRegla = viewModel::onEliminarRegla,
        onCambiarProbarEntrada = viewModel::onCambiarProbarEntrada,
        onProbar = viewModel::onProbar,
        onGuardar = viewModel::onGuardar,
        onImportarJson = {
            importarJson.launch(arrayOf("application/json", "text/plain"))
        },
        onExportarJson = { exportarJson.launch("diccionario-aurea.json") },
        modifier = modifier.testTag(TAG_DICCIONARIO_PRONUNCIACION),
    )
}

/** Parte presentacional: estado inmutable y callbacks, sin ViewModel. */
@Composable
internal fun ContenidoDiccionario(
    state: DiccionarioUiState,
    onAgregarRegla: () -> Unit,
    onCambiarPatron: (Int, String) -> Unit,
    onCambiarReemplazo: (Int, String) -> Unit,
    onEliminarRegla: (Int) -> Unit,
    onCambiarProbarEntrada: (String) -> Unit,
    onProbar: () -> Unit,
    onGuardar: () -> Unit,
    onImportarJson: () -> Unit = {},
    onExportarJson: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    var consulta by rememberSaveable { mutableStateOf("") }
    if (state.cargando) {
        EsqueletoDiccionario(modifier)
        return
    }
    val visibles = state.reglas.withIndex()
        .filter { (_, regla) -> regla.coincideCon(consulta) }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item { CabeceraEstado(state.reglas.size) }
        item { AvisoDeReconversion() }
        item { CampoDeBusqueda(consulta = consulta, onCambiar = { consulta = it }) }
        item { CabeceraDeReglas(onAgregarRegla) }
        when {
            state.reglas.isEmpty() -> item {
                EstadoVacio(
                    icono = painterResource(R.drawable.ic_spellcheck),
                    titulo = "Sin reglas todavía",
                    texto = "El texto se convierte tal cual: añade una regla para " +
                        "ajustar una pronunciación.",
                )
            }
            visibles.isEmpty() -> item {
                EstadoVacio(
                    icono = painterResource(R.drawable.ic_search),
                    titulo = "Sin coincidencias",
                    texto = "Ninguna regla coincide con «$consulta».",
                )
            }
            else -> items(visibles, key = { it.index }) { (indice, regla) ->
                FilaDeRegla(
                    numero = indice + 1,
                    regla = regla,
                    onCambiarPatron = { valor -> onCambiarPatron(indice, valor) },
                    onCambiarReemplazo = { valor -> onCambiarReemplazo(indice, valor) },
                    onProbar = {
                        onCambiarProbarEntrada(regla.patron)
                        onProbar()
                    },
                    onEliminar = { onEliminarRegla(indice) },
                )
            }
        }
        item {
            SeccionProbar(
                entrada = state.probarEntrada,
                salida = state.probarSalida,
                onCambiarEntrada = onCambiarProbarEntrada,
                onProbar = onProbar,
            )
        }
        state.error?.let { mensaje ->
            item {
                Text(
                    text = mensaje,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                )
            }
        }
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                BotonContorno(
                    texto = "Importar JSON",
                    onClick = onImportarJson,
                    modifier = Modifier.weight(1f),
                )
                BotonContorno(
                    texto = "Exportar JSON",
                    onClick = onExportarJson,
                    habilitado = !state.hayErroresDePatron,
                    modifier = Modifier.weight(1f),
                )
            }
        }
        item {
            BotonPrimario(
                texto = if (state.guardando) "Guardando…" else "Guardar diccionario",
                onClick = onGuardar,
                habilitado = state.hayCambios && !state.hayErroresDePatron && !state.guardando,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag(TAG_BOTON_GUARDAR),
            )
        }
    }
}

/** Píldora «Local y manual» y contador de reglas, como la barra de estado. */
@Composable
private fun CabeceraEstado(total: Int) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Surface(shape = CircleShape, color = MaterialTheme.colorScheme.surfaceContainerHigh) {
            Row(
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_offline_bolt),
                    contentDescription = null,
                    tint = MaterialTheme.coloresAurea.exito,
                    modifier = Modifier.size(14.dp),
                )
                Text("Local y manual", style = MaterialTheme.typography.labelSmall)
            }
        }
        Text(
            text = if (total == 1) "1 regla activa" else "$total reglas activas",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun AvisoDeReconversion() {
    Text(
        text = "Las reglas se aplican al reconvertir un capítulo; los capítulos ya " +
            "convertidos conservan su audio.",
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

@Composable
private fun CampoDeBusqueda(consulta: String, onCambiar: (String) -> Unit) {
    OutlinedTextField(
        value = consulta,
        onValueChange = onCambiar,
        modifier = Modifier.fillMaxWidth(),
        placeholder = { Text("Buscar palabra o regla…") },
        leadingIcon = {
            Icon(
                painter = painterResource(R.drawable.ic_search),
                contentDescription = null,
            )
        },
        trailingIcon = {
            if (consulta.isNotEmpty()) {
                IconButton(onClick = { onCambiar("") }) {
                    Icon(
                        painter = painterResource(R.drawable.ic_close),
                        contentDescription = "Limpiar búsqueda",
                    )
                }
            }
        },
        singleLine = true,
    )
}

@Composable
private fun CabeceraDeReglas(onAgregarRegla: () -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = "Reglas de pronunciación",
            style = MaterialTheme.typography.titleMedium,
            modifier = Modifier.weight(1f),
        )
        BotonPrimario(
            texto = "Añadir regla",
            onClick = onAgregarRegla,
            icono = painterResource(R.drawable.ic_add),
        )
    }
}

@Composable
private fun FilaDeRegla(
    numero: Int,
    regla: ReglaEditable,
    onCambiarPatron: (String) -> Unit,
    onCambiarReemplazo: (String) -> Unit,
    onProbar: () -> Unit,
    onEliminar: () -> Unit,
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
                Text(
                    text = "Regla $numero",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.SemiBold,
                )
                Row {
                    IconButton(
                        onClick = onProbar,
                        enabled = regla.patron.isNotBlank() && regla.errorPatron == null,
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.ic_volume_up),
                            contentDescription = "Probar regla $numero",
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                    IconButton(onClick = onEliminar) {
                        Icon(
                            painter = painterResource(R.drawable.ic_delete),
                            contentDescription = "Eliminar regla $numero",
                            modifier = Modifier.size(20.dp),
                        )
                    }
                }
            }
            OutlinedTextField(
                value = regla.patron,
                onValueChange = onCambiarPatron,
                label = { Text("Patrón (regex)") },
                isError = regla.errorPatron != null,
                supportingText = regla.errorPatron?.let { mensaje -> { Text(mensaje) } },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_arrow_forward),
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(16.dp),
                )
                Text(
                    text = "Se pronunciará como",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            OutlinedTextField(
                value = regla.reemplazo,
                onValueChange = onCambiarReemplazo,
                label = { Text("Reemplazo fonético") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

@Composable
private fun SeccionProbar(
    entrada: String,
    salida: String?,
    onCambiarEntrada: (String) -> Unit,
    onProbar: () -> Unit,
) {
    Surface(
        shape = RoundedCornerShape(RadioTarjeta),
        color = MaterialTheme.colorScheme.surfaceContainer,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_hearing),
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(20.dp),
                )
                Text("Probar", style = MaterialTheme.typography.titleMedium)
            }
            OutlinedTextField(
                value = entrada,
                onValueChange = onCambiarEntrada,
                label = { Text("Texto de prueba") },
                modifier = Modifier.fillMaxWidth(),
            )
            BotonPrimario(
                texto = "Probar",
                onClick = onProbar,
                habilitado = entrada.isNotBlank(),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag(TAG_BOTON_PROBAR),
            )
            salida?.let { resultado ->
                Text(
                    text = "Resultado: $resultado",
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
        }
    }
}

@Composable
private fun EsqueletoDiccionario(modifier: Modifier) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        BloqueShimmer(
            modifier = Modifier
                .fillMaxWidth()
                .height(40.dp),
            shape = CircleShape,
        )
        repeat(3) {
            BloqueShimmer(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(150.dp),
                shape = RoundedCornerShape(RadioTarjeta),
            )
        }
    }
}

private fun ReglaEditable.coincideCon(consulta: String): Boolean {
    val termino = consulta.trim()
    if (termino.isEmpty()) return true
    return patron.contains(termino, ignoreCase = true) ||
        reemplazo.contains(termino, ignoreCase = true)
}
