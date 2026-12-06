package com.artur282.aurea.diagnostico

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.artur282.aurea.R
import com.artur282.aurea.core.metrics.ConversionMetric
import com.artur282.aurea.ui.kit.BadgeEstado
import com.artur282.aurea.ui.kit.BotonContorno
import com.artur282.aurea.ui.kit.BotonPrimario
import com.artur282.aurea.ui.kit.CabeceraSeccion
import com.artur282.aurea.ui.kit.EstadoVacio
import com.artur282.aurea.ui.kit.TarjetaSeccion
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Tag de la lista para los tests instrumentados. */
const val TAG_DIAGNOSTICO = "diagnostico"

/** MIME del selector SAF al exportar el informe. */
private const val MIME_MARKDOWN = "text/markdown"

private val FORMATO_NOMBRE_EXPORTACION: DateTimeFormatter = DateTimeFormatter.ofPattern("yyyyMMdd-HHmm")

/**
 * Pantalla de diagnóstico de conversión: agregados (RTF medio, mejor/peor,
 * total de audio y de pared), lista por capítulo con memoria pico y voz, y
 * **Exportar Markdown** vía SAF (`ACTION_CREATE_DOCUMENT`).
 *
 * El estado vive en [DiagnosticoViewModel]; aquí sólo se cablean el launcher
 * del documento y la escritura del `.md` elegido. Nada se sube a la red.
 */
@Composable
fun PantallaDiagnostico(
    viewModel: DiagnosticoViewModel,
    modifier: Modifier = Modifier,
) {
    val state by viewModel.uiState.collectAsState()
    val context = LocalContext.current
    val alcance = rememberCoroutineScope()
    var mensajeExportacion by remember { mutableStateOf<String?>(null) }
    val exportar = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument(MIME_MARKDOWN),
    ) { uri ->
        val destino = uri ?: return@rememberLauncherForActivityResult
        val markdown = viewModel.markdown()
        alcance.launch {
            val exito = withContext(Dispatchers.IO) {
                runCatching {
                    context.contentResolver.openOutputStream(destino)?.use { salida ->
                        salida.write(markdown.toByteArray(Charsets.UTF_8))
                    } ?: error("El destino elegido no tiene salida")
                }.isSuccess
            }
            mensajeExportacion = if (exito) {
                "Markdown exportado al destino elegido"
            } else {
                "No se pudo exportar el Markdown"
            }
        }
    }
    ContenidoDiagnostico(
        state = state,
        mensajeExportacion = mensajeExportacion,
        onExportar = {
            mensajeExportacion = null
            exportar.launch(
                "aurea-diagnostico-${LocalDateTime.now().format(FORMATO_NOMBRE_EXPORTACION)}.md",
            )
        },
        onRefrescar = {
            mensajeExportacion = null
            viewModel.onRefrescar()
        },
        modifier = modifier,
    )
}

/** Parte presentacional: estado inmutable y callbacks, sin ViewModel. */
@Composable
internal fun ContenidoDiagnostico(
    state: DiagnosticoUiState,
    mensajeExportacion: String?,
    onExportar: () -> Unit,
    onRefrescar: () -> Unit,
    modifier: Modifier = Modifier,
) {
    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .testTag(TAG_DIAGNOSTICO),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item(key = "acciones") {
            TarjetaSeccion {
                CabeceraSeccion(titulo = "Métricas locales", contador = state.metricas.size)
                Text(
                    text = "Tiempo de pared, RTF, memoria pico y voz de cada capítulo convertido. " +
                        "Nada sale de este dispositivo.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 8.dp),
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 12.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    BotonPrimario(
                        texto = "Exportar Markdown",
                        onClick = onExportar,
                        modifier = Modifier.weight(1f),
                        icono = painterResource(R.drawable.ic_markdown),
                        habilitado = state.metricas.isNotEmpty(),
                    )
                    BotonContorno(texto = "Actualizar", onClick = onRefrescar)
                }
                mensajeExportacion?.let { mensaje ->
                    Text(
                        text = mensaje,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(top = 10.dp),
                    )
                }
            }
        }
        state.error?.let { error ->
            item(key = "error") {
                Text(
                    text = "Error: $error",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                )
            }
        }
        when {
            state.cargando && state.metricas.isEmpty() -> item(key = "cargando") {
                Text(
                    text = "Leyendo métricas…",
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
            state.metricas.isEmpty() -> item(key = "vacio") {
                EstadoVacio(
                    icono = painterResource(R.drawable.ic_speed),
                    titulo = "Sin métricas todavía",
                    texto = "Convierte un capítulo y aquí aparecerán su RTF, su memoria pico y la voz usada.",
                )
            }
            else -> {
                item(key = "agregados") { TarjetaAgregados(state) }
                item(key = "cabecera-capitulos") {
                    CabeceraSeccion(
                        titulo = "Por capítulo",
                        contador = state.metricas.size,
                    )
                }
                items(
                    items = state.metricas,
                    key = { "${it.bookId}:${it.chapterIndex}:${it.timestampMs}" },
                ) { metrica ->
                    TarjetaMetrica(metrica)
                }
            }
        }
    }
}

@Composable
private fun TarjetaAgregados(state: DiagnosticoUiState) {
    TarjetaSeccion {
        CabeceraSeccion(titulo = "Agregados")
        Column(
            modifier = Modifier.padding(top = 10.dp),
            verticalArrangement = Arrangement.spacedBy(7.dp),
        ) {
            FilaDeDato("Velocidad media (RTF)", rtfLegible(state.resumen.meanRtf))
            FilaDeDato("Más rápida (RTF)", rtfLegible(state.resumen.minRtf))
            FilaDeDato("Más lenta (RTF)", rtfLegible(state.resumen.maxRtf))
            FilaDeDato("Audio total", duracionDeConversion(state.resumen.totalAudioMs))
            FilaDeDato("Pared total", duracionDeConversion(state.resumen.totalWallMs))
            FilaDeDato("Memoria Java (pico)", memoriaDeBytes(state.heapPicoBytes))
            FilaDeDato(
                "Memoria nativa (pico)",
                state.nativoPicoBytes?.let(::memoriaDeBytes) ?: SIN_DATO,
            )
        }
    }
}

@Composable
private fun FilaDeDato(etiqueta: String, valor: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = etiqueta,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(1f),
        )
        Text(
            text = valor,
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.Medium,
        )
    }
}

@Composable
private fun TarjetaMetrica(metrica: ConversionMetric) {
    TarjetaSeccion {
        Row(verticalAlignment = Alignment.Top) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Capítulo ${metrica.chapterIndex + 1}",
                    style = MaterialTheme.typography.titleSmall,
                )
                Text(
                    text = metrica.bookId,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            BadgeEstado(
                texto = "RTF ${rtfLegible(metrica.rtf)}",
                color = MaterialTheme.colorScheme.primary,
            )
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            DatoCompacto("Pared", duracionDeConversion(metrica.wallMs), Modifier.weight(1f))
            DatoCompacto("Audio", duracionDeConversion(metrica.audioMs), Modifier.weight(1f))
            DatoCompacto("Heap pico", memoriaDeBytes(metrica.heapPeakBytes), Modifier.weight(1f))
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            DatoCompacto("Nativo pico", memoriaDeBytes(metrica.nativePeakBytes), Modifier.weight(1f))
            DatoCompacto("Voz", metrica.voice, Modifier.weight(1f))
        }
        Text(
            text = fechaHoraLegible(metrica.timestampMs),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(top = 10.dp),
        )
    }
}

@Composable
private fun DatoCompacto(
    etiqueta: String,
    valor: String,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier) {
        Text(
            text = etiqueta,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
        )
        Text(
            text = valor,
            style = MaterialTheme.typography.bodySmall,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}
