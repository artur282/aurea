package com.artur282.aurea.colecciones

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.artur282.aurea.R
import com.artur282.aurea.data.BookEntity
import com.artur282.aurea.data.CollectionEntity
import com.artur282.aurea.data.LibraryRow
import com.artur282.aurea.data.TagEntity
import com.artur282.aurea.ui.kit.BotonPrimario
import com.artur282.aurea.ui.kit.CabeceraSeccion
import com.artur282.aurea.ui.kit.EstadoVacio
import com.artur282.aurea.ui.kit.HojaBase
import com.artur282.aurea.ui.kit.RadioTarjeta

/** Tag de la pantalla de colecciones para los tests instrumentados. */
const val TAG_COLECCIONES = "pantalla-colecciones"

/** Tag de la lista de colecciones para los tests instrumentados. */
const val TAG_LISTA_COLECCIONES = "lista-colecciones"

private enum class Pestana { COLECCIONES, ETIQUETAS, SERIES }

/**
 * Pantalla «Colecciones y Etiquetas» según la lámina: pestañas segmentadas,
 * métricas del catálogo, lista de colecciones con su recuento, etiquetas como
 * píldoras y series derivadas de los libros. Crear y borrar se resuelve con
 * diálogos.
 */
@Composable
fun PantallaColecciones(
    viewModel: ColeccionesViewModel,
    modifier: Modifier = Modifier,
) {
    val state by viewModel.uiState.collectAsState()
    val seleccion by viewModel.seleccion.collectAsState()
    val librosDeSeleccion by viewModel.librosDeSeleccion.collectAsState()
    ContenidoColecciones(
        state = state,
        seleccion = seleccion,
        librosDeSeleccion = librosDeSeleccion,
        onCrearColeccion = viewModel::crearColeccion,
        onBorrarColeccion = viewModel::borrarColeccion,
        onCrearEtiqueta = viewModel::crearEtiqueta,
        onBorrarEtiqueta = viewModel::borrarEtiqueta,
        onAbrirOrganizacion = viewModel::abrirOrganizacion,
        onCerrarOrganizacion = viewModel::cerrarOrganizacion,
        onRenombrar = viewModel::renombrarAbierta,
        onAgregarLibro = viewModel::agregarLibro,
        onQuitarLibro = viewModel::quitarLibro,
        modifier = modifier,
    )
}

@Composable
internal fun ContenidoColecciones(
    state: ColeccionesUiState,
    seleccion: OrganizacionSeleccionada? = null,
    librosDeSeleccion: List<BookEntity> = emptyList(),
    onCrearColeccion: (String) -> Unit,
    onBorrarColeccion: (Long) -> Unit,
    onCrearEtiqueta: (String) -> Unit,
    onBorrarEtiqueta: (Long) -> Unit,
    onAbrirOrganizacion: (OrganizacionSeleccionada) -> Unit = {},
    onCerrarOrganizacion: () -> Unit = {},
    onRenombrar: (String) -> Unit = {},
    onAgregarLibro: (String) -> Unit = {},
    onQuitarLibro: (String) -> Unit = {},
    modifier: Modifier = Modifier,
) {
    var pestana by rememberSaveable { mutableStateOf(Pestana.COLECCIONES) }
    var dialogoNombre by remember { mutableStateOf<Pestana?>(null) }
    var aBorrar by remember { mutableStateOf<ParDeBorrado?>(null) }

    Column(
        modifier = modifier
            .fillMaxSize()
            .testTag(TAG_COLECCIONES),
    ) {
        Text(
            text = "ORGANIZACIÓN",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.primary,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 8.dp),
        )
        BarraDePestanas(
            actual = pestana,
            onCambiar = { pestana = it },
            etiquetas = state.etiquetas.size,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
        )
        FilaDeMetricas(state = state, modifier = Modifier.padding(horizontal = 16.dp))
        Box(modifier = Modifier.weight(1f)) {
            when (pestana) {
                Pestana.COLECCIONES -> ListaDeColecciones(
                    state = state,
                    onNueva = { dialogoNombre = Pestana.COLECCIONES },
                    onBorrar = { aBorrar = ParDeBorrado.Coleccion(it) },
                    onAbrir = { coleccion ->
                        onAbrirOrganizacion(
                            OrganizacionSeleccionada(
                                id = coleccion.id,
                                nombre = coleccion.name,
                                tipo = TipoOrganizacion.COLECCION,
                            ),
                        )
                    },
                )
                Pestana.ETIQUETAS -> ListaDeEtiquetas(
                    state = state,
                    onNueva = { dialogoNombre = Pestana.ETIQUETAS },
                    onBorrar = { aBorrar = ParDeBorrado.Etiqueta(it) },
                    onAbrir = { etiqueta ->
                        onAbrirOrganizacion(
                            OrganizacionSeleccionada(
                                id = etiqueta.id,
                                nombre = etiqueta.name,
                                tipo = TipoOrganizacion.ETIQUETA,
                            ),
                        )
                    },
                )
                Pestana.SERIES -> ListaDeSeries(state)
            }
        }
    }

    dialogoNombre?.let { tipo ->
        DialogoDeNombre(
            titulo = if (tipo == Pestana.COLECCIONES) "Nueva colección" else "Nueva etiqueta",
            onDismiss = { dialogoNombre = null },
            onGuardar = { nombre ->
                if (tipo == Pestana.COLECCIONES) onCrearColeccion(nombre) else onCrearEtiqueta(nombre)
                dialogoNombre = null
            },
        )
    }
    aBorrar?.let { par ->
        DialogoDeBorrado(
            par = par,
            onDismiss = { aBorrar = null },
            onConfirmar = {
                when (par) {
                    is ParDeBorrado.Coleccion -> onBorrarColeccion(par.id)
                    is ParDeBorrado.Etiqueta -> onBorrarEtiqueta(par.id)
                }
                aBorrar = null
            },
        )
    }
    seleccion?.let { elegida ->
        HojaOrganizacion(
            seleccion = elegida,
            libros = librosDeSeleccion,
            todosLosLibros = state.libros,
            onCerrar = onCerrarOrganizacion,
            onRenombrar = onRenombrar,
            onAgregar = onAgregarLibro,
            onQuitar = onQuitarLibro,
        )
    }
}

private sealed interface ParDeBorrado {
    data class Coleccion(val id: Long) : ParDeBorrado
    data class Etiqueta(val id: Long) : ParDeBorrado
}

@Composable
private fun BarraDePestanas(
    actual: Pestana,
    onCambiar: (Pestana) -> Unit,
    etiquetas: Int,
    modifier: Modifier = Modifier,
) {
    Surface(
        shape = CircleShape,
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = modifier.fillMaxWidth(),
    ) {
        Row(modifier = Modifier.padding(4.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            SegmentoDePestana(
                texto = "Colecciones",
                icono = R.drawable.ic_folder_special,
                activo = actual == Pestana.COLECCIONES,
                onClick = { onCambiar(Pestana.COLECCIONES) },
                modifier = Modifier.weight(1f),
            )
            SegmentoDePestana(
                texto = "Etiquetas",
                icono = R.drawable.ic_bookmark,
                activo = actual == Pestana.ETIQUETAS,
                onClick = { onCambiar(Pestana.ETIQUETAS) },
                contador = etiquetas,
                modifier = Modifier.weight(1f),
            )
            SegmentoDePestana(
                texto = "Series",
                icono = R.drawable.ic_auto_stories,
                activo = actual == Pestana.SERIES,
                onClick = { onCambiar(Pestana.SERIES) },
                modifier = Modifier.weight(1f),
            )
        }
    }
}

@Composable
private fun SegmentoDePestana(
    texto: String,
    icono: Int,
    activo: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    contador: Int? = null,
) {
    Surface(
        onClick = onClick,
        shape = CircleShape,
        color = if (activo) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerLow,
        contentColor = if (activo) {
            MaterialTheme.colorScheme.onPrimaryContainer
        } else {
            MaterialTheme.colorScheme.onSurfaceVariant
        },
        modifier = modifier,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                painter = painterResource(icono),
                contentDescription = null,
                modifier = Modifier.size(18.dp),
            )
            Text(
                text = texto,
                style = MaterialTheme.typography.labelLarge,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(start = 6.dp),
            )
            if (contador != null && contador > 0) {
                Text(
                    text = " $contador",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary,
                )
            }
        }
    }
}

@Composable
private fun FilaDeMetricas(state: ColeccionesUiState, modifier: Modifier = Modifier) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Metrica(
            icono = R.drawable.ic_library_books,
            valor = state.colecciones.size,
            etiqueta = "Colecciones",
            modifier = Modifier.weight(1f),
        )
        Metrica(
            icono = R.drawable.ic_menu_book,
            valor = state.librosIndexados,
            etiqueta = "Libros",
            modifier = Modifier.weight(1f),
        )
        Metrica(
            icono = R.drawable.ic_bookmark,
            valor = state.etiquetas.size,
            etiqueta = "Etiquetas",
            modifier = Modifier.weight(1f),
        )
    }
}

@Composable
private fun Metrica(
    icono: Int,
    valor: Int,
    etiqueta: String,
    modifier: Modifier = Modifier,
) {
    Surface(
        shape = RoundedCornerShape(RadioTarjeta),
        color = MaterialTheme.colorScheme.surfaceContainer,
        modifier = modifier,
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Icon(
                painter = painterResource(icono),
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(18.dp),
            )
            Text(
                text = valor.toString(),
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.padding(top = 6.dp),
            )
            Text(
                text = etiqueta,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun ListaDeColecciones(
    state: ColeccionesUiState,
    onNueva: () -> Unit,
    onBorrar: (Long) -> Unit,
    onAbrir: (CollectionEntity) -> Unit,
) {
    if (state.colecciones.isEmpty()) {
        EstadoVacio(
            icono = painterResource(R.drawable.ic_folder_special),
            titulo = "Sin colecciones",
            texto = "Agrupa tus libros por tema, saga o lo que quieras.",
            modifier = Modifier.fillMaxSize(),
            accion = { BotonPrimario(texto = "Nueva colección", onClick = onNueva, icono = painterResource(R.drawable.ic_add)) },
        )
        return
    }
    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .testTag(TAG_LISTA_COLECCIONES),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        item {
            CabeceraSeccion(
                titulo = "Tus colecciones",
                contador = state.colecciones.size,
                trailing = {
                    IconButton(onClick = onNueva) {
                        Icon(
                            painter = painterResource(R.drawable.ic_add),
                            contentDescription = "Nueva colección",
                            tint = MaterialTheme.colorScheme.primary,
                        )
                    }
                },
                modifier = Modifier.padding(vertical = 4.dp),
            )
        }
        items(state.colecciones, key = { it.id }) { coleccion ->
            FilaDeColeccion(
                coleccion = coleccion,
                libros = state.conteoPorColeccion[coleccion.id] ?: 0,
                onAbrir = { onAbrir(coleccion) },
                onBorrar = { onBorrar(coleccion.id) },
            )
        }
    }
}

@Composable
private fun FilaDeColeccion(
    coleccion: CollectionEntity,
    libros: Int,
    onAbrir: () -> Unit,
    onBorrar: () -> Unit,
) {
    Surface(
        onClick = onAbrir,
        shape = RoundedCornerShape(RadioTarjeta),
        color = MaterialTheme.colorScheme.surfaceContainer,
    ) {
        Row(
            modifier = Modifier.padding(start = 12.dp, top = 8.dp, bottom = 8.dp, end = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Surface(shape = CircleShape, color = MaterialTheme.colorScheme.surfaceContainerHighest) {
                Icon(
                    painter = painterResource(R.drawable.ic_folder_special),
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier
                        .padding(10.dp)
                        .size(20.dp),
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = coleccion.name,
                    style = MaterialTheme.typography.titleSmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = if (libros == 1) "1 libro" else "$libros libros",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            IconButton(onClick = onBorrar) {
                Icon(
                    painter = painterResource(R.drawable.ic_delete),
                    contentDescription = "Borrar ${coleccion.name}",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun ListaDeEtiquetas(
    state: ColeccionesUiState,
    onNueva: () -> Unit,
    onBorrar: (Long) -> Unit,
    onAbrir: (TagEntity) -> Unit,
) {
    if (state.etiquetas.isEmpty()) {
        EstadoVacio(
            icono = painterResource(R.drawable.ic_bookmark),
            titulo = "Sin etiquetas",
            texto = "Las etiquetas clasifican sin sacar el libro de su estantería.",
            modifier = Modifier.fillMaxSize(),
            accion = { BotonPrimario(texto = "Nueva etiqueta", onClick = onNueva, icono = painterResource(R.drawable.ic_add)) },
        )
        return
    }
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        item {
            CabeceraSeccion(
                titulo = "Tus etiquetas",
                contador = state.etiquetas.size,
                trailing = {
                    IconButton(onClick = onNueva) {
                        Icon(
                            painter = painterResource(R.drawable.ic_add),
                            contentDescription = "Nueva etiqueta",
                            tint = MaterialTheme.colorScheme.primary,
                        )
                    }
                },
                modifier = Modifier.padding(vertical = 4.dp),
            )
        }
        items(state.etiquetas, key = { it.id }) { etiqueta ->
            FilaDeEtiqueta(
                etiqueta = etiqueta,
                libros = state.conteoPorEtiqueta[etiqueta.id] ?: 0,
                onAbrir = { onAbrir(etiqueta) },
                onBorrar = { onBorrar(etiqueta.id) },
            )
        }
    }
}

@Composable
private fun FilaDeEtiqueta(
    etiqueta: TagEntity,
    libros: Int,
    onAbrir: () -> Unit,
    onBorrar: () -> Unit,
) {
    Surface(
        onClick = onAbrir,
        shape = CircleShape,
        color = MaterialTheme.colorScheme.surfaceContainer,
    ) {
        Row(
            modifier = Modifier.padding(start = 14.dp, top = 6.dp, bottom = 6.dp, end = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = etiqueta.name,
                style = MaterialTheme.typography.titleSmall,
                modifier = Modifier.weight(1f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = if (libros == 1) "1 libro" else "$libros libros",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            IconButton(onClick = onBorrar) {
                Icon(
                    painter = painterResource(R.drawable.ic_close),
                    contentDescription = "Borrar ${etiqueta.name}",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(18.dp),
                )
            }
        }
    }
}

@Composable
private fun ListaDeSeries(state: ColeccionesUiState) {
    if (state.series.isEmpty()) {
        EstadoVacio(
            icono = painterResource(R.drawable.ic_auto_stories),
            titulo = "Sin series",
            texto = "Los libros con serie declarada aparecen aquí agrupados.",
            modifier = Modifier.fillMaxSize(),
        )
        return
    }
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        item {
            CabeceraSeccion(
                titulo = "Tus series",
                contador = state.series.size,
                modifier = Modifier.padding(vertical = 4.dp),
            )
        }
        items(state.series, key = { it.nombre }) { serie ->
            Surface(
                shape = RoundedCornerShape(RadioTarjeta),
                color = MaterialTheme.colorScheme.surfaceContainer,
            ) {
                Row(
                    modifier = Modifier.padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Surface(shape = CircleShape, color = MaterialTheme.colorScheme.surfaceContainerHighest) {
                        Icon(
                            painter = painterResource(R.drawable.ic_auto_stories),
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier
                                .padding(10.dp)
                                .size(20.dp),
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = serie.nombre,
                            style = MaterialTheme.typography.titleSmall,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = if (serie.libros == 1) "1 libro" else "${serie.libros} libros",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun DialogoDeNombre(
    titulo: String,
    onDismiss: () -> Unit,
    onGuardar: (String) -> Unit,
) {
    var nombre by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(titulo) },
        text = {
            OutlinedTextField(
                value = nombre,
                onValueChange = { nombre = it },
                singleLine = true,
                placeholder = { Text("Nombre") },
                modifier = Modifier.testTag(TAG_CAMPO_NOMBRE),
            )
        },
        confirmButton = {
            TextButton(
                onClick = { onGuardar(nombre) },
                enabled = nombre.isNotBlank(),
            ) {
                Text("Crear")
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancelar") } },
    )
}

@Composable
private fun DialogoDeBorrado(
    par: ParDeBorrado,
    onDismiss: () -> Unit,
    onConfirmar: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("¿Borrar?") },
        text = {
            Text(
                when (par) {
                    is ParDeBorrado.Coleccion -> "La colección se borra; los libros se conservan."
                    is ParDeBorrado.Etiqueta -> "La etiqueta se quita de todos los libros."
                },
            )
        },
        confirmButton = { TextButton(onClick = onConfirmar) { Text("Borrar") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancelar") } },
    )
}

/** Tag del campo de nombre para los tests instrumentados. */
const val TAG_CAMPO_NOMBRE = "campo-nombre-coleccion"

/**
 * Contenido de una colección o etiqueta: sus libros, renombrar y agregar o
 * quitar títulos. Antes la fila sólo mostraba el nombre y un botón de borrar.
 */
@Composable
private fun HojaOrganizacion(
    seleccion: OrganizacionSeleccionada,
    libros: List<BookEntity>,
    todosLosLibros: List<LibraryRow>,
    onCerrar: () -> Unit,
    onRenombrar: (String) -> Unit,
    onAgregar: (String) -> Unit,
    onQuitar: (String) -> Unit,
) {
    var renombrando by remember { mutableStateOf(false) }
    var agregando by remember { mutableStateOf(false) }
    HojaBase(onDismiss = onCerrar) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = seleccion.nombre,
                    style = MaterialTheme.typography.titleLarge,
                    modifier = Modifier.weight(1f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                TextButton(onClick = { renombrando = true }) { Text("Renombrar") }
            }
            Text(
                text = when {
                    libros.isEmpty() -> "Todavía no tiene libros."
                    libros.size == 1 -> "1 libro"
                    else -> "${libros.size} libros"
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (libros.isNotEmpty()) {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 300.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    items(libros, key = { it.id }) { book ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = book.title,
                                    style = MaterialTheme.typography.bodyLarge,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                book.author?.let { autor ->
                                    Text(
                                        text = autor,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }
                            IconButton(onClick = { onQuitar(book.id) }) {
                                Icon(
                                    painter = painterResource(R.drawable.ic_close),
                                    contentDescription = "Quitar ${book.title}",
                                )
                            }
                        }
                    }
                }
            }
            BotonPrimario(
                texto = "Agregar libros",
                onClick = { agregando = true },
                icono = painterResource(R.drawable.ic_add),
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
    if (renombrando) {
        DialogoDeNombre(
            titulo = "Renombrar",
            onDismiss = { renombrando = false },
            onGuardar = { nombre ->
                onRenombrar(nombre)
                renombrando = false
            },
        )
    }
    if (agregando) {
        val yaEstan = libros.map { it.id }.toSet()
        val disponibles = todosLosLibros.filterNot { it.book.id in yaEstan }
        HojaBase(onDismiss = { agregando = false }) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
                    .padding(bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text("Agregar libros", style = MaterialTheme.typography.titleLarge)
                if (disponibles.isEmpty()) {
                    Text(
                        text = "Todos los libros ya están agregados.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                } else {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 360.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        items(disponibles, key = { it.book.id }) { fila ->
                            Surface(
                                onClick = {
                                    onAgregar(fila.book.id)
                                    agregando = false
                                },
                                shape = RoundedCornerShape(RadioTarjeta),
                                color = MaterialTheme.colorScheme.surfaceContainer,
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Column(modifier = Modifier.padding(12.dp)) {
                                    Text(
                                        text = fila.book.title,
                                        style = MaterialTheme.typography.bodyLarge,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    fila.book.author?.let { autor ->
                                        Text(
                                            text = autor,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
