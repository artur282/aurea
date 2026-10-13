package com.artur282.audilibros.conversion

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.artur282.audilibros.R
import com.artur282.audilibros.data.BookQueueSummary
import com.artur282.audilibros.data.JobState
import com.artur282.audilibros.data.QueueRow
import com.artur282.audilibros.ui.kit.BadgeEstado
import com.artur282.audilibros.ui.kit.BarraProgreso
import com.artur282.audilibros.ui.kit.BotonPrimario
import com.artur282.audilibros.ui.kit.BotonTonal
import com.artur282.audilibros.ui.kit.CabeceraSeccion
import com.artur282.audilibros.ui.kit.EstadoVacio
import com.artur282.audilibros.ui.kit.PortadaLibro
import com.artur282.audilibros.ui.kit.TarjetaSeccion
import com.artur282.audilibros.ui.theme.AudilibrosTheme
import com.artur282.audilibros.ui.theme.coloresAudilibros

/** Tag de la lista para los tests instrumentados. */
const val TAG_COLA_GLOBAL = "lista-cola-global"

/**
 * Cola de conversión global según la lámina `voces_y_cola_de_conversi_n`:
 * límite diario de síntesis, trabajos activos (progreso, capítulo y estado) y
 * resumen por libro con pausar/reanudar/reintentar y «Vaciar completados».
 *
 * La cola convierte un capítulo a la vez entre todos los libros; esta pantalla
 * es la vista global de ese trabajo. Los libros terminados se pueden apartar de
 * la lista sin borrar audio ni trabajos.
 */
@Composable
fun PantallaColaGlobal(viewModel: ColaGlobalViewModel) {
    val state by viewModel.uiState.collectAsState()
    ContenidoColaGlobal(
        state = state,
        onCancelar = viewModel::onCancelar,
        onReanudar = viewModel::onReanudar,
        onReintentar = viewModel::onReintentar,
        onVaciarCompletados = viewModel::onVaciarCompletados,
    )
}

/** Parte presentacional: recibe estado inmutable y callbacks, sin ViewModel. */
@Composable
internal fun ContenidoColaGlobal(
    state: ColaGlobalUiState,
    onCancelar: (String) -> Unit,
    onReanudar: (String) -> Unit,
    onReintentar: (String) -> Unit,
    onVaciarCompletados: () -> Unit,
    modifier: Modifier = Modifier,
) {
    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .testTag(TAG_COLA_GLOBAL),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item(key = "cabecera") { CabeceraCola(state, onVaciarCompletados) }
        item(key = "limite") { TarjetaLimiteSintesis() }
        state.error?.let { mensaje ->
            item(key = "error") {
                Text(
                    text = "Error: $mensaje",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                )
            }
        }
        if (state.colaActiva.isEmpty()) {
            item(key = "cola-vacia") {
                EstadoVacio(
                    icono = painterResource(R.drawable.ic_hourglass_top),
                    titulo = "Sin conversiones en curso",
                    texto = "No hay conversiones en curso. Encola libros desde la Biblioteca.",
                )
            }
        } else {
            items(state.colaActiva, key = { "${it.bookId}-${it.chapterIndex}" }) { fila ->
                FilaColaActiva(fila)
            }
        }
        if (state.librosVisibles.isNotEmpty()) {
            item(key = "titulo-libros") {
                CabeceraSeccion(
                    titulo = "Por libro",
                    contador = state.librosVisibles.size,
                    modifier = Modifier.padding(top = 4.dp),
                )
            }
            items(state.librosVisibles, key = { it.bookId }) { libro ->
                TarjetaLibroEnCola(
                    libro = libro,
                    pausado = libro.bookId in state.pausados,
                    onCancelar = { onCancelar(libro.bookId) },
                    onReanudar = { onReanudar(libro.bookId) },
                    onReintentar = { onReintentar(libro.bookId) },
                )
            }
        }
    }
}

@Composable
private fun CabeceraCola(state: ColaGlobalUiState, onVaciarCompletados: () -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = "Cola activa (${state.colaActiva.size})",
            style = MaterialTheme.typography.titleLarge,
            modifier = Modifier.weight(1f),
        )
        if (state.hayCompletados) {
            TextButton(onClick = onVaciarCompletados) { Text("Vaciar completados") }
        }
    }
}

/**
 * Aviso del límite de `mediaProcessing`: 6 h de síntesis en primer plano por
 * cada 24 h. La cuota de uso no se registra en v1 (eso es telemetría de v2).
 */
@Composable
private fun TarjetaLimiteSintesis() {
    TarjetaSeccion {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Surface(shape = CircleShape, color = MaterialTheme.colorScheme.primaryContainer) {
                Icon(
                    painter = painterResource(R.drawable.ic_schedule),
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onPrimaryContainer,
                    modifier = Modifier
                        .padding(10.dp)
                        .size(22.dp),
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "CONVERSIÓN EN SEGUNDO PLANO",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary,
                )
                Text(
                    text = "6 h de cada 24 h",
                    style = MaterialTheme.typography.titleMedium,
                )
            }
        }
        Text(
            text = "Android limita la síntesis en primer plano a 6 h por cada 24 h. " +
                "Si se agota o cierras la app, la cola se pausa y puedes reanudarla " +
                "donde quedó.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(top = 8.dp),
        )
    }
}

@Composable
private fun FilaColaActiva(fila: QueueRow) {
    TarjetaSeccion {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            PortadaLibro(
                coverPath = null,
                titulo = fila.bookTitle,
                modifier = Modifier.size(44.dp),
                recorte = 8,
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = fila.bookTitle,
                    style = MaterialTheme.typography.titleSmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = capituloDe(fila),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            BadgeEstado(
                texto = estadoDeFila(fila),
                color = if (fila.state == JobState.RUNNING) {
                    MaterialTheme.coloresAudilibros.info
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                },
            )
        }
        if (fila.state == JobState.RUNNING) {
            BarraProgreso(
                progreso = fila.progress / 100f,
                modifier = Modifier.padding(top = 10.dp),
            )
        }
    }
}

@Composable
private fun TarjetaLibroEnCola(
    libro: BookQueueSummary,
    pausado: Boolean,
    onCancelar: () -> Unit,
    onReanudar: () -> Unit,
    onReintentar: () -> Unit,
) {
    TarjetaSeccion {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = libro.bookTitle,
                style = MaterialTheme.typography.titleMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            Text(
                text = "${libro.porcentaje} %",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.primary,
            )
        }
        Text(
            text = "Convertidos ${libro.done} de ${libro.total} · ${resumenDe(libro)}",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(top = 2.dp),
        )
        BarraProgreso(
            progreso = libro.porcentaje / 100f,
            modifier = Modifier.padding(top = 8.dp),
        )
        when (val accion = accionDe(libro, pausado)) {
            null -> Unit
            AccionCola.Pausar -> BotonTonal(
                texto = "Pausar",
                onClick = onCancelar,
                icono = painterResource(R.drawable.ic_pause_fill1),
                modifier = Modifier.padding(top = 10.dp),
            )
            AccionCola.Reanudar -> BotonPrimario(
                texto = "Reanudar",
                onClick = onReanudar,
                icono = painterResource(R.drawable.ic_play_arrow_fill1),
                modifier = Modifier.padding(top = 10.dp),
            )
            AccionCola.Reintentar -> BotonPrimario(
                texto = "Reintentar",
                onClick = onReintentar,
                icono = painterResource(R.drawable.ic_refresh),
                modifier = Modifier.padding(top = 10.dp),
            )
        }
    }
}

/** Acción disponible para un libro, si le queda algo por hacer. */
private enum class AccionCola { Pausar, Reanudar, Reintentar }

private fun accionDe(libro: BookQueueSummary, pausado: Boolean): AccionCola? = when {
    libro.failed > 0 || libro.evicted > 0 -> AccionCola.Reintentar
    pausado && libro.activos > 0 -> AccionCola.Reanudar
    libro.activos > 0 -> AccionCola.Pausar
    else -> null
}

private fun capituloDe(fila: QueueRow): String {
    val numero = "Cap. ${fila.chapterIndex + 1}"
    val titulo = fila.chapterTitle?.takeIf { it.isNotBlank() }
    return if (titulo == null) numero else "$numero — $titulo"
}

private fun estadoDeFila(fila: QueueRow): String = when (fila.state) {
    JobState.RUNNING -> "Convirtiendo ${fila.progress} %"
    else -> "Pendiente"
}

private fun resumenDe(libro: BookQueueSummary): String {
    val partes = buildList {
        if (libro.running > 0) add(contar(libro.running, "en curso"))
        if (libro.pending > 0) add(contar(libro.pending, "pendiente", "pendientes"))
        if (libro.done > 0) add(contar(libro.done, "hecho", "hechos"))
        if (libro.failed > 0) add(contar(libro.failed, "fallido", "fallidos"))
        if (libro.evicted > 0) add(contar(libro.evicted, "liberado", "liberados"))
    }
    return partes.joinToString(" · ")
}

private fun contar(cantidad: Int, singular: String, plural: String = singular): String =
    "$cantidad ${if (cantidad == 1) singular else plural}"

@Preview(showBackground = true)
@Composable
private fun PreviewColaGlobalConTrabajo() {
    AudilibrosTheme {
        ContenidoColaGlobal(
            state = ColaGlobalUiState(
                cola = listOf(
                    QueueRow("1", "Rayuela", 0, "Capítulo primero", JobState.RUNNING, progress = 64),
                    QueueRow("2", "Dune", 1, "Arrakis", JobState.PENDING, progress = 0),
                ),
                libros = listOf(
                    BookQueueSummary("1", "Rayuela", pending = 2, running = 1, done = 3, failed = 0, evicted = 0),
                    BookQueueSummary("2", "Dune", pending = 1, running = 0, done = 5, failed = 1, evicted = 0),
                ),
            ),
            onCancelar = {},
            onReanudar = {},
            onReintentar = {},
            onVaciarCompletados = {},
        )
    }
}

@Preview(showBackground = true)
@Composable
private fun PreviewColaGlobalVacia() {
    AudilibrosTheme {
        ContenidoColaGlobal(
            state = ColaGlobalUiState(),
            onCancelar = {},
            onReanudar = {},
            onReintentar = {},
            onVaciarCompletados = {},
        )
    }
}
