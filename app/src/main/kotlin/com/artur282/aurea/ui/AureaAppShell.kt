package com.artur282.aurea.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavBackStackEntry
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.artur282.aurea.AureaApp
import com.artur282.aurea.R
import com.artur282.aurea.almacenamiento.AlmacenamientoViewModel
import com.artur282.aurea.almacenamiento.PantallaAlmacenamiento
import com.artur282.aurea.biblioteca.BibliotecaViewModel
import com.artur282.aurea.biblioteca.DetalleLibroViewModel
import com.artur282.aurea.biblioteca.EditarMetadatosViewModel
import com.artur282.aurea.biblioteca.PantallaBiblioteca
import com.artur282.aurea.biblioteca.PantallaDetalleLibro
import com.artur282.aurea.colecciones.ColeccionesViewModel
import com.artur282.aurea.colecciones.PantallaColecciones
import com.artur282.aurea.conversion.ColaGlobalViewModel
import com.artur282.aurea.conversion.PantallaColaGlobal
import com.artur282.aurea.conversion.PantallaConversion
import com.artur282.aurea.data.BookSort
import com.artur282.aurea.data.LibraryFilter
import com.artur282.aurea.data.settings.AjustesDeAudio
import com.artur282.aurea.data.settings.AjustesDeLectura
import com.artur282.aurea.data.settings.AjustesDeReproduccion
import com.artur282.aurea.data.settings.ThemeMode
import com.artur282.aurea.diagnostico.DiagnosticoViewModel
import com.artur282.aurea.diagnostico.PantallaDiagnostico
import com.artur282.aurea.estadisticas.EstadisticasViewModel
import com.artur282.aurea.estadisticas.PantallaEstadisticas
import com.artur282.aurea.ui.kit.FileteTinta
import com.artur282.aurea.ui.kit.TrazoTinta
import com.artur282.aurea.ui.theme.coloresAurea
import com.artur282.aurea.lector.LectorViewModel
import com.artur282.aurea.lector.PantallaLector
import com.artur282.aurea.playback.PlayerUiState
import com.artur282.aurea.player.MarcadoresViewModel
import com.artur282.aurea.player.PantallaReproductor
import com.artur282.aurea.player.ReadAlongViewModel
import com.artur282.aurea.player.ReproductorViewModel
import com.artur282.aurea.ui.ajustes.DiccionarioViewModel
import com.artur282.aurea.ui.ajustes.PantallaAjustes
import com.artur282.aurea.ui.ajustes.PantallaDiccionario
import com.artur282.aurea.voz.PantallaVoces
import com.artur282.aurea.voz.PantallaVoz
import com.artur282.aurea.voz.VocesViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Destino del shell. `bookId` viaja como argumento de ruta. */
sealed interface Ruta {
    data object Biblioteca : Ruta
    data class Detalle(val bookId: String) : Ruta

    /**
     * Reproductor de [bookId]; [chapterIndex]/[positionMs] son un inicio
     * explícito (p. ej. un marcador del detalle) y `null` deja reanudar desde
     * `progress`.
     */
    data class Reproductor(
        val bookId: String,
        val chapterIndex: Int? = null,
        val positionMs: Long? = null,
    ) : Ruta

    data object Voces : Ruta
    data object Cola : Ruta
    data object Estadisticas : Ruta
    data object Diagnostico : Ruta
    data object Ajustes : Ruta
    data object Diccionario : Ruta
    data object Almacenamiento : Ruta
    data object VozAvanzado : Ruta
    data object ConversionAvanzado : Ruta

    /** Colecciones, etiquetas y series (fase 8, pantalla nueva). */
    data object Colecciones : Ruta

    /**
     * Modo lectura de [bookId]; [chapterIndex] es un inicio explícito y `null`
     * deja que el ViewModel use `progress` o el capítulo 0.
     */
    data class Lector(val bookId: String, val chapterIndex: Int? = null) : Ruta
}

/**
 * Shell de la app: barra superior con wordmark, búsqueda y atrás; barra
 * inferior con **Biblioteca · Conversión · Voces · Ajustes** sólo en las rutas
 * de nivel superior; menú ⋮ para las pantallas secundarias (Colecciones,
 * Estadísticas, Diagnóstico); y mini-player persistente salvo en el propio
 * reproductor. Las pantallas de depuración de fases 2–3 viven en
 * Ajustes → Avanzado (Voz se enlaza también desde «Probar voz» del catálogo).
 * Detalle, reproductor y lector esconden la barra inferior para no robarles
 * alto ni competir con su propio «atrás».
 */
@Composable
fun AureaAppShell(
    themeMode: ThemeMode,
    onThemeModeChange: (ThemeMode) -> Unit,
    modifier: Modifier = Modifier,
) {
    val navController = rememberNavController()
    val entradaActual by navController.currentBackStackEntryAsState()
    val app = LocalContext.current.applicationContext as AureaApp
    var buscandoBiblioteca by rememberSaveable { mutableStateOf(false) }
    // La Biblioteca se crea en el shell para que la X del top bar pueda limpiar
    // la consulta además de ocultar el campo: si sólo se ocultara, la rejilla
    // quedaría filtrada sin forma visible de corregirla.
    val biblioteca: BibliotecaViewModel = viewModel(factory = BibliotecaViewModel.factory(app))
    var tituloDeDetalle by remember { mutableStateOf<String?>(null) }
    val rutaActual = entradaActual?.destination?.route

    BackHandler(enabled = buscandoBiblioteca) {
        biblioteca.onQuery("")
        buscandoBiblioteca = false
    }
    LaunchedEffect(rutaActual) {
        if (rutaActual != Rutas.DETALLE) tituloDeDetalle = null
    }

    Scaffold(
        modifier = modifier,
        topBar = {
            val esBiblioteca = rutaActual == Rutas.BIBLIOTECA
            BarraSuperior(
                titulo = if (rutaActual == Rutas.DETALLE) {
                    tituloDeDetalle ?: tituloDe(rutaActual)
                } else {
                    tituloDe(rutaActual)
                },
                esBiblioteca = esBiblioteca,
                buscando = buscandoBiblioteca,
                mostrarMenu = mostrarMenuSecundario(rutaActual),
                hayAtras = mostrarBotonAtras(
                    ruta = rutaActual,
                    hayPila = navController.previousBackStackEntry != null,
                ),
                onAlternarBusqueda = {
                    if (buscandoBiblioteca) biblioteca.onQuery("")
                    buscandoBiblioteca = !buscandoBiblioteca
                },
                onAtras = { navController.navigateUp() },
                onEstadisticas = { navController.ir(Ruta.Estadisticas) },
                onDiagnostico = { navController.ir(Ruta.Diagnostico) },
                onColecciones = { navController.ir(Ruta.Colecciones) },
            )
        },
        bottomBar = {
            val ruta = entradaActual?.destination?.route
            val conBarra = mostrarBarraNavegacion(ruta)
            val conMiniPlayer = ruta != Rutas.REPRODUCTOR
            if (conMiniPlayer || conBarra) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        // La barra inferior consume el inset de navegación por sí
                        // misma; sin ella, el contenedor se lo deja al mini-player.
                        // Scaffold mide esta columna y reserva su alto exacto en el
                        // padding que recibe el NavHost.
                        .then(if (conBarra) Modifier else Modifier.navigationBarsPadding()),
                ) {
                    if (conMiniPlayer) {
                        // Scaffold subcompone este slot: la conexión se lee acá para
                        // que reaccione al abrirse el reproductor sin recomponer todo
                        // el shell. Sólo existe si el reproductor se abrió alguna vez;
                        // el shell no la crea por pintar el mini-player.
                        val conexion = app.playbackConnectionIfStarted
                        val estadoReproductor: PlayerUiState = if (conexion != null) {
                            conexion.state.collectAsState().value
                        } else {
                            PlayerUiState()
                        }
                        val tituloLibro by produceState<String?>(null, estadoReproductor.bookId) {
                            value = estadoReproductor.bookId?.let { app.books.find(it)?.title }
                        }
                        val portadaLibro by produceState<String?>(null, estadoReproductor.bookId) {
                            value = estadoReproductor.bookId?.let { app.books.find(it)?.coverPath }
                        }
                        MiniPlayer(
                            state = estadoReproductor,
                            bookTitle = tituloLibro,
                            coverPath = portadaLibro,
                            onClick = {
                                estadoReproductor.bookId?.let {
                                    navController.ir(Ruta.Reproductor(it))
                                }
                            },
                            onToggle = { conexion?.toggle() },
                            onCerrar = { conexion?.stop() },
                        )
                    }
                    if (conBarra) {
                        BarraNavegacion(
                            rutaActual = ruta,
                            onNavegar = navController::irAPestana,
                        )
                    }
                }
            }
        },
    ) { padding ->
        NavHost(
            navController = navController,
            startDestination = Rutas.BIBLIOTECA,
            modifier = Modifier.padding(padding),
        ) {
            composable(Rutas.BIBLIOTECA) {
                PantallaBiblioteca(
                    viewModel = biblioteca,
                    onAbrirDetalle = { id -> navController.ir(Ruta.Detalle(id)) },
                    onReproducir = { id -> navController.ir(Ruta.Reproductor(id)) },
                    buscadorVisible = buscandoBiblioteca,
                    onCerrarBuscador = { buscandoBiblioteca = false },
                )
            }
            composable(Rutas.DETALLE) { entrada ->
                val app = LocalContext.current.applicationContext as AureaApp
                val bookId = entrada.bookId()
                val titulo by produceState<String?>(null, bookId) {
                    value = app.books.find(bookId)?.title
                }
                LaunchedEffect(titulo) {
                    if (titulo != null) tituloDeDetalle = titulo
                }
                val detalle: DetalleLibroViewModel =
                    viewModel(factory = DetalleLibroViewModel.factory(app, bookId))
                val editar: EditarMetadatosViewModel =
                    viewModel(factory = EditarMetadatosViewModel.factory(app, bookId))
                val marcadores by app.bookmarks.observeForBook(bookId)
                    .collectAsState(initial = emptyList())
                val alcance = rememberCoroutineScope()
                PantallaDetalleLibro(
                    viewModel = detalle,
                    editar = editar,
                    marcadores = marcadores,
                    onBorrarMarcador = { id -> alcance.launch { app.bookmarks.delete(id) } },
                    onActualizarNota = { id, nota ->
                        alcance.launch { app.bookmarks.updateNote(id, nota) }
                    },
                    onVolver = { navController.navigateUp() },
                    onReproducir = { navController.ir(Ruta.Reproductor(bookId)) },
                    onLeer = { navController.ir(Ruta.Lector(bookId)) },
                    onAbrirMarcador = { marcador ->
                        navController.ir(
                            Ruta.Reproductor(
                                bookId = bookId,
                                chapterIndex = marcador.chapterIndex,
                                positionMs = marcador.positionMs,
                            ),
                        )
                    },
                )
            }
            composable(
                route = Rutas.REPRODUCTOR,
                arguments = listOf(
                    navArgument(Rutas.ARG_CAPITULO) {
                        type = NavType.IntType
                        defaultValue = SIN_CAPITULO
                    },
                    navArgument(Rutas.ARG_POSICION) {
                        type = NavType.LongType
                        defaultValue = SIN_POSICION
                    },
                ),
            ) { entrada ->
                val app = LocalContext.current.applicationContext as AureaApp
                val bookId = entrada.bookId()
                val reproductor: ReproductorViewModel = viewModel(
                    factory = ReproductorViewModel.factory(
                        app = app,
                        bookId = bookId,
                        capituloInicial = entrada.capituloInicial(),
                        posicionInicial = entrada.posicionInicial(),
                    ),
                )
                val readAlong: ReadAlongViewModel =
                    viewModel(factory = ReadAlongViewModel.factory(app, bookId))
                val marcadores: MarcadoresViewModel =
                    viewModel(factory = MarcadoresViewModel.factory(app, bookId))
                PantallaReproductor(
                    viewModel = reproductor,
                    readAlong = readAlong,
                    marcadores = marcadores,
                )
            }
            composable(
                route = Rutas.LECTOR,
                arguments = listOf(
                    navArgument(Rutas.ARG_CAPITULO) {
                        type = NavType.IntType
                        defaultValue = SIN_CAPITULO
                    },
                ),
            ) { entrada ->
                val app = LocalContext.current.applicationContext as AureaApp
                val bookId = entrada.bookId()
                val lector: LectorViewModel = viewModel(
                    factory = LectorViewModel.factory(
                        app = app,
                        bookId = bookId,
                        capituloInicial = entrada.capituloInicial(),
                    ),
                )
                PantallaLector(viewModel = lector)
            }
            composable(Rutas.VOCES) {
                val app = LocalContext.current.applicationContext as AureaApp
                val voces: VocesViewModel = viewModel(factory = VocesViewModel.factory(app))
                PantallaVoces(
                    viewModel = voces,
                )
            }
            composable(Rutas.COLA) {
                val app = LocalContext.current.applicationContext as AureaApp
                val cola: ColaGlobalViewModel = viewModel(factory = ColaGlobalViewModel.factory(app))
                PantallaColaGlobal(
                    viewModel = cola,
                    onIrABiblioteca = { navController.ir(Ruta.Biblioteca) },
                )
            }
            composable(Rutas.AJUSTES) {
                val app = LocalContext.current.applicationContext as AureaApp
                val alcance = rememberCoroutineScope()
                val efectos by app.effectsState.collectAsState()
                val saltarSilencios by app.settings.saltarSilencios
                    .collectAsState(initial = AjustesDeAudio.SALTAR_SILENCIOS_POR_DEFECTO)
                val ecualizadorActivo by app.settings.ecualizadorActivo
                    .collectAsState(initial = AjustesDeAudio.ECUALIZADOR_ACTIVO_POR_DEFECTO)
                val bassBoost by app.settings.bassBoost
                    .collectAsState(initial = AjustesDeAudio.BASS_POR_DEFECTO)
                val tamanoTextoSp by app.settings.tamanoTextoSp
                    .collectAsState(initial = AjustesDeLectura.TAMANO_POR_DEFECTO)
                val interlineado by app.settings.interlineado
                    .collectAsState(initial = AjustesDeLectura.INTERLINEADO_POR_DEFECTO)
                val velocidadPorDefecto by app.settings.velocidadPorDefecto
                    .collectAsState(initial = AjustesDeReproduccion.VELOCIDAD_POR_DEFECTO)
                val rebobinadoSegundos by app.settings.rebobinadoSegundos
                    .collectAsState(initial = AjustesDeReproduccion.REBOBINADO_POR_DEFECTO)
                val dobleToqueBluetooth by app.settings.dobleToqueBluetooth
                    .collectAsState(initial = AjustesDeReproduccion.DOBLE_TOQUE_POR_DEFECTO)
                PantallaAjustes(
                    themeMode = themeMode,
                    onThemeModeChange = onThemeModeChange,
                    saltarSilencios = saltarSilencios,
                    onSaltarSilenciosChange = { activo ->
                        alcance.launch { app.settings.setSaltarSilencios(activo) }
                    },
                    efectos = efectos,
                    ecualizadorActivo = ecualizadorActivo,
                    onEcualizadorActivoChange = { activo ->
                        alcance.launch { app.settings.setEcualizadorActivo(activo) }
                    },
                    onEcualizadorPresetChange = { indice ->
                        alcance.launch { app.settings.setEcualizadorPreset(indice) }
                    },
                    bassPercent = bassBoost,
                    onBassPercentChange = { valor ->
                        alcance.launch { app.settings.setBassBoost(valor) }
                    },
                    tamanoTextoSp = tamanoTextoSp,
                    onTamanoTextoChange = { sp ->
                        alcance.launch { app.settings.setTamanoTextoSp(sp) }
                    },
                    interlineado = interlineado,
                    onInterlineadoChange = { valor ->
                        alcance.launch { app.settings.setInterlineado(valor) }
                    },
                    velocidadPorDefecto = velocidadPorDefecto,
                    onVelocidadPorDefectoChange = { velocidad ->
                        alcance.launch { app.settings.setVelocidadPorDefecto(velocidad) }
                    },
                    rebobinadoSegundos = rebobinadoSegundos,
                    onRebobinadoSegundosChange = { segundos ->
                        alcance.launch { app.settings.setRebobinadoSegundos(segundos) }
                    },
                    dobleToqueBluetooth = dobleToqueBluetooth,
                    onDobleToqueBluetoothChange = { activo ->
                        alcance.launch { app.settings.setDobleToqueBluetooth(activo) }
                    },
                    onAbrirDiccionario = { navController.ir(Ruta.Diccionario) },
                    onAbrirAlmacenamiento = { navController.ir(Ruta.Almacenamiento) },
                    onRepetirOnboarding = {
                        alcance.launch {
                            app.settings.setPrimerArranqueCompletado(false)
                        }
                    },
                    onBorrarTodosLosDatos = {
                        alcance.launch {
                            // El controller de Media3 vive en el hilo principal;
                            // el borrado de ficheros y filas va a IO.
                            app.playbackConnectionIfStarted?.stop()
                            withContext(Dispatchers.IO) {
                                val filas = app.books.observeLibrary(
                                    sort = BookSort.RECENT,
                                    filter = LibraryFilter.TODOS,
                                    query = null,
                                ).first()
                                filas.forEach { fila ->
                                    val book = fila.book
                                    app.conversionQueue.cancelBook(book.id)
                                    app.bookDataCleaner.delete(book)
                                    app.books.delete(book.id)
                                }
                            }
                        }
                    },
                )
            }
            composable(Rutas.ALMACENAMIENTO) {
                val app = LocalContext.current.applicationContext as AureaApp
                val almacenamiento: AlmacenamientoViewModel =
                    viewModel(factory = AlmacenamientoViewModel.factory(app))
                PantallaAlmacenamiento(viewModel = almacenamiento)
            }
            composable(Rutas.DICCIONARIO) {
                val app = LocalContext.current.applicationContext as AureaApp
                val diccionario: DiccionarioViewModel =
                    viewModel(factory = DiccionarioViewModel.factory(app))
                PantallaDiccionario(viewModel = diccionario)
            }
            composable(Rutas.ESTADISTICAS) {
                val app = LocalContext.current.applicationContext as AureaApp
                val estadisticas: EstadisticasViewModel =
                    viewModel(factory = EstadisticasViewModel.factory(app))
                PantallaEstadisticas(viewModel = estadisticas)
            }
            composable(Rutas.DIAGNOSTICO) {
                val app = LocalContext.current.applicationContext as AureaApp
                val diagnostico: DiagnosticoViewModel =
                    viewModel(factory = DiagnosticoViewModel.factory(app))
                PantallaDiagnostico(viewModel = diagnostico)
            }
            composable(Rutas.COLECCIONES) {
                val app = LocalContext.current.applicationContext as AureaApp
                val colecciones: ColeccionesViewModel =
                    viewModel(factory = ColeccionesViewModel.factory(app))
                PantallaColecciones(viewModel = colecciones)
            }
            composable(Rutas.VOZ) {
                PantallaVoz()
            }
            composable(Rutas.CONVERSION) {
                PantallaConversion()
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun BarraSuperior(
    titulo: String,
    esBiblioteca: Boolean,
    buscando: Boolean,
    mostrarMenu: Boolean,
    hayAtras: Boolean,
    onAlternarBusqueda: () -> Unit,
    onAtras: () -> Unit,
    onEstadisticas: () -> Unit,
    onDiagnostico: () -> Unit,
    onColecciones: () -> Unit,
) {
    var menuAbierto by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.surface)
            .statusBarsPadding(),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(62.dp)
                .padding(horizontal = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (hayAtras) {
                BotonDeBarra(
                    icono = R.drawable.ic_arrow_back,
                    descripcion = "Volver",
                    onClick = onAtras,
                )
                Spacer(Modifier.width(10.dp))
            }
            if (esBiblioteca) {
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.Bottom,
                ) {
                    Text(
                        text = "áurea",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.ExtraBold,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Text(
                        text = ".",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.ExtraBold,
                        color = MaterialTheme.colorScheme.secondary,
                    )
                }
                BotonDeBarra(
                    icono = if (buscando) R.drawable.ic_close else R.drawable.ic_search,
                    descripcion = if (buscando) "Cerrar búsqueda" else "Buscar",
                    onClick = onAlternarBusqueda,
                )
                Spacer(Modifier.width(8.dp))
            } else {
                Text(
                    text = titulo,
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
            }
            if (mostrarMenu) {
                Box {
                    BotonDeBarra(
                        icono = R.drawable.ic_more_vert,
                        descripcion = "Más opciones",
                        onClick = { menuAbierto = true },
                    )
                    DropdownMenu(expanded = menuAbierto, onDismissRequest = { menuAbierto = false }) {
                        // Voces, Conversión y Ajustes viven en la barra inferior:
                        // el menú queda para lo que no es pestaña.
                        OpcionDeMenu("Colecciones y etiquetas", onColecciones) { menuAbierto = false }
                        OpcionDeMenu("Estadísticas", onEstadisticas) { menuAbierto = false }
                        OpcionDeMenu("Diagnóstico", onDiagnostico) { menuAbierto = false }
                    }
                }
            }
        }
        FileteTinta()
    }
}

@Composable
private fun BotonDeBarra(
    icono: Int,
    descripcion: String,
    onClick: () -> Unit,
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(8.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = androidx.compose.foundation.BorderStroke(TrazoTinta, MaterialTheme.coloresAurea.borde),
        modifier = Modifier.size(48.dp),
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(
                painter = painterResource(icono),
                contentDescription = descripcion,
                tint = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.size(20.dp),
            )
        }
    }
}

@Composable
private fun OpcionDeMenu(
    texto: String,
    accion: () -> Unit,
    cerrar: () -> Unit,
) {
    DropdownMenuItem(
        text = { Text(texto) },
        onClick = {
            cerrar()
            accion()
        },
    )
}

/** Tag de la barra inferior para los tests instrumentados. */
const val TAG_BARRA_NAVEGACION = "barra-navegacion"

/**
 * La barra inferior sólo existe en los cuatro destinos de nivel superior:
 * Biblioteca, Conversión, Voces y Ajustes. Detalle, reproductor, lector y las
 * pantallas secundarias la ocultan. Función pura para probarla en JVM.
 */
internal fun mostrarBarraNavegacion(ruta: String?): Boolean =
    DestinoBarra.entries.any { destino -> Rutas.cadenaDe(destino.destino) == ruta }

/**
 * En las pestañas de nivel superior el «atrás» del sistema vuelve a la
 * Biblioteca, pero la barra no debe mostrar una flecha que compita con la
 * barra inferior. Sí se muestra en detalle, reproductor, lector y secundarias.
 */
internal fun mostrarBotonAtras(ruta: String?, hayPila: Boolean): Boolean =
    hayPila && !mostrarBarraNavegacion(ruta)

/**
 * El menú ⋮ lleva a Colecciones, Estadísticas y Diagnóstico: en el reproductor
 * y en el lector sacaría al usuario de su tarea, y en Ajustes duplica la
 * navegación que ya está en pantalla.
 */
internal fun mostrarMenuSecundario(ruta: String?): Boolean =
    ruta != Rutas.REPRODUCTOR && ruta != Rutas.LECTOR && ruta != Rutas.AJUSTES

/** Destinos de la barra inferior y la ruta de nivel superior que activan cada uno. */
private enum class DestinoBarra(
    val destino: Ruta,
    val etiqueta: String,
    val icono: Int,
) {
    Biblioteca(Ruta.Biblioteca, "Biblioteca", R.drawable.ic_local_library),
    Conversion(Ruta.Cola, "Cola", R.drawable.ic_hourglass_top),
    Voces(Ruta.Voces, "Voces", R.drawable.ic_record_voice_over),
    Ajustes(Ruta.Ajustes, "Ajustes", R.drawable.ic_settings),
}

/**
 * Barra inferior de la dirección Papel: filete de tinta sobre una
 * `NavigationBar` tintada con la paleta de la app. La barra consume el inset
 * de navegación por sí misma, por eso el mini-player ya no lo pinta.
 */
@Composable
private fun BarraNavegacion(
    rutaActual: String?,
    onNavegar: (Ruta) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.surfaceContainerLow)
            .testTag(TAG_BARRA_NAVEGACION),
    ) {
        FileteTinta()
        NavigationBar(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
            tonalElevation = 0.dp,
            modifier = Modifier.fillMaxWidth(),
        ) {
            DestinoBarra.entries.forEach { destino ->
                NavigationBarItem(
                    selected = Rutas.cadenaDe(destino.destino) == rutaActual,
                    onClick = { onNavegar(destino.destino) },
                    icon = {
                        Icon(
                            painter = painterResource(destino.icono),
                            contentDescription = null,
                            modifier = Modifier.size(22.dp),
                        )
                    },
                    label = { Text(destino.etiqueta) },
                    colors = NavigationBarItemDefaults.colors(
                        selectedIconColor = MaterialTheme.colorScheme.onPrimaryContainer,
                        selectedTextColor = MaterialTheme.colorScheme.primary,
                        indicatorColor = MaterialTheme.colorScheme.primaryContainer,
                        unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                        unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant,
                    ),
                )
            }
        }
    }
}

/**
 * Cambio de pestaña: cada destino de nivel superior guarda su pila y la
 * recupera al volver, y nunca se apila dos veces. La pila se ancla en el
 * inicio (Biblioteca), como pide el patrón de barra inferior.
 */
private fun NavHostController.irAPestana(ruta: Ruta) {
    val destino = Rutas.cadenaDe(ruta)
    // Re-tocar la pestaña activa no debe recrear su entrada ni su ViewModel.
    if (currentDestination?.route == destino) return
    navigate(destino) {
        popUpTo(graph.findStartDestination().id) { saveState = true }
        launchSingleTop = true
        restoreState = true
    }
}

private fun NavHostController.ir(ruta: Ruta) {
    navigate(Rutas.cadenaDe(ruta)) { launchSingleTop = true }
}

private fun NavBackStackEntry.bookId(): String =
    arguments?.getString(Rutas.ARG_BOOK_ID).orEmpty()

private fun NavBackStackEntry.capituloInicial(): Int? =
    arguments?.getInt(Rutas.ARG_CAPITULO)?.takeIf { it >= 0 }

private fun NavBackStackEntry.posicionInicial(): Long? =
    arguments?.getLong(Rutas.ARG_POSICION)?.takeIf { it >= 0 }

private fun tituloDe(ruta: String?): String = when (ruta) {
    Rutas.DETALLE -> "Detalle"
    Rutas.REPRODUCTOR -> "Reproductor"
    Rutas.LECTOR -> "Lectura"
    Rutas.VOCES -> "Voces"
    Rutas.COLA -> "Cola de conversión"
    Rutas.ESTADISTICAS -> "Estadísticas"
    Rutas.DIAGNOSTICO -> "Diagnóstico"
    Rutas.AJUSTES -> "Ajustes"
    Rutas.DICCIONARIO -> "Diccionario"
    Rutas.ALMACENAMIENTO -> "Almacenamiento"
    Rutas.VOZ -> "Voz"
    Rutas.CONVERSION -> "Conversión"
    Rutas.COLECCIONES -> "Colecciones"
    else -> "Biblioteca"
}

/**
 * Rutas del shell. Internas para que los tests JVM puedan contrastar la
 * visibilidad de la barra inferior sin duplicar literales.
 */
internal object Rutas {
    const val BIBLIOTECA = "biblioteca"
    const val DETALLE = "libro/{bookId}"
    const val REPRODUCTOR = "reproducir/{bookId}?capitulo={capitulo}&posicion={posicion}"
    const val LECTOR = "leer/{bookId}?capitulo={capitulo}"
    const val VOCES = "voces"
    const val COLA = "cola"
    const val ESTADISTICAS = "estadisticas"
    const val DIAGNOSTICO = "diagnostico"
    const val AJUSTES = "ajustes"
    const val DICCIONARIO = "ajustes/diccionario"
    const val ALMACENAMIENTO = "ajustes/almacenamiento"
    const val VOZ = "avanzado/voz"
    const val CONVERSION = "avanzado/conversion"
    const val COLECCIONES = "colecciones"
    const val ARG_BOOK_ID = "bookId"
    const val ARG_CAPITULO = "capitulo"
    const val ARG_POSICION = "posicion"

    fun cadenaDe(ruta: Ruta): String = when (ruta) {
        Ruta.Biblioteca -> BIBLIOTECA
        is Ruta.Detalle -> "libro/${ruta.bookId}"
        is Ruta.Reproductor -> cadenaReproductor(ruta)
        is Ruta.Lector -> cadenaLector(ruta)
        Ruta.Voces -> VOCES
        Ruta.Cola -> COLA
        Ruta.Estadisticas -> ESTADISTICAS
        Ruta.Diagnostico -> DIAGNOSTICO
        Ruta.Ajustes -> AJUSTES
        Ruta.Diccionario -> DICCIONARIO
        Ruta.Almacenamiento -> ALMACENAMIENTO
        Ruta.VozAvanzado -> VOZ
        Ruta.ConversionAvanzado -> CONVERSION
        Ruta.Colecciones -> COLECCIONES
    }

    private fun cadenaReproductor(ruta: Ruta.Reproductor): String {
        val parametros = listOfNotNull(
            ruta.chapterIndex?.let { "$ARG_CAPITULO=$it" },
            ruta.positionMs?.let { "$ARG_POSICION=$it" },
        )
        val base = "reproducir/${ruta.bookId}"
        return if (parametros.isEmpty()) base else "$base?${parametros.joinToString("&")}"
    }

    private fun cadenaLector(ruta: Ruta.Lector): String {
        val base = "leer/${ruta.bookId}"
        return ruta.chapterIndex?.let { "$base?$ARG_CAPITULO=$it" } ?: base
    }
}

/** Valores por defecto de los argumentos opcionales de la ruta del reproductor. */
private const val SIN_CAPITULO = -1
private const val SIN_POSICION = -1L
