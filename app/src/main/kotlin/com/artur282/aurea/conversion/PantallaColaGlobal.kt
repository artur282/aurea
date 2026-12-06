package com.artur282.aurea.conversion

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
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.artur282.aurea.R
import com.artur282.aurea.data.BookQueueSummary
import com.artur282.aurea.data.JobState
import com.artur282.aurea.data.QueueRow
import com.artur282.aurea.ui.kit.BadgeEstado
import com.artur282.aurea.ui.kit.BarraProgreso
import com.artur282.aurea.ui.kit.BotonContorno
import com.artur282.aurea.ui.kit.BotonPrimario
import com.artur282.aurea.ui.kit.BotonTonal
import com.artur282.aurea.ui.kit.CabeceraSeccion
import com.artur282.aurea.ui.kit.EstadoVacio
import com.artur282.aurea.ui.kit.FileteTinta
import com.artur282.aurea.ui.kit.PortadaLibro
import com.artur282.aurea.ui.kit.TarjetaSeccion
import com.artur282.aurea.ui.theme.AureaTheme
import com.artur282.aurea.ui.theme.EstiloItalica
import com.artur282.aurea.ui.theme.EstiloSello
import com.artur282.aurea.ui.theme.coloresAurea

/** Tag de la lista para los tests instrumentados. */
const val TAG_COLA_GLOBAL = "lista-cola-global"

/**
 * Gestor de la cola de conversión global según la dirección Papel: resumen
 * (libro activo, progreso y contadores), una tarjeta por libro con su portada,
 * autor, capítulos y estado, y las acciones pausar/reanudar/reintentar.
 *
 * La cola convierte un capítulo a la vez entre todos los libros; esta pantalla
 * es la vista global de ese trabajo. «Vaciar completados» aparta los libros
 * terminados sin borrar audio ni trabajos.
 *
 * @param onIrABiblioteca navegación del estado vacío; el shell la conecta al
 *   integrar la pestaña de conversión.
 */
@Composable
fun PantallaColaGlobal(
    viewModel: ColaGlobalViewModel,
    onIrABiblioteca: () -> Unit = {},
) {
    val state by viewModel.uiState.collectAsState()
    ContenidoColaGlobal(
        state = state,
        onCancelar = viewModel::onCancelar,
        onReanudar = viewModel::onReanudar,
        onReintentar = viewModel::onReintentar,
        onVaciarCompletados = viewModel::onVaciarCompletados,
        onPausarTodo = viewModel::onPausarTodo,
        onReanudarTodo = viewModel::onReanudarTodo,
        onIrABiblioteca = onIrABiblioteca,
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
    onPausarTodo: () -> Unit = {},
    onReanudarTodo: () -> Unit = {},
    onIrABiblioteca: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    var confirmandoVaciar by remember { mutableStateOf(false) }
    val resumen = state.resumen
    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .testTag(TAG_COLA_GLOBAL),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item(key = "cabecera") {
            CabeceraCola(
                state = state,
                onVaciarCompletados = { confirmandoVaciar = true },
                onPausarTodo = onPausarTodo,
                onReanudarTodo = onReanudarTodo,
            )
        }
        state.error?.let { mensaje ->
            item(key = "error") {
                Text(
                    text = "Error: $mensaje",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                )
            }
        }
        if (!state.vacia) {
            item(key = "resumen") { TarjetaResumen(resumen) }
        }
        if (!state.hayTrabajoPendiente) {
            item(key = "sin-trabajo") { EstadoSinConversiones(onIrABiblioteca) }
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
                    ficha = state.fichas[libro.bookId],
                    capitulo = capituloEnCola(state.cola, libro.bookId),
                    pausado = libro.bookId in state.pausados,
                    onCancelar = { onCancelar(libro.bookId) },
                    onReanudar = { onReanudar(libro.bookId) },
                    onReintentar = { onReintentar(libro.bookId) },
                )
            }
        }
        if (state.hayTrabajoPendiente) {
            item(key = "limite") { TarjetaLimiteSintesis() }
        }
    }
    if (confirmandoVaciar) {
        AlertDialog(
            onDismissRequest = { confirmandoVaciar = false },
            title = { Text("¿Vaciar completados?") },
            text = {
                Text(
                    "Se ocultan de la cola los libros ya terminados. " +
                        "No se borra ningún audio ni trabajo.",
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        confirmandoVaciar = false
                        onVaciarCompletados()
                    },
                ) { Text("Vaciar") }
            },
            dismissButton = {
                TextButton(onClick = { confirmandoVaciar = false }) { Text("Cancelar") }
            },
        )
    }
}

@Composable
private fun CabeceraCola(
    state: ColaGlobalUiState,
    onVaciarCompletados: () -> Unit,
    onPausarTodo: () -> Unit,
    onReanudarTodo: () -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                text = "Cola activa (${state.colaActiva.size})",
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.weight(1f),
            )
            if (state.hayCompletados) {
                BotonContorno(
                    texto = "Vaciar completados",
                    onClick = onVaciarCompletados,
                )
            }
        }
        if (state.cola.isNotEmpty()) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                BotonTonal(
                    texto = "Pausar todo",
                    onClick = onPausarTodo,
                    icono = painterResource(R.drawable.ic_pause_fill1),
                )
                BotonTonal(
                    texto = "Reanudar todo",
                    onClick = onReanudarTodo,
                    icono = painterResource(R.drawable.ic_play_arrow_fill1),
                )
            }
        }
    }
}

@Composable
private fun TarjetaResumen(resumen: ResumenColaGlobal) {
    TarjetaSeccion {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.Bottom,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "PROGRESO GLOBAL",
                    style = EstiloSello,
                    color = MaterialTheme.colorScheme.primary,
                )
                Text(
                    text = textoDeCapitulos(resumen.listos, resumen.total),
                    style = MaterialTheme.typography.titleMedium,
                )
            }
            Text(
                text = "${resumen.porcentaje} %",
                style = MaterialTheme.typography.headlineSmall,
                color = MaterialTheme.colorScheme.primary,
            )
        }
        BarraProgreso(
            progreso = resumen.porcentaje / 100f,
            modifier = Modifier.padding(top = 10.dp),
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 14.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Contador(
                etiqueta = "En curso",
                valor = resumen.enCurso,
                color = destacado(resumen.enCurso, MaterialTheme.coloresAurea.info),
                modifier = Modifier.weight(1f),
            )
            Contador(
                etiqueta = "En cola",
                valor = resumen.enCola,
                color = destacado(resumen.enCola, MaterialTheme.colorScheme.onSurface),
                modifier = Modifier.weight(1f),
            )
            Contador(
                etiqueta = "Fallidos",
                valor = resumen.fallidos,
                color = destacado(resumen.fallidos, MaterialTheme.colorScheme.error),
                modifier = Modifier.weight(1f),
            )
            Contador(
                etiqueta = "Listos",
                valor = resumen.listos,
                color = destacado(resumen.listos, MaterialTheme.coloresAurea.exito),
                modifier = Modifier.weight(1f),
            )
        }
        if (resumen.liberados > 0) {
            Text(
                text = if (resumen.liberados == 1) {
                    "1 capítulo liberado de la caché."
                } else {
                    "${resumen.liberados} capítulos liberados de la caché."
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.tertiary,
                modifier = Modifier.padding(top = 8.dp),
            )
        }
        resumen.libroActivo?.let { activo ->
            FileteTinta(modifier = Modifier.padding(top = 14.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "LIBRO ACTIVO",
                        style = EstiloSello,
                        color = MaterialTheme.colorScheme.primary,
                    )
                    Text(
                        text = activo.titulo,
                        style = MaterialTheme.typography.titleMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = "${activo.porcentaje} % del libro",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                BadgeEstado(
                    texto = textoDeActivo(activo.estado),
                    color = colorDeActivo(activo.estado),
                    modifier = Modifier.padding(start = 12.dp),
                )
            }
        }
    }
}

@Composable
private fun Contador(
    etiqueta: String,
    valor: Int,
    color: Color,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            text = valor.toString(),
            style = MaterialTheme.typography.titleLarge,
            color = color,
        )
        Text(
            text = etiqueta,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
        )
    }
}

/** Un cero no compite por la atención: sólo se colorea cuando hay algo. */
@Composable
private fun destacado(valor: Int, color: Color): Color =
    if (valor > 0) color else MaterialTheme.colorScheme.onSurfaceVariant

@Composable
private fun EstadoSinConversiones(onIrABiblioteca: () -> Unit) {
    EstadoVacio(
        icono = painterResource(R.drawable.ic_hourglass_top),
        titulo = "Nada en la cola",
        texto = "No hay conversiones en curso. Encola libros desde la Biblioteca.",
        accion = {
            BotonPrimario(
                texto = "Ir a la Biblioteca",
                onClick = onIrABiblioteca,
                icono = painterResource(R.drawable.ic_local_library),
            )
        },
    )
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
private fun TarjetaLibroEnCola(
    libro: BookQueueSummary,
    ficha: LibroEnColaUi?,
    capitulo: QueueRow?,
    pausado: Boolean,
    onCancelar: () -> Unit,
    onReanudar: () -> Unit,
    onReintentar: () -> Unit,
) {
    val estado = estadoDeTarjeta(libro, pausado)
    TarjetaSeccion {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            PortadaLibro(
                coverPath = ficha?.portada,
                titulo = libro.bookTitle,
                modifier = Modifier.size(48.dp),
                recorte = 8,
            )
            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(start = 12.dp),
            ) {
                Text(
                    text = libro.bookTitle,
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = ficha?.autor?.takeIf { it.isNotBlank() } ?: "Autor desconocido",
                    style = EstiloItalica.copy(
                        fontSize = MaterialTheme.typography.bodySmall.fontSize,
                    ),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            BadgeEstado(
                texto = textoDeTarjeta(estado),
                color = colorDeTarjeta(estado),
                modifier = Modifier.padding(start = 10.dp),
            )
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = textoDeCapitulos(libro.done, libro.total),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.weight(1f),
            )
            Text(
                text = "${libro.porcentaje} %",
                style = MaterialTheme.typography.labelLarge,
                color = colorDeProgreso(estado),
            )
        }
        BarraProgreso(
            progreso = libro.porcentaje / 100f,
            color = colorDeProgreso(estado),
            modifier = Modifier.padding(top = 8.dp),
        )
        capitulo?.let { fila ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = etiquetaDeCapitulo(fila.chapterIndex, fila.chapterTitle),
                    style = MaterialTheme.typography.bodySmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                Text(
                    text = etiquetaDeEstadoCapitulo(fila, pausado),
                    style = MaterialTheme.typography.labelMedium,
                    color = if (fila.state == JobState.RUNNING) {
                        MaterialTheme.coloresAurea.info
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                    modifier = Modifier.padding(start = 8.dp),
                )
            }
        }
        if (libro.failed > 0) {
            Text(
                text = explicacionDeFallidos(libro.failed),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error,
                modifier = Modifier.padding(top = 8.dp),
            )
        }
        if (libro.evicted > 0) {
            Text(
                text = explicacionDeLiberados(libro.evicted),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.tertiary,
                modifier = Modifier.padding(top = if (libro.failed > 0) 4.dp else 8.dp),
            )
        }
        when (val accion = accionDeTarjeta(libro, pausado)) {
            null -> Unit
            AccionTarjetaCola.PAUSAR -> BotonTonal(
                texto = "Pausar",
                onClick = onCancelar,
                icono = painterResource(R.drawable.ic_pause_fill1),
                modifier = Modifier.padding(top = 12.dp),
            )
            AccionTarjetaCola.REANUDAR -> BotonPrimario(
                texto = "Reanudar",
                onClick = onReanudar,
                icono = painterResource(R.drawable.ic_play_arrow_fill1),
                modifier = Modifier.padding(top = 12.dp),
            )
            AccionTarjetaCola.REINTENTAR -> BotonPrimario(
                texto = "Reintentar",
                onClick = onReintentar,
                icono = painterResource(R.drawable.ic_refresh),
                modifier = Modifier.padding(top = 12.dp),
            )
        }
    }
}

private fun textoDeTarjeta(estado: EstadoTarjetaCola): String = when (estado) {
    EstadoTarjetaCola.CONVIRTIENDO -> "Convirtiendo"
    EstadoTarjetaCola.PAUSADO -> "Pausado"
    EstadoTarjetaCola.EN_COLA -> "En cola"
    EstadoTarjetaCola.FALLIDO -> "Fallido"
    EstadoTarjetaCola.LIBERADO -> "Liberado"
    EstadoTarjetaCola.TERMINADO -> "Terminado"
}

@Composable
private fun colorDeTarjeta(estado: EstadoTarjetaCola): Color = when (estado) {
    EstadoTarjetaCola.CONVIRTIENDO -> MaterialTheme.coloresAurea.info
    EstadoTarjetaCola.PAUSADO -> MaterialTheme.colorScheme.tertiary
    EstadoTarjetaCola.EN_COLA -> MaterialTheme.colorScheme.onSurfaceVariant
    EstadoTarjetaCola.FALLIDO -> MaterialTheme.colorScheme.error
    EstadoTarjetaCola.LIBERADO -> MaterialTheme.colorScheme.tertiary
    EstadoTarjetaCola.TERMINADO -> MaterialTheme.coloresAurea.exito
}

@Composable
private fun colorDeProgreso(estado: EstadoTarjetaCola): Color = when (estado) {
    EstadoTarjetaCola.CONVIRTIENDO -> MaterialTheme.coloresAurea.info
    EstadoTarjetaCola.FALLIDO -> MaterialTheme.colorScheme.error
    EstadoTarjetaCola.TERMINADO -> MaterialTheme.coloresAurea.exito
    EstadoTarjetaCola.PAUSADO,
    EstadoTarjetaCola.LIBERADO,
    EstadoTarjetaCola.EN_COLA -> MaterialTheme.colorScheme.primary
}

private fun textoDeActivo(estado: EstadoLibroActivo): String = when (estado) {
    EstadoLibroActivo.CONVIRTIENDO -> "Convirtiendo"
    EstadoLibroActivo.PAUSADO -> "Pausado"
    EstadoLibroActivo.EN_ESPERA -> "En cola"
}

@Composable
private fun colorDeActivo(estado: EstadoLibroActivo): Color = when (estado) {
    EstadoLibroActivo.CONVIRTIENDO -> MaterialTheme.coloresAurea.info
    EstadoLibroActivo.PAUSADO -> MaterialTheme.colorScheme.tertiary
    EstadoLibroActivo.EN_ESPERA -> MaterialTheme.colorScheme.onSurfaceVariant
}

private fun explicacionDeFallidos(cantidad: Int): String = if (cantidad == 1) {
    "1 capítulo falló. «Reintentar» lo vuelve a poner en cola; " +
        "lo ya convertido se conserva."
} else {
    "$cantidad capítulos fallidos. «Reintentar» los vuelve a poner a todos " +
        "en cola; lo ya convertido se conserva."
}

private fun explicacionDeLiberados(cantidad: Int): String = if (cantidad == 1) {
    "1 capítulo se liberó para ahorrar espacio. «Reintentar» lo reconvierte."
} else {
    "$cantidad capítulos se liberaron para ahorrar espacio. " +
        "«Reintentar» los reconvierte."
}

@Preview(showBackground = true)
@Composable
private fun PreviewColaGlobalConTrabajo() {
    AureaTheme {
        ContenidoColaGlobal(
            state = ColaGlobalUiState(
                cola = listOf(
                    QueueRow("1", "Rayuela", 0, "Capítulo primero", JobState.RUNNING, progress = 64),
                    QueueRow("2", "Dune", 1, "Arrakis", JobState.PENDING, progress = 0),
                ),
                libros = listOf(
                    BookQueueSummary(
                        bookId = "1",
                        bookTitle = "Rayuela",
                        pending = 2,
                        running = 1,
                        done = 3,
                        failed = 0,
                        evicted = 0,
                    ),
                    BookQueueSummary(
                        bookId = "2",
                        bookTitle = "Dune",
                        pending = 1,
                        running = 0,
                        done = 5,
                        failed = 1,
                        evicted = 0,
                    ),
                ),
                fichas = mapOf(
                    "1" to LibroEnColaUi("Julio Cortázar", null),
                    "2" to LibroEnColaUi("Frank Herbert", null),
                ),
            ),
            onCancelar = {},
            onReanudar = {},
            onReintentar = {},
            onVaciarCompletados = {},
            onIrABiblioteca = {},
        )
    }
}

@Preview(showBackground = true)
@Composable
private fun PreviewColaGlobalConFallos() {
    AureaTheme {
        ContenidoColaGlobal(
            state = ColaGlobalUiState(
                libros = listOf(
                    BookQueueSummary(
                        bookId = "1",
                        bookTitle = "Rayuela",
                        pending = 3,
                        running = 0,
                        done = 2,
                        failed = 0,
                        evicted = 0,
                    ),
                    BookQueueSummary(
                        bookId = "2",
                        bookTitle = "Dune",
                        pending = 1,
                        running = 0,
                        done = 4,
                        failed = 3,
                        evicted = 1,
                    ),
                    BookQueueSummary(
                        bookId = "3",
                        bookTitle = "Ficciones",
                        pending = 0,
                        running = 0,
                        done = 7,
                        failed = 0,
                        evicted = 0,
                    ),
                ),
                pausados = setOf("1"),
                fichas = mapOf(
                    "1" to LibroEnColaUi("Julio Cortázar", null),
                    "2" to LibroEnColaUi("Frank Herbert", null),
                    "3" to LibroEnColaUi("Jorge Luis Borges", null),
                ),
            ),
            onCancelar = {},
            onReanudar = {},
            onReintentar = {},
            onVaciarCompletados = {},
            onIrABiblioteca = {},
        )
    }
}

@Preview(showBackground = true)
@Composable
private fun PreviewColaGlobalVacia() {
    AureaTheme {
        ContenidoColaGlobal(
            state = ColaGlobalUiState(),
            onCancelar = {},
            onReanudar = {},
            onReintentar = {},
            onVaciarCompletados = {},
            onIrABiblioteca = {},
        )
    }
}