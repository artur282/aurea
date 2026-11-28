package com.artur282.audilibros.biblioteca

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.artur282.audilibros.R
import com.artur282.audilibros.data.BookEntity
import com.artur282.audilibros.data.BookSort
import com.artur282.audilibros.data.LibraryFilter
import com.artur282.audilibros.data.LibraryRow
import com.artur282.audilibros.ui.kit.BloqueShimmer
import com.artur282.audilibros.ui.kit.CabeceraSeccion
import com.artur282.audilibros.ui.kit.EstadoVacio
import com.artur282.audilibros.ui.theme.AudilibrosTheme

/**
 * Tipos que acepta el picker multiple de SAF (v1: EPUB y PDF).
 * `application/octet-stream` entra porque algunos proveedores no etiquetan los
 * EPUB/PDF con su MIME real: el importador valida el formato por extensión.
 */
private val TIPOS_IMPORTABLES = arrayOf(
    "application/epub+zip",
    "application/pdf",
    "application/octet-stream",
)

/** Tag de la rejilla para los tests instrumentados. */
const val TAG_REJILLA = "rejilla-biblioteca"

/** Tag de la barra de selección para los tests instrumentados. */
const val TAG_BARRA_SELECCION = "barra-seleccion"

/** Columnas de la rejilla (3 fijas según `docs/diseno-ui.md` §2). */
private const val COLUMNAS = 3

/**
 * Pantalla principal según `biblioteca_audilibros`: cabecera de sesión con el
 * carrusel «Continuar escuchando», controles (búsqueda, chips, orden) y rejilla
 * de 3 columnas 2:3 con FAB extendido de importación. Todo el estado vive en
 * [BibliotecaViewModel]; aquí sólo se cablean la hoja de importación, el picker
 * múltiple de SAF y el árbol de `OPEN_DOCUMENT_TREE`.
 */
@Composable
fun PantallaBiblioteca(
    viewModel: BibliotecaViewModel,
    onAbrirDetalle: (String) -> Unit,
    onReproducir: (String) -> Unit,
    buscadorVisible: Boolean = false,
    onCerrarBuscador: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val state by viewModel.uiState.collectAsState()
    val picker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenMultipleDocuments(),
    ) { uris ->
        if (uris.isNotEmpty()) viewModel.onImport(uris)
    }
    val arbol = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocumentTree(),
    ) { uri ->
        if (uri != null) viewModel.onImportarCarpeta(uri)
    }

    ContenidoBiblioteca(
        state = state,
        onAbrirDetalle = onAbrirDetalle,
        onReproducir = onReproducir,
        onQuery = viewModel::onQuery,
        onSort = viewModel::onSort,
        onFilter = viewModel::onFilter,
        onElegirArchivos = { picker.launch(TIPOS_IMPORTABLES) },
        onEscanearCarpeta = { arbol.launch(null) },
        onReintentar = viewModel::reintentar,
        onDescartarInforme = viewModel::onDescartarInforme,
        onCancelarImportacion = viewModel::onCancelarImportacion,
        onPulsacionLarga = viewModel::onPulsacionLarga,
        onToggleSeleccion = viewModel::onToggleSeleccion,
        onConvertirSeleccionados = viewModel::onConvertirSeleccionados,
        onLimpiarSeleccion = viewModel::onLimpiarSeleccion,
        buscadorVisible = buscadorVisible,
        onCerrarBuscador = onCerrarBuscador,
        modifier = modifier,
    )
}

/** Parte presentacional: recibe estado inmutable y callbacks, sin ViewModel. */
@Composable
internal fun ContenidoBiblioteca(
    state: BibliotecaUiState,
    onAbrirDetalle: (String) -> Unit,
    onReproducir: (String) -> Unit,
    onQuery: (String) -> Unit,
    onSort: (BookSort) -> Unit,
    onFilter: (LibraryFilter) -> Unit,
    onElegirArchivos: () -> Unit,
    onEscanearCarpeta: () -> Unit,
    onReintentar: () -> Unit,
    onDescartarInforme: () -> Unit,
    onCancelarImportacion: () -> Unit,
    onPulsacionLarga: (String) -> Unit,
    onToggleSeleccion: (String) -> Unit,
    onConvertirSeleccionados: () -> Unit,
    onLimpiarSeleccion: () -> Unit,
    buscadorVisible: Boolean = false,
    onCerrarBuscador: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    var hojaImportarAbierta by remember { mutableStateOf(false) }
    val abrirHojaImportar = { hojaImportarAbierta = true }

    Box(modifier.fillMaxSize()) {
        Column(modifier = Modifier.fillMaxSize()) {
            if (state.enModoSeleccion) {
                BarraSeleccion(
                    seleccionados = state.seleccion.size,
                    onConvertir = onConvertirSeleccionados,
                    onLimpiar = onLimpiarSeleccion,
                )
            }
            AvisoDeImportacion(
                state = state,
                onReintentar = onReintentar,
                onDescartarInforme = onDescartarInforme,
                onCancelarImportacion = onCancelarImportacion,
            )
            // El campo vive fuera del estado de la lista: con la biblioteca
            // vacía o sin coincidencias debe seguir visible para poder
            // corregir la consulta (antes desaparecía al no haber rejilla).
            if (buscadorVisible) {
                CampoBusquedaBiblioteca(
                    query = state.query,
                    onQuery = onQuery,
                    onCerrar = onCerrarBuscador,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                )
            }
            when {
                state.loading -> CargandoBiblioteca()
                state.estaVacia -> EstadoVacio(
                    icono = painterResource(R.drawable.ic_auto_stories),
                    titulo = "Tu biblioteca está vacía",
                    texto = "Importa tus EPUB o PDF y empieza a escuchar.",
                    modifier = Modifier.fillMaxSize(),
                    accion = {
                        com.artur282.audilibros.ui.kit.BotonPrimario(
                            texto = "Importar primer libro",
                            onClick = abrirHojaImportar,
                            icono = painterResource(R.drawable.ic_add),
                        )
                    },
                )
                state.sinResultados -> EstadoVacio(
                    icono = painterResource(R.drawable.ic_search),
                    titulo = "Sin resultados",
                    texto = if (state.query.isBlank()) {
                        "Ningún libro coincide con el filtro."
                    } else {
                        "Nada coincide con «${state.query}»."
                    },
                    modifier = Modifier.fillMaxSize(),
                    accion = {
                        com.artur282.audilibros.ui.kit.BotonContorno(
                            texto = "Limpiar búsqueda",
                            onClick = {
                                onQuery("")
                                onFilter(LibraryFilter.TODOS)
                            },
                        )
                    },
                )
                else -> RejillaBiblioteca(
                    state = state,
                    onAbrirDetalle = onAbrirDetalle,
                    onReproducir = onReproducir,
                    onQuery = onQuery,
                    onSort = onSort,
                    onFilter = onFilter,
                    onPulsacionLarga = onPulsacionLarga,
                    onToggleSeleccion = onToggleSeleccion,
                )
            }
        }
        // Durante una importación manda el banner de progreso (con Cancelar):
        // un FAB activo abriría una hoja cuyo efecto se ignora en silencio.
        if (state.importing == null) {
            ExtendedFloatingActionButton(
                onClick = abrirHojaImportar,
                containerColor = MaterialTheme.colorScheme.primaryContainer,
                contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                icon = {
                    Icon(painterResource(R.drawable.ic_add), contentDescription = null)
                },
                text = { Text("Importar", fontWeight = FontWeight.SemiBold) },
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(16.dp),
            )
        }
        if (hojaImportarAbierta) {
            HojaImportar(
                onDismiss = { hojaImportarAbierta = false },
                onElegirArchivos = {
                    hojaImportarAbierta = false
                    onElegirArchivos()
                },
                onEscanearCarpeta = {
                    hojaImportarAbierta = false
                    onEscanearCarpeta()
                },
            )
        }
    }
}

/**
 * Barra del modo selección: cuántos libros hay marcados, «Convertir» para
 * encolarlos y una equis para salir sin hacer nada.
 */
@Composable
private fun BarraSeleccion(
    seleccionados: Int,
    onConvertir: () -> Unit,
    onLimpiar: () -> Unit,
) {
    Surface(
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        shape = CircleShape,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 4.dp)
            .testTag(TAG_BARRA_SELECCION),
    ) {
        Row(
            modifier = Modifier.padding(start = 4.dp, end = 8.dp, top = 4.dp, bottom = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = onLimpiar) {
                Icon(painterResource(R.drawable.ic_close), contentDescription = "Cancelar selección")
            }
            Text(
                text = if (seleccionados == 1) "1 seleccionado" else "$seleccionados seleccionados",
                style = MaterialTheme.typography.titleSmall,
                modifier = Modifier.weight(1f),
            )
            com.artur282.audilibros.ui.kit.BotonPrimario(
                texto = "Convertir",
                onClick = onConvertir,
            )
        }
    }
}

@Composable
private fun RejillaBiblioteca(
    state: BibliotecaUiState,
    onAbrirDetalle: (String) -> Unit,
    onReproducir: (String) -> Unit,
    onQuery: (String) -> Unit,
    onSort: (BookSort) -> Unit,
    onFilter: (LibraryFilter) -> Unit,
    onPulsacionLarga: (String) -> Unit,
    onToggleSeleccion: (String) -> Unit,
) {
    LazyVerticalGrid(
        columns = GridCells.Fixed(COLUMNAS),
        modifier = Modifier
            .fillMaxSize()
            .testTag(TAG_REJILLA),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 96.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        if (state.continuarEscuchando.isNotEmpty()) {
            item(key = "continuar", span = { GridItemSpan(maxLineSpan) }) {
                CabeceraDeSesion(
                    minutosHoyMs = state.minutosHoyMs,
                    modifier = Modifier.padding(top = 8.dp, bottom = 12.dp),
                )
            }
            item(key = "carrusel", span = { GridItemSpan(maxLineSpan) }) {
                CarruselContinuar(
                    rows = state.continuarEscuchando,
                    onClick = onReproducir,
                    modifier = Modifier.padding(bottom = 8.dp),
                )
            }
        }
        item(key = "cabecera-documentos", span = { GridItemSpan(maxLineSpan) }) {
            CabeceraSeccion(
                titulo = "Tus Documentos",
                contador = state.rejilla.size,
                trailing = { MenuDeOrden(sort = state.sort, onSort = onSort) },
                modifier = Modifier.padding(top = 8.dp, bottom = 4.dp),
            )
        }
        item(key = "chips", span = { GridItemSpan(maxLineSpan) }) {
            ChipsDeFiltroBiblioteca(filter = state.filter, onFilter = onFilter)
        }
        items(state.rejilla, key = { it.book.id }) { row ->
            TarjetaLibro(
                row = row,
                onClick = {
                    if (state.enModoSeleccion) {
                        onToggleSeleccion(row.book.id)
                    } else {
                        onAbrirDetalle(row.book.id)
                    }
                },
                onLongClick = { onPulsacionLarga(row.book.id) },
                selected = row.book.id in state.seleccion,
            )
        }
    }
}

/** Cabecera de la lámina: sesión nocturna + minutos de hoy. */
@Composable
private fun CabeceraDeSesion(minutosHoyMs: Long, modifier: Modifier = Modifier) {
    Column(modifier = modifier) {
        Text(
            text = "SESIÓN NOCTURNA",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.primary,
            fontWeight = FontWeight.SemiBold,
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                text = "Continuar escuchando",
                style = MaterialTheme.typography.headlineSmall,
                modifier = Modifier.weight(1f),
            )
            if (minutosHoyMs > 0L) {
                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.ic_schedule),
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(16.dp),
                        )
                        Text(
                            text = "${minutosHoyMs / 60_000} m hoy",
                            style = MaterialTheme.typography.labelMedium,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun AvisoDeImportacion(
    state: BibliotecaUiState,
    onReintentar: () -> Unit,
    onDescartarInforme: () -> Unit,
    onCancelarImportacion: () -> Unit,
) {
    val importing = state.importing
    when {
        importing != null -> Surface(
            color = MaterialTheme.colorScheme.surfaceContainer,
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 4.dp),
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_progress_activity),
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(16.dp),
                )
                Text(
                    text = textoDeProgreso(importing),
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.weight(1f),
                )
                TextButton(onClick = onCancelarImportacion) { Text("Cancelar") }
            }
        }

        state.error != null -> Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "Error: ${state.error}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error,
                modifier = Modifier.weight(1f),
            )
            TextButton(onClick = onReintentar) { Text("Reintentar") }
        }

        state.importReport != null -> {
            val informe = state.importReport
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 4.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = "Importados ${informe.imported.size} · " +
                            "Duplicados ${informe.duplicates.size} · " +
                            "Fallos ${informe.failed.size}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.weight(1f),
                    )
                    TextButton(onClick = onDescartarInforme) { Text("Ocultar") }
                }
                informe.failed.take(2).forEach { fallo ->
                    Text(
                        text = "${fallo.title}: ${fallo.reason}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.error,
                    )
                }
            }
        }
    }
}

/** Durante el barrido (`total = 0`) todavía no hay ficheros: se está buscando. */
private fun textoDeProgreso(importing: ImportProgress): String =
    if (importing.total == 0) {
        "Buscando EPUB y PDF…"
    } else {
        "Importando ${importing.current} de ${importing.total}… ${importing.title}"
    }

@Composable
private fun CargandoBiblioteca() {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        repeat(2) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                repeat(COLUMNAS) {
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        BloqueShimmer(
                            modifier = Modifier
                                .fillMaxWidth()
                                .aspectRatio(2f / 3f),
                        )
                        BloqueShimmer(
                            modifier = Modifier
                                .fillMaxWidth(0.8f)
                                .height(12.dp),
                        )
                        BloqueShimmer(
                            modifier = Modifier
                                .fillMaxWidth(0.5f)
                                .height(10.dp),
                        )
                    }
                }
            }
        }
    }
}

@androidx.compose.ui.tooling.preview.Preview(showBackground = true)
@Composable
private fun PreviewBibliotecaVacia() {
    AudilibrosTheme {
        ContenidoBiblioteca(
            state = BibliotecaUiState(loading = false),
            onAbrirDetalle = {},
            onReproducir = {},
            onQuery = {},
            onSort = {},
            onFilter = {},
            onElegirArchivos = {},
            onEscanearCarpeta = {},
            onReintentar = {},
            onDescartarInforme = {},
            onCancelarImportacion = {},
            onPulsacionLarga = {},
            onToggleSeleccion = {},
            onConvertirSeleccionados = {},
            onLimpiarSeleccion = {},
        )
    }
}

@androidx.compose.ui.tooling.preview.Preview(showBackground = true)
@Composable
private fun PreviewBibliotecaConLibros() {
    val libros = listOf(
        filaDeEjemplo("1", "Rayuela", "Julio Cortázar", "Sudamericana"),
        filaDeEjemplo("2", "Dune", "Frank Herbert", "Dune"),
        filaDeEjemplo("3", "La sombra del viento", "Carlos Ruiz Zafón", null),
    )
    AudilibrosTheme {
        ContenidoBiblioteca(
            state = BibliotecaUiState(books = libros, loading = false),
            onAbrirDetalle = {},
            onReproducir = {},
            onQuery = {},
            onSort = {},
            onFilter = {},
            onElegirArchivos = {},
            onEscanearCarpeta = {},
            onReintentar = {},
            onDescartarInforme = {},
            onCancelarImportacion = {},
            onPulsacionLarga = {},
            onToggleSeleccion = {},
            onConvertirSeleccionados = {},
            onLimpiarSeleccion = {},
        )
    }
}

private fun filaDeEjemplo(id: String, title: String, author: String, series: String?) = LibraryRow(
    book = BookEntity(
        id = id,
        title = title,
        author = author,
        series = series,
        sourcePath = "sources/$id.epub",
        addedAt = id.toLongOrNull() ?: 0L,
    ),
    runningProgress = null,
    doneChapters = 0,
    totalChapters = 3,
)
