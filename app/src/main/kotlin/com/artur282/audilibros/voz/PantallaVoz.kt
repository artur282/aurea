package com.artur282.audilibros.voz

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.artur282.audilibros.AudilibrosApp
import com.artur282.audilibros.R
import com.artur282.audilibros.ui.kit.BarraProgreso
import com.artur282.audilibros.ui.kit.BotonContorno
import com.artur282.audilibros.ui.kit.BotonPrimario
import com.artur282.audilibros.ui.kit.BotonTonal
import com.artur282.audilibros.ui.kit.TarjetaSeccion
import com.artur282.audilibros.ui.theme.coloresAudilibros

/**
 * Pantalla de prueba de voz (fase 2) con el lenguaje visual del kit: estado del
 * motor, controles de lectura e importación SAF y el párrafo fijo del Quijote.
 *
 * El estado vive en [VozViewModel]; aquí sólo se pinta y se lanzan las acciones.
 * La resolución de la voz aplica la misma precedencia que la conversión: voz por
 * defecto de Ajustes y, si no, la primera instalada.
 */
@Composable
fun PantallaVoz(
    viewModel: VozViewModel = viewModel(
        factory = VozViewModel.factory(
            LocalContext.current.applicationContext as AudilibrosApp,
        ),
    ),
) {
    val estado by viewModel.estado.collectAsState()
    val importLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocumentTree(),
    ) { treeUri ->
        if (treeUri != null) viewModel.importarVoz(treeUri)
    }

    val lectura = estado as? UiState.Leyendo
    val puedeLeer = estado is UiState.Listo || estado is UiState.Terminado
    val puedeImportar = estado !is UiState.Importando && lectura == null

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        TarjetaSeccion {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Surface(shape = CircleShape, color = colorDeContenedor(estado)) {
                    Icon(
                        painter = painterResource(iconoDe(estado)),
                        contentDescription = null,
                        tint = colorDeIcono(estado),
                        modifier = Modifier
                            .padding(10.dp)
                            .size(24.dp),
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "LECTURA DE PRUEBA",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary,
                    )
                    Text(
                        text = textoDeEstado(estado),
                        style = MaterialTheme.typography.titleSmall,
                    )
                }
            }
            lectura?.let { enCurso ->
                BarraProgreso(
                    progreso = enCurso.frase / enCurso.total.toFloat(),
                    modifier = Modifier.padding(top = 10.dp),
                )
            }
            Text(
                text = "${viewModel.totalFrases} frases normalizadas y segmentadas " +
                    "con :core.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 8.dp),
            )
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.padding(top = 10.dp),
            ) {
                BotonPrimario(
                    texto = "Leer",
                    onClick = viewModel::leer,
                    icono = painterResource(R.drawable.ic_play_arrow_fill1),
                    habilitado = puedeLeer,
                )
                BotonContorno(
                    texto = "Parar",
                    onClick = viewModel::parar,
                    icono = painterResource(R.drawable.ic_pause_fill1),
                    habilitado = lectura != null,
                )
            }
            BotonTonal(
                texto = "Importar voz",
                onClick = { importLauncher.launch(null) },
                icono = painterResource(R.drawable.ic_upload_file),
                habilitado = puedeImportar,
                modifier = Modifier.padding(top = 8.dp),
            )
        }
        TarjetaSeccion {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_format_quote),
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.secondary,
                    modifier = Modifier.size(18.dp),
                )
                Text(
                    text = "Párrafo de prueba",
                    style = MaterialTheme.typography.titleSmall,
                )
            }
            Text(
                text = viewModel.parrafo,
                style = MaterialTheme.typography.bodyLarge,
                modifier = Modifier.padding(top = 8.dp),
            )
        }
    }
}

private fun iconoDe(estado: UiState): Int = when (estado) {
    UiState.SinVoz -> R.drawable.ic_warning
    is UiState.Importando -> R.drawable.ic_upload_file
    UiState.CreandoMotor -> R.drawable.ic_progress_activity
    is UiState.Listo -> R.drawable.ic_record_voice_over
    is UiState.Leyendo -> R.drawable.ic_graphic_eq
    is UiState.Terminado -> R.drawable.ic_check_circle
    is UiState.Error -> R.drawable.ic_warning
}

@Composable
private fun colorDeContenedor(estado: UiState): Color = when (estado) {
    UiState.SinVoz, is UiState.Error -> MaterialTheme.colorScheme.errorContainer
    is UiState.Terminado -> MaterialTheme.colorScheme.surfaceContainerHigh
    else -> MaterialTheme.colorScheme.primaryContainer
}

@Composable
private fun colorDeIcono(estado: UiState): Color = when (estado) {
    UiState.SinVoz, is UiState.Error -> MaterialTheme.colorScheme.onErrorContainer
    is UiState.Terminado -> MaterialTheme.coloresAudilibros.exito
    else -> MaterialTheme.colorScheme.onPrimaryContainer
}

private fun textoDeEstado(estado: UiState): String = when (estado) {
    UiState.SinVoz ->
        "Sin voz: importa una carpeta con el .onnx, tokens.txt y espeak-ng-data/."
    is UiState.Importando -> {
        val progreso = estado.progreso
        "Importando voz… ${progreso.copiedFiles}/${progreso.totalFiles} ficheros " +
            "(${progreso.copiedBytes.toMiB()} de ${progreso.totalBytes.toMiB()} MiB)"
    }
    UiState.CreandoMotor -> "Creando motor (~21 s en emulador)…"
    is UiState.Listo -> "Voz lista: ${estado.nombreVoz}"
    is UiState.Leyendo -> "Leyendo frase ${estado.frase}/${estado.total}…"
    is UiState.Terminado ->
        "Terminado: ${estado.frases} frases, ${estado.audioMs / 1000} s de audio, " +
            "hueco máximo ${estado.maxGapMs} ms, underruns ${estado.underruns}."
    is UiState.Error -> "Error: ${estado.mensaje}"
}

private fun Long.toMiB(): String = "%.1f".format(this / (1024.0 * 1024.0))
