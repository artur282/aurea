package com.artur282.aurea.almacenamiento

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.artur282.aurea.R
import com.artur282.aurea.data.settings.AjustesDeCache
import com.artur282.aurea.ui.kit.BarraProgreso
import com.artur282.aurea.ui.kit.BotonContorno
import com.artur282.aurea.ui.kit.BotonPrimario
import com.artur282.aurea.ui.kit.CabeceraSeccion
import com.artur282.aurea.ui.kit.ChipFiltro
import com.artur282.aurea.ui.kit.TarjetaSeccion
import com.artur282.aurea.ui.theme.AureaTheme
import com.artur282.aurea.voz.formatVoiceSize

/**
 * Pantalla de almacenamiento: cuota de la caché (4 GB), uso real de disco con
 * desglose, liberación de lo escuchado y lista de libros anclables.
 *
 * El desalojo nunca toca el libro que suena (lo protege el ViewModel) ni los
 * capítulos anclados, marcados o sin escuchar (lo decide el SQL de candidatos).
 */
@Composable
fun PantallaAlmacenamiento(
    viewModel: AlmacenamientoViewModel,
    modifier: Modifier = Modifier,
) {
    val state by viewModel.uiState.collectAsState()
    ContenidoAlmacenamiento(
        state = state,
        onLimite = viewModel::onLimite,
        onAnclar = viewModel::onAnclar,
        onLiberarEscuchados = viewModel::onLiberarEscuchados,
        onAjustarAlLimite = viewModel::onAjustarAlLimite,
        onDescartarError = viewModel::onErrorVisto,
        modifier = modifier,
    )
}

/** Parte presentacional: estado inmutable y callbacks, sin ViewModel. */
@Composable
internal fun ContenidoAlmacenamiento(
    state: AlmacenamientoUiState,
    onLimite: (Long) -> Unit,
    onAnclar: (String, Boolean) -> Unit,
    onLiberarEscuchados: () -> Unit,
    onAjustarAlLimite: () -> Unit,
    onDescartarError: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        state.error?.let { error ->
            AvisoError(error = error, onDescartar = onDescartarError)
        }
        SeccionUso(state = state)
        SeccionCache(
            state = state,
            onLiberarEscuchados = onLiberarEscuchados,
            onAjustarAlLimite = onAjustarAlLimite,
        )
        SeccionLimite(limiteBytes = state.limiteBytes, onLimite = onLimite)
        SeccionAnclables(libros = state.libros, onAnclar = onAnclar)
    }
}

@Composable
private fun SeccionUso(state: AlmacenamientoUiState) {
    TarjetaSeccion {
        CabeceraSeccion(
            titulo = "Uso de espacio",
            trailing = {
                Text(
                    text = "${formatVoiceSize(state.totalBytes)} ocupados",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary,
                )
            },
        )
        Text(
            text = "Caché de audio: ${formatVoiceSize(state.usage.audioBytes)} de " +
                "${estadoDeCuota(state.limiteBytes)}",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(top = 8.dp),
        )
        BarraProgreso(
            progreso = cuotaUsada(state.usage.audioBytes, state.limiteBytes),
            color = MaterialTheme.colorScheme.secondary,
            modifier = Modifier.padding(top = 6.dp),
        )
        BarraDeUso(
            state = state,
            modifier = Modifier.padding(top = 12.dp),
        )
        Column(
            verticalArrangement = Arrangement.spacedBy(4.dp),
            modifier = Modifier.padding(top = 10.dp),
        ) {
            LeyendaDeUso(
                color = MaterialTheme.colorScheme.error,
                etiqueta = "Caché de audio",
                bytes = state.usage.audioBytes,
            )
            LeyendaDeUso(
                color = MaterialTheme.colorScheme.secondary,
                etiqueta = "Libros",
                bytes = state.usage.librosBytes,
            )
            LeyendaDeUso(
                color = MaterialTheme.colorScheme.tertiary,
                etiqueta = "Voces",
                bytes = state.vocesBytes,
            )
            if (state.usage.stagedBytes > 0) {
                Text(
                    text = "Texto preparado: ${formatVoiceSize(state.usage.stagedBytes)}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

/**
 * Barra segmentada proporcional al total. Si no hay nada medido pinta sólo el
 * fondo; cada segmento es un peso del total, no un porcentaje redondeado.
 */
@Composable
private fun BarraDeUso(state: AlmacenamientoUiState, modifier: Modifier = Modifier) {
    val total = state.totalBytes
    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(12.dp)
            .clip(RoundedCornerShape(50))
            .background(MaterialTheme.colorScheme.surfaceContainerHighest),
    ) {
        if (total <= 0) return@Row
        Segmento(
            peso = state.usage.audioBytes,
            total = total,
            color = MaterialTheme.colorScheme.error,
        )
        Segmento(
            peso = state.usage.librosBytes + state.usage.stagedBytes,
            total = total,
            color = MaterialTheme.colorScheme.secondary,
        )
        Segmento(
            peso = state.vocesBytes,
            total = total,
            color = MaterialTheme.colorScheme.tertiary,
        )
    }
}

@Composable
private fun RowScope.Segmento(peso: Long, total: Long, color: Color) {
    if (peso <= 0) return
    Box(
        modifier = Modifier
            .weight(peso.toFloat())
            .fillMaxHeight()
            .background(color),
    )
}

@Composable
private fun LeyendaDeUso(color: Color, etiqueta: String, bytes: Long) {
    Row(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(10.dp)
                .clip(CircleShape)
                .background(color),
        )
        Text(
            text = "$etiqueta (${formatVoiceSize(bytes)})",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun SeccionCache(
    state: AlmacenamientoUiState,
    onLiberarEscuchados: () -> Unit,
    onAjustarAlLimite: () -> Unit,
) {
    var confirmacion by remember { mutableStateOf<AccionDeCache?>(null) }
    TarjetaSeccion {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Icon(
                painter = painterResource(R.drawable.ic_delete_sweep),
                contentDescription = null,
                tint = MaterialTheme.colorScheme.secondary,
                modifier = Modifier.size(20.dp),
            )
            Text(
                text = "Caché de audio",
                style = MaterialTheme.typography.titleMedium,
            )
        }
        Text(
            text = "Audio ya escuchado que puede liberarse y reconvertirse después. " +
                "Nunca se libera lo que está sonando, los libros anclados ni los " +
                "capítulos con marcador.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(top = 6.dp),
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            BotonPrimario(
                texto = "Liberar escuchados",
                onClick = { confirmacion = AccionDeCache.LIBERAR },
                icono = painterResource(R.drawable.ic_delete_sweep),
                habilitado = !state.ocupado && state.usage.audioBytes > 0,
            )
            if (state.superaLimite) {
                BotonContorno(
                    texto = "Ajustar al límite",
                    onClick = { confirmacion = AccionDeCache.AJUSTAR },
                    habilitado = !state.ocupado,
                )
            }
        }
        state.reporte?.let { reporte ->
            Text(
                text = if (reporte.vacio) {
                    "No había audio escuchado que liberar."
                } else {
                    "Se liberaron ${formatVoiceSize(reporte.freedBytes)} en " +
                        "${reporte.chapters} capítulo(s)."
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.tertiary,
                modifier = Modifier.padding(top = 8.dp),
            )
        }
    }
    confirmacion?.let { accion ->
        AlertDialog(
            onDismissRequest = { confirmacion = null },
            title = {
                Text(
                    if (accion == AccionDeCache.LIBERAR) {
                        "¿Liberar el audio escuchado?"
                    } else {
                        "¿Ajustar la caché al límite?"
                    },
                )
            },
            text = {
                Text(
                    if (accion == AccionDeCache.LIBERAR) {
                        "Se borrará el audio ya escuchado. Podrás reconvertirlo después."
                    } else {
                        "Se liberará audio escuchado hasta entrar en el límite configurado."
                    },
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        confirmacion = null
                        if (accion == AccionDeCache.LIBERAR) {
                            onLiberarEscuchados()
                        } else {
                            onAjustarAlLimite()
                        }
                    },
                ) { Text("Continuar") }
            },
            dismissButton = {
                TextButton(onClick = { confirmacion = null }) { Text("Cancelar") }
            },
        )
    }
}

private enum class AccionDeCache { LIBERAR, AJUSTAR }

@Composable
private fun SeccionLimite(limiteBytes: Long, onLimite: (Long) -> Unit) {
    TarjetaSeccion {
        Text(
            text = "Límite de la caché",
            style = MaterialTheme.typography.titleMedium,
        )
        Text(
            text = "Cuota máxima para el audio convertido. Al superarla, se libera " +
                "primero el audio escuchado hace más tiempo.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(top = 6.dp),
        )
        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.padding(top = 10.dp),
        ) {
            AjustesDeCache.LIMITES_GB.forEach { limite ->
                ChipFiltro(
                    texto = "${limite / AjustesDeCache.GIB} GB",
                    seleccionado = limite == limiteBytes,
                    onClick = { onLimite(limite) },
                )
            }
        }
    }
}

@Composable
private fun SeccionAnclables(
    libros: List<LibroAnclable>,
    onAnclar: (String, Boolean) -> Unit,
) {
    TarjetaSeccion {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Icon(
                painter = painterResource(R.drawable.ic_push_pin),
                contentDescription = null,
                tint = MaterialTheme.colorScheme.secondary,
                modifier = Modifier.size(20.dp),
            )
            Text(
                text = "Libros anclados",
                style = MaterialTheme.typography.titleMedium,
            )
        }
        Text(
            text = "Un libro anclado conserva su audio aunque se pase del límite.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(top = 6.dp),
        )
        if (libros.isEmpty()) {
            Text(
                text = "No hay libros en la biblioteca.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 10.dp),
            )
            return@TarjetaSeccion
        }
        libros.forEach { libro ->
            FilaAnclable(libro = libro, onAnclar = onAnclar)
        }
    }
}

@Composable
private fun FilaAnclable(libro: LibroAnclable, onAnclar: (String, Boolean) -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = libro.title,
                style = MaterialTheme.typography.bodyLarge,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = libro.author ?: "Autor desconocido",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Switch(
            checked = libro.pinned,
            onCheckedChange = { anclado -> onAnclar(libro.id, anclado) },
        )
    }
}

@Composable
private fun AvisoError(error: String, onDescartar: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.errorContainer, RoundedCornerShape(12.dp))
            .padding(12.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = error,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onErrorContainer,
            modifier = Modifier.weight(1f),
        )
        TextButton(onClick = onDescartar) { Text("Cerrar") }
    }
}

private fun cuotaUsada(audioBytes: Long, limiteBytes: Long): Float =
    if (limiteBytes <= 0) 0f else (audioBytes.toFloat() / limiteBytes).coerceIn(0f, 1f)

private fun estadoDeCuota(limiteBytes: Long): String =
    "${limiteBytes / AjustesDeCache.GIB} GB"

@Preview(showBackground = true)
@Composable
private fun PreviewAlmacenamiento() {
    AureaTheme {
        ContenidoAlmacenamiento(
            state = AlmacenamientoUiState(
                cargando = false,
                usage = StorageUsage(
                    audioBytes = 450L * 1024 * 1024,
                    librosBytes = 2_400L * 1024 * 1024,
                    stagedBytes = 12L * 1024 * 1024,
                ),
                vocesBytes = 1_200L * 1024 * 1024,
                limiteBytes = 2 * AjustesDeCache.GIB,
                libros = listOf(
                    LibroAnclable("1", "Ficciones", "Jorge Luis Borges", pinned = true),
                    LibroAnclable("2", "El Aleph", "Jorge Luis Borges", pinned = false),
                ),
                reporte = EvictionReport(chapters = 3, freedBytes = 450L * 1024 * 1024),
            ),
            onLimite = {},
            onAnclar = { _, _ -> },
            onLiberarEscuchados = {},
            onAjustarAlLimite = {},
            onDescartarError = {},
        )
    }
}
