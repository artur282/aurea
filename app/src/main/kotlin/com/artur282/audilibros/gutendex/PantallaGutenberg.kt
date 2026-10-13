package com.artur282.audilibros.gutendex

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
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
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.artur282.audilibros.R
import com.artur282.audilibros.core.online.LibroGutendex
import com.artur282.audilibros.descargas.FaseDeDescarga
import com.artur282.audilibros.descargas.ProgresoDeDescarga
import com.artur282.audilibros.ui.kit.BadgeEstado
import com.artur282.audilibros.ui.kit.BarraProgreso
import com.artur282.audilibros.ui.kit.BloqueShimmer
import com.artur282.audilibros.ui.kit.BotonPrimario
import com.artur282.audilibros.ui.kit.BotonTonal
import com.artur282.audilibros.ui.kit.ChipFiltro
import com.artur282.audilibros.ui.kit.EstadoVacio
import com.artur282.audilibros.ui.kit.RadioTarjeta
import com.artur282.audilibros.ui.kit.TarjetaSeccion
import com.artur282.audilibros.ui.theme.EstiloTiempo
import com.artur282.audilibros.ui.theme.coloresAudilibros
import java.io.File
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Tags de la pantalla de búsqueda para los tests instrumentados. */
const val TAG_BUSQUEDA_GUTENBERG = "busqueda-gutenberg"
const val TAG_TEMA_GUTENBERG = "tema-gutenberg"
const val TAG_LISTA_GUTENBERG = "lista-gutenberg"
const val TAG_DESCARGAR_EPUB = "descargar-epub"
const val TAG_CANCELAR_DESCARGA = "cancelar-descarga-gutenberg"
const val TAG_GUARDAR_EN_GUTENBERG = "guardar-en-gutenberg"
const val TAG_CARGAR_MAS = "cargar-mas-gutenberg"

private val ANCHO_MARCA = 56.dp
private const val MIME_GUARDAR_COMO = "application/octet-stream"

/** Idiomas ofrecidos en los chips; `codigo == null` es «Todos». */
private val IDIOMAS = listOf(
    "Español" to "es",
    "Inglés" to "en",
    "Francés" to "fr",
    "Todos" to null,
)

private val ORDENES = listOf(
    "Popular" to OrdenGutendex.POPULAR,
    "A-Z" to OrdenGutendex.TITULO_ASCENDENTE,
    "Z-A" to OrdenGutendex.TITULO_DESCENDENTE,
    "Aleatorio" to OrdenGutendex.ALEATORIO,
)

/**
 * Pantalla de búsqueda en Gutendex (Project Gutenberg): campo con debounce,
 * chips de idioma (español por defecto), filtro de tema, selector de orden,
 * resultados con autores, temas y descargas, botón «Descargar EPUB» o «Sin
 * EPUB», progreso cancelable y «Guardar en…» para colocar la copia donde el
 * usuario quiera (p. ej. `Audiobooks/`, que MediaStore no admite para EPUB).
 *
 * Toda la red es manual y a petición del usuario: buscar, paginar y descargar.
 * El resto de la app sigue funcionando sin conexión.
 */
@Composable
fun PantallaGutenberg(
    viewModel: GutenbergViewModel,
    modifier: Modifier = Modifier,
) {
    val state by viewModel.uiState.collectAsState()
    val context = LocalContext.current
    val alcance = rememberCoroutineScope()
    var aGuardar by remember { mutableStateOf<ArchivoDescargado?>(null) }
    var errorGuardado by remember { mutableStateOf<String?>(null) }

    val guardarComo = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument(MIME_GUARDAR_COMO),
    ) { uri ->
        val archivo = aGuardar
        if (uri != null && archivo != null) {
            alcance.launch {
                val exito = withContext(Dispatchers.IO) {
                    runCatching {
                        context.contentResolver.openOutputStream(uri)?.use { salida ->
                            File(archivo.ruta).inputStream().use { origen ->
                                origen.copyTo(salida)
                            }
                        } ?: error("El destino elegido no tiene salida")
                    }.isSuccess
                }
                if (exito) {
                    errorGuardado = null
                    viewModel.onGuardadoEn()
                } else {
                    errorGuardado = "No se pudo guardar la copia en el destino elegido"
                }
            }
        }
        aGuardar = null
    }

    ContenidoGutenberg(
        state = state,
        errorGuardado = errorGuardado,
        onConsulta = viewModel::onConsulta,
        onTema = viewModel::onTema,
        onIdioma = viewModel::onIdioma,
        onOrden = viewModel::onOrden,
        onBuscar = viewModel::onBuscar,
        onCargarMas = viewModel::onCargarMas,
        onDescargar = viewModel::onDescargar,
        onReintentarDescarga = viewModel::onDescargarSeleccionado,
        onCancelarDescarga = viewModel::onCancelarDescarga,
        onGuardarEn = { archivo ->
            aGuardar = archivo
            guardarComo.launch(archivo.nombre)
        },
        onInformeVisto = viewModel::onInformeVisto,
        onDescartarAviso = {
            errorGuardado = null
            viewModel.onErrorVisto()
        },
        modifier = modifier,
    )
}

/** Parte presentacional: estado inmutable y callbacks, sin ViewModel. */
@Composable
internal fun ContenidoGutenberg(
    state: GutenbergUiState,
    errorGuardado: String? = null,
    onConsulta: (String) -> Unit,
    onTema: (String) -> Unit,
    onIdioma: (String?) -> Unit,
    onOrden: (OrdenGutendex) -> Unit,
    onBuscar: () -> Unit,
    onCargarMas: () -> Unit,
    onDescargar: (LibroGutendex) -> Unit,
    onReintentarDescarga: () -> Unit,
    onCancelarDescarga: () -> Unit,
    onGuardarEn: (ArchivoDescargado) -> Unit,
    onInformeVisto: () -> Unit,
    onDescartarAviso: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val snackbarHostState = remember { SnackbarHostState() }
    val reintentarError = if (state.errorDeDescarga) onReintentarDescarga else onBuscar

    LaunchedEffect(state.error) {
        val mensaje = state.error ?: return@LaunchedEffect
        val resultado = snackbarHostState.showSnackbar(
            message = mensaje,
            actionLabel = "Reintentar",
            withDismissAction = true,
            duration = SnackbarDuration.Long,
        )
        if (resultado == SnackbarResult.ActionPerformed) reintentarError()
    }

    Box(modifier.fillMaxSize()) {
        Column(modifier = Modifier.fillMaxSize()) {
            CabeceraBusqueda(
                state = state,
                onConsulta = onConsulta,
                onTema = onTema,
                onIdioma = onIdioma,
                onOrden = onOrden,
                onBuscar = onBuscar,
            )
            (errorGuardado ?: state.error)?.let { mensaje ->
                AvisoBusqueda(
                    texto = mensaje,
                    esError = true,
                    onDescartar = onDescartarAviso,
                    onReintentar = if (state.error != null) reintentarError else null,
                )
            }
            state.informe?.let { mensaje ->
                AvisoBusqueda(texto = mensaje, esError = false, onDescartar = onInformeVisto)
            }
            state.descargando?.let { progreso ->
                TarjetaProgreso(progreso = progreso, onCancelar = onCancelarDescarga)
            }
            state.archivoDescargado?.let { archivo ->
                FilaGuardarEn(archivo = archivo, onGuardarEn = onGuardarEn)
            }
            ContenidoResultados(
                state = state,
                onCargarMas = onCargarMas,
                onDescargar = onDescargar,
            )
        }
        SnackbarHost(
            hostState = snackbarHostState,
            modifier = Modifier.align(Alignment.BottomCenter),
        )
    }
}

@Composable
private fun CabeceraBusqueda(
    state: GutenbergUiState,
    onConsulta: (String) -> Unit,
    onTema: (String) -> Unit,
    onIdioma: (String?) -> Unit,
    onOrden: (OrdenGutendex) -> Unit,
    onBuscar: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        CampoBusquedaGutenberg(
            consulta = state.consulta,
            buscando = state.buscando,
            onConsulta = onConsulta,
            onBuscar = onBuscar,
            modifier = Modifier
                .fillMaxWidth()
                .testTag(TAG_BUSQUEDA_GUTENBERG),
        )
        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.horizontalScroll(rememberScrollState()),
        ) {
            IDIOMAS.forEach { (etiqueta, codigo) ->
                ChipFiltro(
                    texto = etiqueta,
                    seleccionado = state.idioma == codigo,
                    onClick = { onIdioma(codigo) },
                )
            }
        }
        CampoBusquedaGutenberg(
            consulta = state.tema,
            buscando = false,
            onConsulta = onTema,
            onBuscar = onBuscar,
            placeholder = "Tema (p. ej. novela)",
            iconoBusqueda = R.drawable.ic_menu_book,
            modifier = Modifier
                .fillMaxWidth()
                .testTag(TAG_TEMA_GUTENBERG),
        )
        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.horizontalScroll(rememberScrollState()),
        ) {
            ORDENES.forEach { (etiqueta, orden) ->
                ChipFiltro(
                    texto = etiqueta,
                    seleccionado = state.orden == orden,
                    onClick = { onOrden(orden) },
                )
            }
        }
        Text(
            text = "Dominio público de Project Gutenberg; la red sólo se usa al buscar y descargar.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
    HorizontalDivider()
}

@Composable
private fun CampoBusquedaGutenberg(
    consulta: String,
    buscando: Boolean,
    onConsulta: (String) -> Unit,
    onBuscar: () -> Unit,
    modifier: Modifier = Modifier,
    placeholder: String = "Título o autor",
    iconoBusqueda: Int = R.drawable.ic_search,
) {
    TextField(
        value = consulta,
        onValueChange = onConsulta,
        modifier = modifier,
        placeholder = { Text(placeholder) },
        leadingIcon = {
            Icon(painterResource(iconoBusqueda), contentDescription = null)
        },
        trailingIcon = {
            when {
                buscando -> CircularProgressIndicator(
                    modifier = Modifier.size(18.dp),
                    strokeWidth = 2.dp,
                )

                consulta.isNotEmpty() -> IconButton(onClick = { onConsulta("") }) {
                    Icon(
                        painter = painterResource(R.drawable.ic_close),
                        contentDescription = "Borrar campo",
                    )
                }

                else -> Unit
            }
        },
        singleLine = true,
        shape = CircleShape,
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
        keyboardActions = KeyboardActions(onSearch = { onBuscar() }),
        colors = TextFieldDefaults.colors(
            focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
            unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainer,
            focusedIndicatorColor = MaterialTheme.colorScheme.primary,
            unfocusedIndicatorColor = MaterialTheme.colorScheme.outlineVariant,
            focusedTextColor = MaterialTheme.colorScheme.onSurface,
            unfocusedTextColor = MaterialTheme.colorScheme.onSurface,
        ),
    )
}

@Composable
private fun ContenidoResultados(
    state: GutenbergUiState,
    onCargarMas: () -> Unit,
    onDescargar: (LibroGutendex) -> Unit,
) {
    val filtrosVacios = state.consulta.isBlank() && state.tema.isBlank()
    when {
        state.buscando && state.resultados.isEmpty() -> EsqueletoResultados()

        state.resultados.isEmpty() && filtrosVacios -> EstadoVacio(
            icono = painterResource(R.drawable.ic_explore),
            titulo = "Busca un libro de dominio público",
            texto = "Gutendex reúne los libros de Project Gutenberg. " +
                "Aquí sólo se ofrecen los que tienen EPUB descargable.",
            modifier = Modifier.fillMaxSize(),
        )

        state.resultados.isEmpty() && state.error == null -> EstadoVacio(
            icono = painterResource(R.drawable.ic_search),
            titulo = "Sin resultados",
            texto = "Prueba con otro título, tema u otro idioma.",
            modifier = Modifier.fillMaxSize(),
        )

        state.resultados.isEmpty() -> Unit

        else -> LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .testTag(TAG_LISTA_GUTENBERG),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            items(state.resultados, key = { it.id }) { libro ->
                TarjetaResultado(
                    libro = libro,
                    seleccionado = state.seleccionado?.id == libro.id,
                    habilitado = state.descargando == null,
                    onDescargar = onDescargar,
                )
            }
            if (state.siguiente != null) {
                item(key = "cargar-mas") {
                    FilaCargarMas(
                        cargando = state.cargandoMas,
                        onCargarMas = onCargarMas,
                    )
                }
            }
        }
    }
}

@Composable
private fun FilaCargarMas(cargando: Boolean, onCargarMas: () -> Unit) {
    Box(
        modifier = Modifier.fillMaxWidth(),
        contentAlignment = Alignment.Center,
    ) {
        BotonTonal(
            texto = if (cargando) "Cargando…" else "Cargar más",
            onClick = onCargarMas,
            habilitado = !cargando,
            modifier = Modifier.testTag(TAG_CARGAR_MAS),
        )
    }
}

@Composable
private fun EsqueletoResultados() {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        repeat(3) {
            TarjetaSeccion {
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    BloqueShimmer(
                        modifier = Modifier
                            .width(ANCHO_MARCA)
                            .aspectRatio(2f / 3f),
                    )
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        BloqueShimmer(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(14.dp),
                        )
                        BloqueShimmer(
                            modifier = Modifier
                                .fillMaxWidth(0.6f)
                                .height(12.dp),
                        )
                        BloqueShimmer(
                            modifier = Modifier
                                .width(88.dp)
                                .height(24.dp),
                            shape = CircleShape,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun TarjetaResultado(
    libro: LibroGutendex,
    seleccionado: Boolean,
    habilitado: Boolean,
    onDescargar: (LibroGutendex) -> Unit,
) {
    val descargable = libro.epubUrl != null

    TarjetaSeccion(modifier = Modifier.fillMaxWidth()) {
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            MarcaLibro()
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text(
                    text = libro.titulo,
                    style = MaterialTheme.typography.titleSmall,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = autoresDe(libro),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                temasDe(libro)?.let { temas ->
                    Text(
                        text = temas,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            BadgeEstado(
                texto = if (descargable) "EPUB" else "Sin EPUB",
                color = if (descargable) {
                    MaterialTheme.coloresAudilibros.exito
                } else {
                    MaterialTheme.colorScheme.error
                },
            )
            libro.descargas?.let { descargas ->
                Text(
                    text = "${formatearDescargas(descargas)} descargas",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Spacer(Modifier.weight(1f))
            BotonPrimario(
                texto = if (descargable) "Descargar EPUB" else "Sin EPUB",
                onClick = { onDescargar(libro) },
                habilitado = descargable && habilitado,
                modifier = Modifier.testTag(TAG_DESCARGAR_EPUB),
            )
        }
        if (seleccionado) {
            Text(
                text = "Seleccionado para descargar",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.padding(top = 10.dp),
            )
        }
    }
}

@Composable
private fun MarcaLibro() {
    Surface(
        shape = RoundedCornerShape(8.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        modifier = Modifier
            .width(ANCHO_MARCA)
            .aspectRatio(2f / 3f),
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(
                painter = painterResource(R.drawable.ic_menu_book),
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(24.dp),
            )
        }
    }
}

@Composable
private fun TarjetaProgreso(progreso: ProgresoDeDescarga, onCancelar: () -> Unit) {
    TarjetaSeccion(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 8.dp),
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                text = tituloDeFase(progreso),
                style = MaterialTheme.typography.titleSmall,
            )
            when {
                progreso.fase != FaseDeDescarga.DESCARGANDO ->
                    LinearProgressIndicator(modifier = Modifier.fillMaxWidth())

                progreso.hayTotal -> {
                    BarraProgreso(
                        progreso = avanceDe(progreso),
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Text(
                        text = "${formatearBytes(progreso.bytes)} de " +
                            formatearBytes(progreso.totalBytes),
                        style = EstiloTiempo,
                    )
                }

                else -> {
                    LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                    Text(
                        text = "${formatearBytes(progreso.bytes)} descargados…",
                        style = EstiloTiempo,
                    )
                }
            }
            BotonTonal(
                texto = "Cancelar",
                onClick = onCancelar,
                modifier = Modifier.testTag(TAG_CANCELAR_DESCARGA),
            )
        }
    }
}

private fun avanceDe(progreso: ProgresoDeDescarga): Float =
    (progreso.bytes.toFloat() / progreso.totalBytes.toFloat()).coerceIn(0f, 1f)

private fun tituloDeFase(progreso: ProgresoDeDescarga): String = when (progreso.fase) {
    FaseDeDescarga.DESCARGANDO -> "Descargando «${progreso.titulo}»…"

    FaseDeDescarga.IMPORTANDO -> "Añadiendo «${progreso.titulo}» a la biblioteca…"
}

@Composable
private fun FilaGuardarEn(archivo: ArchivoDescargado, onGuardarEn: (ArchivoDescargado) -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = "Copia descargada: ${archivo.nombre}",
            style = MaterialTheme.typography.bodySmall,
            modifier = Modifier.weight(1f),
        )
        BotonTonal(
            texto = "Guardar en…",
            onClick = { onGuardarEn(archivo) },
            icono = painterResource(R.drawable.ic_open_in_new),
            modifier = Modifier.testTag(TAG_GUARDAR_EN_GUTENBERG),
        )
    }
}

@Composable
private fun AvisoBusqueda(
    texto: String,
    esError: Boolean,
    onDescartar: () -> Unit,
    onReintentar: (() -> Unit)? = null,
) {
    val fondo = if (esError) {
        MaterialTheme.colorScheme.errorContainer
    } else {
        MaterialTheme.colorScheme.secondaryContainer
    }
    val tinta = if (esError) {
        MaterialTheme.colorScheme.onErrorContainer
    } else {
        MaterialTheme.colorScheme.onSecondaryContainer
    }
    Surface(
        shape = RoundedCornerShape(RadioTarjeta),
        color = fondo,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 4.dp),
    ) {
        Row(
            modifier = Modifier.padding(start = 12.dp, top = 4.dp, bottom = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                painter = painterResource(
                    if (esError) R.drawable.ic_warning else R.drawable.ic_info,
                ),
                contentDescription = null,
                tint = tinta,
                modifier = Modifier.size(18.dp),
            )
            Spacer(Modifier.width(8.dp))
            Text(
                text = texto,
                style = MaterialTheme.typography.bodySmall,
                color = tinta,
                modifier = Modifier.weight(1f),
            )
            onReintentar?.let { reintentar ->
                TextButton(onClick = reintentar) { Text("Reintentar") }
            }
            TextButton(onClick = onDescartar) { Text("Cerrar") }
        }
    }
}

private fun formatearBytes(bytes: Long): String = when {
    bytes < 0 -> "?"
    bytes < 1024 -> "$bytes B"
    bytes < 1024 * 1024 -> String.format(Locale.getDefault(), "%.1f KB", bytes / 1024.0)
    else -> String.format(Locale.getDefault(), "%.1f MB", bytes / (1024.0 * 1024.0))
}
