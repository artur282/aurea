package com.artur282.audilibros.biblioteca

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.InputChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.artur282.audilibros.R
import com.artur282.audilibros.data.CollectionEntity
import com.artur282.audilibros.data.TagEntity
import com.artur282.audilibros.ui.kit.AsaDeArrastre
import com.artur282.audilibros.ui.kit.BotonPrimario
import com.artur282.audilibros.ui.kit.CabeceraSeccion
import com.artur282.audilibros.ui.kit.RadioHoja
import com.artur282.audilibros.ui.theme.AudilibrosTheme

/** Tag de la hoja de edición para los tests instrumentados. */
const val TAG_EDITAR_METADATOS = "editar-metadatos-sheet"

/**
 * Hoja de edición de metadatos (decisión 4: los chips de etiquetas y
 * colecciones viven aquí, sin pantalla propia en esta fase). Recibe estado
 * inmutable y callbacks; el dueño del estado es [EditarMetadatosViewModel].
 *
 * Se abre expandida (`skipPartiallyExpanded`): el formulario es largo y los
 * tests instrumentados comprueban campos que quedarían fuera de la mitad de
 * pantalla. El resto del estilo es el de [com.artur282.audilibros.ui.kit.HojaBase].
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EditarMetadatosSheet(
    state: EditarMetadatosUiState,
    onTituloChange: (String) -> Unit,
    onAutorChange: (String) -> Unit,
    onSerieChange: (String) -> Unit,
    onNumeroSerieChange: (String) -> Unit,
    onIdiomaChange: (String) -> Unit,
    onAgregarEtiqueta: (String) -> Unit,
    onQuitarEtiqueta: (Long) -> Unit,
    onAgregarColeccion: (String) -> Unit,
    onQuitarColeccion: (Long) -> Unit,
    onGuardar: () -> Unit,
    onDescartar: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDescartar,
        sheetState = sheetState,
        shape = RoundedCornerShape(topStart = RadioHoja, topEnd = RadioHoja),
        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
        dragHandle = { AsaDeArrastre() },
        modifier = modifier.testTag(TAG_EDITAR_METADATOS),
    ) {
        ContenidoEditarMetadatos(
            state = state,
            onTituloChange = onTituloChange,
            onAutorChange = onAutorChange,
            onSerieChange = onSerieChange,
            onNumeroSerieChange = onNumeroSerieChange,
            onIdiomaChange = onIdiomaChange,
            onAgregarEtiqueta = onAgregarEtiqueta,
            onQuitarEtiqueta = onQuitarEtiqueta,
            onAgregarColeccion = onAgregarColeccion,
            onQuitarColeccion = onQuitarColeccion,
            onGuardar = onGuardar,
        )
    }
}

/** Formulario completo, sin la hoja: se previsualiza y se testea con estado. */
@Composable
internal fun ContenidoEditarMetadatos(
    state: EditarMetadatosUiState,
    onTituloChange: (String) -> Unit,
    onAutorChange: (String) -> Unit,
    onSerieChange: (String) -> Unit,
    onNumeroSerieChange: (String) -> Unit,
    onIdiomaChange: (String) -> Unit,
    onAgregarEtiqueta: (String) -> Unit,
    onQuitarEtiqueta: (Long) -> Unit,
    onAgregarColeccion: (String) -> Unit,
    onQuitarColeccion: (Long) -> Unit,
    onGuardar: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var dialogo by remember { mutableStateOf<TipoChip?>(null) }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp)
            .padding(bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text("Editar metadatos", style = MaterialTheme.typography.titleLarge)
            Text(
                text = "Los metadatos ya se extraen al importar; aquí se corrigen o completan.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        CabeceraConIcono(R.drawable.ic_edit_note, "Metadatos bibliográficos")

        CampoTexto(
            valor = state.campos.titulo,
            onValorChange = onTituloChange,
            etiqueta = "Título de la obra",
            error = if (state.tituloObligatorio) EditarMetadatosViewModel.TITULO_OBLIGATORIO else null,
        )
        CampoTexto(
            valor = state.campos.autor,
            onValorChange = onAutorChange,
            etiqueta = "Autor / Creador principal",
        )
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            CampoTexto(
                valor = state.campos.serie,
                onValorChange = onSerieChange,
                etiqueta = "Serie o colección",
                modifier = Modifier.weight(2f),
            )
            CampoTexto(
                valor = state.campos.numeroSerie,
                onValorChange = onNumeroSerieChange,
                etiqueta = "Volumen",
                modifier = Modifier.weight(1f),
                tecladoNumero = true,
            )
        }
        CampoTexto(
            valor = state.campos.idioma,
            onValorChange = onIdiomaChange,
            etiqueta = "Idioma del texto base",
        )

        SeccionChips(
            titulo = "Etiquetas",
            vacio = "Sin etiquetas",
            chips = state.etiquetas.map { it.id to it.name },
            onAgregar = { dialogo = TipoChip.ETIQUETA },
            onQuitar = onQuitarEtiqueta,
        )
        SeccionChips(
            titulo = "Colecciones",
            vacio = "Sin colecciones",
            chips = state.colecciones.map { it.id to it.name },
            onAgregar = { dialogo = TipoChip.COLECCION },
            onQuitar = onQuitarColeccion,
        )

        state.error?.let { mensaje ->
            Text(
                text = mensaje,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error,
            )
        }
        BotonPrimario(
            texto = if (state.saving) "Guardando…" else "Guardar metadatos",
            onClick = onGuardar,
            icono = painterResource(R.drawable.ic_check),
            habilitado = !state.saving && !state.cargando,
            modifier = Modifier.fillMaxWidth(),
        )
    }

    dialogo?.let { tipo ->
        DialogoNuevoChip(
            tipo = tipo,
            onConfirmar = { nombre ->
                when (tipo) {
                    TipoChip.ETIQUETA -> onAgregarEtiqueta(nombre)
                    TipoChip.COLECCION -> onAgregarColeccion(nombre)
                }
                dialogo = null
            },
            onCancelar = { dialogo = null },
        )
    }
}

@Composable
private fun CabeceraConIcono(icono: Int, titulo: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Icon(
            painter = painterResource(icono),
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(20.dp),
        )
        Text(
            text = titulo,
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.primary,
        )
    }
}

@Composable
private fun CampoTexto(
    valor: String,
    onValorChange: (String) -> Unit,
    etiqueta: String,
    modifier: Modifier = Modifier,
    error: String? = null,
    tecladoNumero: Boolean = false,
) {
    TextField(
        value = valor,
        onValueChange = onValorChange,
        label = { Text(etiqueta) },
        isError = error != null,
        supportingText = error?.let { { Text(it) } },
        singleLine = true,
        keyboardOptions = if (tecladoNumero) {
            KeyboardOptions(keyboardType = KeyboardType.Number)
        } else {
            KeyboardOptions.Default
        },
        shape = RoundedCornerShape(topStart = 12.dp, topEnd = 12.dp, bottomStart = 4.dp, bottomEnd = 4.dp),
        colors = TextFieldDefaults.colors(
            focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
            unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
            errorContainerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
            focusedIndicatorColor = MaterialTheme.colorScheme.primary,
            unfocusedIndicatorColor = MaterialTheme.colorScheme.outlineVariant,
            errorIndicatorColor = MaterialTheme.colorScheme.error,
        ),
        modifier = modifier.fillMaxWidth(),
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SeccionChips(
    titulo: String,
    vacio: String,
    chips: List<Pair<Long, String>>,
    onAgregar: () -> Unit,
    onQuitar: (Long) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        CabeceraSeccion(
            titulo = titulo,
            trailing = {
                TextButton(onClick = onAgregar) {
                    Icon(
                        painter = painterResource(R.drawable.ic_add),
                        contentDescription = null,
                        modifier = Modifier.size(16.dp),
                    )
                    Text("Añadir", modifier = Modifier.padding(start = 4.dp))
                }
            },
        )
        if (chips.isEmpty()) {
            Text(
                text = vacio,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        } else {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                chips.forEach { (id, nombre) ->
                    InputChip(
                        selected = true,
                        onClick = { onQuitar(id) },
                        label = { Text(nombre) },
                        trailingIcon = {
                            Icon(
                                painter = painterResource(R.drawable.ic_close),
                                contentDescription = "Quitar $nombre",
                                modifier = Modifier.size(16.dp),
                            )
                        },
                    )
                }
            }
        }
    }
}

@Composable
private fun DialogoNuevoChip(
    tipo: TipoChip,
    onConfirmar: (String) -> Unit,
    onCancelar: () -> Unit,
) {
    var nombre by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onCancelar,
        title = { Text(if (tipo == TipoChip.ETIQUETA) "Nueva etiqueta" else "Nueva colección") },
        text = {
            OutlinedTextField(
                value = nombre,
                onValueChange = { nombre = it },
                label = { Text("Nombre") },
                singleLine = true,
            )
        },
        confirmButton = {
            TextButton(
                onClick = { onConfirmar(nombre) },
                enabled = nombre.isNotBlank(),
            ) {
                Text("Añadir")
            }
        },
        dismissButton = {
            TextButton(onClick = onCancelar) { Text("Cancelar") }
        },
    )
}

private enum class TipoChip { ETIQUETA, COLECCION }

@Preview(showBackground = true)
@Composable
private fun PreviewEditarMetadatos() {
    AudilibrosTheme {
        ContenidoEditarMetadatos(
            state = EditarMetadatosUiState(
                cargando = false,
                campos = CamposMetadatos(
                    titulo = "Ficciones",
                    autor = "Jorge Luis Borges",
                    serie = "Clásicos",
                    numeroSerie = "2",
                    idioma = "es",
                ),
                etiquetas = listOf(TagEntity(id = 1, name = "Ficción especulativa")),
                colecciones = listOf(
                    CollectionEntity(id = 1, name = "Clásicos del siglo XX", createdAt = 0),
                ),
            ),
            onTituloChange = {},
            onAutorChange = {},
            onSerieChange = {},
            onNumeroSerieChange = {},
            onIdiomaChange = {},
            onAgregarEtiqueta = {},
            onQuitarEtiqueta = {},
            onAgregarColeccion = {},
            onQuitarColeccion = {},
            onGuardar = {},
        )
    }
}
