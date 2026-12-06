package com.artur282.aurea.conversion

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.artur282.aurea.R
import com.artur282.aurea.data.JobState
import com.artur282.aurea.ui.kit.BarraProgreso
import com.artur282.aurea.ui.kit.BotonContorno
import com.artur282.aurea.ui.kit.BotonPrimario
import com.artur282.aurea.ui.kit.BotonTonal
import com.artur282.aurea.ui.kit.CabeceraSeccion
import com.artur282.aurea.ui.kit.TarjetaSeccion
import com.artur282.aurea.ui.theme.coloresAurea

/**
 * Pantalla de conversión por libro según la lámina: elige un EPUB con SAF,
 * enseña el título, el avance global y los capítulos con su estado y progreso
 * reales (observados de Room), con convertir, cancelar y reintentar.
 *
 * El estado y las acciones viven en [ConversionViewModel]; aquí sólo se pinta.
 * La copia del EPUB al almacenamiento privado la hace [BookIntake], así que no
 * se pide permiso persistible de SAF.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PantallaConversion(viewModel: ConversionViewModel = viewModel()) {
    val state by viewModel.state.collectAsState()
    val filePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri != null) viewModel.importar(uri)
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        TarjetaSeccion {
            Text(
                text = "Convertir un libro",
                style = MaterialTheme.typography.titleMedium,
            )
            Text(
                text = "EPUB o PDF a audio con sidecar, un capítulo por trabajo y sin red.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            BotonTonal(
                texto = "Elegir EPUB o PDF",
                onClick = { filePicker.launch(ARCHIVO_MIME_TYPES) },
                icono = painterResource(R.drawable.ic_file_open),
                habilitado = !state.importing,
                modifier = Modifier.padding(top = 10.dp),
            )
            if (state.importing) {
                Text(
                    text = "Importando el archivo…",
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.padding(top = 8.dp),
                )
            }
            state.error?.let { mensaje ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "Error: $mensaje",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                        modifier = Modifier.weight(1f),
                    )
                    TextButton(onClick = viewModel::onErrorVisto) { Text("Cerrar") }
                }
            }
        }
        if (state.hasBook) {
            ResumenDelLibro(state = state, viewModel = viewModel)
            CabeceraSeccion(
                titulo = "Capítulos",
                contador = state.chapters.size,
            )
            state.chapters.forEach { chapter -> FilaCapitulo(chapter) }
        }
    }
}

@Composable
private fun ResumenDelLibro(
    state: ConversionUiState,
    viewModel: ConversionViewModel,
) {
    TarjetaSeccion {
        Text(
            text = state.title.orEmpty().ifEmpty { "Libro sin título" },
            style = MaterialTheme.typography.titleLarge,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
        Text(
            text = "${state.doneCount} de ${state.chapters.size} capítulos convertidos",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        BarraProgreso(
            progreso = state.overallProgress / 100f,
            modifier = Modifier.padding(top = 10.dp),
        )
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.padding(top = 10.dp),
        ) {
            BotonPrimario(
                texto = if (state.doneCount > 0 && state.hasActiveChapters) {
                    "Reanudar"
                } else {
                    "Convertir"
                },
                onClick = viewModel::convertir,
                icono = painterResource(R.drawable.ic_play_arrow_fill1),
            )
            BotonContorno(
                texto = "Cancelar",
                onClick = viewModel::cancelar,
                icono = painterResource(R.drawable.ic_close),
                habilitado = state.hasActiveChapters,
            )
            BotonTonal(
                texto = "Reintentar",
                onClick = viewModel::reintentar,
                icono = painterResource(R.drawable.ic_refresh),
                habilitado = state.hasFailedChapters,
            )
        }
    }
}

@Composable
private fun FilaCapitulo(chapter: ChapterUi) {
    TarjetaSeccion {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                text = tituloDeCapitulo(chapter),
                style = MaterialTheme.typography.bodyLarge,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            Text(
                text = etiquetaDeEstado(chapter),
                style = MaterialTheme.typography.labelMedium,
                color = colorDeEstado(chapter.state),
            )
        }
        if (chapter.state == JobState.RUNNING) {
            BarraProgreso(
                progreso = chapter.progress / 100f,
                modifier = Modifier.padding(top = 8.dp),
            )
        }
        chapter.error?.let { mensaje ->
            Text(
                text = mensaje,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error,
                modifier = Modifier.padding(top = 6.dp),
            )
        }
    }
}

@Composable
private fun colorDeEstado(state: JobState) = when (state) {
    JobState.PENDING -> MaterialTheme.colorScheme.onSurfaceVariant
    JobState.RUNNING -> MaterialTheme.coloresAurea.info
    JobState.DONE -> MaterialTheme.coloresAurea.exito
    JobState.FAILED -> MaterialTheme.colorScheme.error
    JobState.EVICTED -> MaterialTheme.colorScheme.tertiary
}

private fun tituloDeCapitulo(chapter: ChapterUi): String {
    val numero = "Capítulo ${chapter.index + 1}"
    val titulo = chapter.title?.takeIf { it.isNotBlank() }
    return if (titulo == null) numero else "$numero — $titulo"
}

private fun etiquetaDeEstado(chapter: ChapterUi): String = when (chapter.state) {
    JobState.PENDING -> "Pendiente"
    JobState.RUNNING -> "Convirtiendo ${chapter.progress} %"
    JobState.DONE -> "Hecho"
    JobState.FAILED -> "Falló"
    JobState.EVICTED -> "Liberado"
}

/** MIME types con los que los proveedores SAF declaran EPUB o PDF. */
private val ARCHIVO_MIME_TYPES = arrayOf(
    "application/epub+zip",
    "application/pdf",
    "application/octet-stream",
    "application/zip",
)
