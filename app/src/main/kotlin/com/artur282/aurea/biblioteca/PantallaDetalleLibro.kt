package com.artur282.aurea.biblioteca

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.artur282.aurea.R
import com.artur282.aurea.almacenamiento.M4bChapter
import com.artur282.aurea.almacenamiento.M4bExportResult
import com.artur282.aurea.almacenamiento.M4bExporter
import com.artur282.aurea.almacenamiento.M4bProgress
import com.artur282.aurea.almacenamiento.M4bRequest
import com.artur282.aurea.almacenamiento.bookAudioDir
import com.artur282.aurea.almacenamiento.chapterAudioFile
import com.artur282.aurea.almacenamiento.nombreSeguroParaMediaStore
import com.artur282.aurea.conversion.ConversionStorage
import com.artur282.aurea.data.BookEntity
import com.artur282.aurea.data.BookFormat
import com.artur282.aurea.data.BookmarkEntity
import com.artur282.aurea.data.JobState
import com.artur282.aurea.data.ProgressEntity
import com.artur282.aurea.data.VoiceEntity
import com.artur282.aurea.voz.etiquetaHablante
import com.artur282.aurea.player.ListaMarcadores
import com.artur282.aurea.player.formatearTiempo
import com.artur282.aurea.ui.kit.AccionIcono
import com.artur282.aurea.ui.kit.BadgeEstado
import com.artur282.aurea.ui.kit.BarraProgreso
import com.artur282.aurea.ui.kit.BloqueShimmer
import com.artur282.aurea.ui.kit.BotonContorno
import com.artur282.aurea.ui.kit.BotonPrimario
import com.artur282.aurea.ui.kit.BotonTonal
import com.artur282.aurea.ui.kit.CabeceraSeccion
import com.artur282.aurea.ui.kit.EstadoVacio
import com.artur282.aurea.ui.kit.HojaBase
import com.artur282.aurea.ui.kit.PortadaLibro
import com.artur282.aurea.ui.kit.RadioTarjeta
import com.artur282.aurea.ui.kit.Sello
import com.artur282.aurea.ui.kit.TarjetaSeccion
import com.artur282.aurea.ui.kit.TrazoTinta
import com.artur282.aurea.ui.theme.AureaTheme
import com.artur282.aurea.ui.theme.EstiloItalica
import com.artur282.aurea.ui.theme.coloresAurea
import com.artur282.aurea.ui.theme.sombraDura
import com.artur282.aurea.voz.EstadoProvisionalVoz
import com.artur282.aurea.voz.VoiceResolver
import com.artur282.aurea.voz.preview.EstadoDeMuestra
import com.artur282.aurea.voz.preview.SeleccionDeMuestra
import com.artur282.aurea.voz.preview.VoicePreview
import java.io.File
import kotlin.math.roundToInt
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.isActive
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Tag de la pantalla de detalle para los tests instrumentados. */
const val TAG_DETALLE_LIBRO = "detalle-libro"

/** MIME del selector SAF al guardar una copia del origen. */
private const val MIME_COPIA = "application/octet-stream"

/** MIME del selector SAF al exportar el audiolibro único. */
private const val MIME_M4B = "audio/mp4"

/** Ancho de la portada del detalle (2:3, como en la rejilla). */
private val ANCHO_PORTADA = 160.dp

/**
 * Pantalla de detalle: portada, metadatos, acciones (Anclar · Voz · Marcadores ·
 * Editar · Más), la lista de capítulos con su estado real de conversión y la
 * hoja de marcadores del libro.
 *
 * El estado vive en [DetalleLibroViewModel] y [EditarMetadatosViewModel]; aquí
 * sólo se cablean la hoja de edición, el selector de voz, la confirmación de
 * borrado y la lista de marcadores (datos y callbacks, sin ViewModel propio para
 * no enganchar el reproductor desde el detalle). El botón principal reanuda por
 * donde iba (`progress`) y los marcadores abren el reproductor en su capítulo y
 * posición exactos.
 */
@Composable
fun PantallaDetalleLibro(
    viewModel: DetalleLibroViewModel,
    editar: EditarMetadatosViewModel,
    marcadores: List<BookmarkEntity>,
    onBorrarMarcador: (Long) -> Unit,
    onActualizarNota: (Long, String?) -> Unit,
    onVolver: () -> Unit,
    onReproducir: () -> Unit,
    onAbrirMarcador: (BookmarkEntity) -> Unit,
    onLeer: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val state by viewModel.uiState.collectAsState()
    val app = LocalContext.current.applicationContext as com.artur282.aurea.AureaApp
    val estadoVoz by app.provisionamientoDeVoz.estado.collectAsState()
    val estadoEdicion by editar.uiState.collectAsState()
    val muestraDeVoz = remember { VoicePreview() }
    val estadoDeMuestra by muestraDeVoz.estado.collectAsState()
    var preparandoMuestra by remember { mutableStateOf(false) }
    var trabajoDeMuestra by remember { mutableStateOf<Job?>(null) }
    var mensajeDeMuestra by remember { mutableStateOf<String?>(null) }
    val vozLista = estadoVoz is EstadoProvisionalVoz.Instalada
    val hayVozParaMuestra = remember(app, vozLista) { VoiceResolver.resolve(app) != null }
    DisposableEffect(muestraDeVoz) {
        onDispose {
            trabajoDeMuestra?.cancel()
            muestraDeVoz.close()
        }
    }
    var editando by rememberSaveable { mutableStateOf(false) }
    var eligiendoVoz by rememberSaveable { mutableStateOf(false) }
    var confirmandoBorrado by rememberSaveable { mutableStateOf(false) }
    var viendoMarcadores by rememberSaveable { mutableStateOf(false) }
    val context = LocalContext.current
    val alcance = rememberCoroutineScope()
    var rutaACopiar by remember { mutableStateOf<String?>(null) }
    var mensajeCopia by remember { mutableStateOf<String?>(null) }
    var peticionM4b by remember { mutableStateOf<M4bRequest?>(null) }
    var exportandoM4b by remember { mutableStateOf(false) }
    var progresoM4b by remember { mutableStateOf<M4bProgress?>(null) }
    var mensajeM4b by remember { mutableStateOf<String?>(null) }
    val exportadorM4b = remember(context) { M4bExporter(context.cacheDir) }
    val audioRoot = remember(context) { ConversionStorage(context.filesDir).audioRoot }

    /**
     * «Guardar copia en…»: el usuario elige la carpeta con SAF
     * (`ACTION_CREATE_DOCUMENT`) y se copia el origen del libro (EPUB/PDF).
     * Así se puede dejar en `Audiobooks/`, que MediaStore no admite para libros.
     */
    val guardarComo = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument(MIME_COPIA),
    ) { uri ->
        val ruta = rutaACopiar
        if (uri != null && ruta != null) {
            alcance.launch {
                val exito = withContext(Dispatchers.IO) {
                    runCatching {
                        context.contentResolver.openOutputStream(uri)?.use { salida ->
                            File(ruta).inputStream().use { origen -> origen.copyTo(salida) }
                        } ?: error("El destino elegido no tiene salida")
                    }.isSuccess
                }
                mensajeCopia = if (exito) {
                    "Copia guardada en el destino elegido"
                } else {
                    "No se pudo guardar la copia en el destino elegido"
                }
            }
        }
        rutaACopiar = null
    }

    /**
     * «Exportar M4B»: el muxer y el editor de cajas escriben en `cacheDir` y
     * el fichero sólo se copia al destino SAF cuando ya es un M4B válido. Si
     * falla a mitad, se borra el documento elegido para no dejar un audiolibro
     * roto con nombre definitivo.
     */
    val guardarM4b = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument(MIME_M4B),
    ) { uri ->
        val peticion = peticionM4b
        peticionM4b = null
        if (uri != null && peticion != null) {
            alcance.launch {
                exportandoM4b = true
                progresoM4b = M4bProgress(percent = 0, detail = "Preparando exportación")
                try {
                    val resultado = withContext(Dispatchers.IO) {
                        context.contentResolver.openOutputStream(uri)?.use { salida ->
                            exportadorM4b.export(peticion, salida) { progreso ->
                                progresoM4b = progreso
                            }
                        } ?: throw IllegalStateException("El destino elegido no tiene salida")
                    }
                    mensajeM4b = mensajeDeM4b(resultado)
                } catch (cancelada: CancellationException) {
                    context.contentResolver.delete(uri, null, null)
                    throw cancelada
                } catch (error: Exception) {
                    context.contentResolver.delete(uri, null, null)
                    mensajeM4b = "No se pudo exportar el M4B: " +
                        (error.message ?: error::class.java.simpleName)
                } finally {
                    exportandoM4b = false
                    progresoM4b = null
                }
            }
        }
    }

    LaunchedEffect(state.borrado) {
        if (state.borrado) onVolver()
    }
    LaunchedEffect(estadoEdicion.guardado) {
        if (estadoEdicion.guardado) {
            editando = false
            editar.onEdicionCerrada()
        }
    }

    val muestraMostrada = if (preparandoMuestra) {
        EstadoDeMuestra.Preparando
    } else {
        estadoDeMuestra
    }
    val motivoSinMuestra = when {
        !hayVozParaMuestra -> "Sin voz instalada"
        !state.puedeLeer -> "Sin texto para la muestra"
        else -> null
    }

    val alternarMuestra: () -> Unit = {
        val activa = preparandoMuestra ||
            estadoDeMuestra is EstadoDeMuestra.Preparando ||
            estadoDeMuestra is EstadoDeMuestra.Sonando
        if (activa) {
            trabajoDeMuestra?.cancel()
            trabajoDeMuestra = null
            preparandoMuestra = false
            muestraDeVoz.detener()
        } else {
            val book = state.book
            if (book != null) {
                trabajoDeMuestra?.cancel()
                mensajeDeMuestra = null
                preparandoMuestra = true
                trabajoDeMuestra = alcance.launch {
                    try {
                        val config = withContext(Dispatchers.IO) {
                            VoiceResolver.select(
                                roots = VoiceResolver.roots(app),
                                bookVoiceId = book.voiceId,
                                defaultVoiceId = app.settings.vozPorDefecto.first(),
                            )
                        }
                        if (config == null) {
                            mensajeDeMuestra = "No hay una voz instalada para la muestra"
                            return@launch
                        }
                        val velocidad = app.settings.velocidadPorDefecto.first()
                        val textos = withContext(Dispatchers.IO) {
                            SeleccionDeMuestra.frases(
                                app.fuenteDeTextoDeLibro.capitulosDe(book).firstOrNull(),
                            )
                        }
                        if (textos.isEmpty()) {
                            mensajeDeMuestra = "Este libro no tiene texto para la muestra"
                            return@launch
                        }
                        muestraDeVoz.iniciar(book, config, velocidad, textos)
                    } catch (cancelada: CancellationException) {
                        throw cancelada
                    } catch (error: Exception) {
                        mensajeDeMuestra = "No se pudo preparar la muestra: " +
                            (error.message ?: error::class.java.simpleName)
                    } finally {
                        if (currentCoroutineContext().isActive) preparandoMuestra = false
                    }
                }
            }
        }
    }

    ContenidoDetalleLibro(
        state = state,
        vozEstado = estadoVoz,
        onAnclar = viewModel::onAnclar,
        onAbrirVoz = { eligiendoVoz = true },
        onAbrirMarcadores = { viendoMarcadores = true },
        onEditar = { editando = true },
        onConvertir = viewModel::onConvertirCapitulo,
        onConvertirTodo = viewModel::onConvertirTodo,
        onReintentarFallidos = viewModel::onReintentarFallidos,
        onReconvertirLiberados = viewModel::onReconvertirLiberados,
        onBorrar = { confirmandoBorrado = true },
        onDescartarError = viewModel::onErrorVisto,
        onVolver = onVolver,
        onReproducir = onReproducir,
        onLeer = onLeer,
        estadoMuestra = muestraMostrada,
        mensajeMuestra = if (preparandoMuestra) {
            null
        } else {
            mensajeDeMuestra ?: (estadoDeMuestra as? EstadoDeMuestra.Error)?.mensaje
        },
        motivoSinMuestra = motivoSinMuestra,
        onEscucharMuestra = alternarMuestra,
        onReintentarVoz = app.provisionamientoDeVoz::reintentar,
        onExportarAudio = viewModel::onExportarAudio,
        onInformeExportacionVisto = viewModel::onInformeExportacionVisto,
        onGuardarCopia = {
            state.book?.sourcePath?.takeIf { it.isNotBlank() }?.let { ruta ->
                rutaACopiar = ruta
                guardarComo.launch(File(ruta).name)
            }
        },
        mensajeCopia = mensajeCopia,
        onMensajeCopiaVisto = { mensajeCopia = null },
        onExportarM4b = {
            val book = state.book
            if (book != null) {
                val peticion = peticionM4bPara(book, state.chapters, audioRoot)
                if (peticion == null) {
                    mensajeM4b = "No hay capítulos con audio para exportar a M4B"
                } else {
                    peticionM4b = peticion
                    guardarM4b.launch(nombreSeguroParaMediaStore("${book.title}.m4b"))
                }
            }
        },
        exportandoM4b = exportandoM4b,
        progresoM4b = progresoM4b,
        mensajeM4b = mensajeM4b,
        onMensajeM4bVisto = { mensajeM4b = null },
        marcadores = marcadores,
        modifier = modifier,
    )

    if (editando) {
        EditarMetadatosSheet(
            state = estadoEdicion,
            onTituloChange = editar::onTituloChange,
            onAutorChange = editar::onAutorChange,
            onSerieChange = editar::onSerieChange,
            onNumeroSerieChange = editar::onNumeroSerieChange,
            onIdiomaChange = editar::onIdiomaChange,
            onAgregarEtiqueta = editar::onAgregarEtiqueta,
            onQuitarEtiqueta = editar::onQuitarEtiqueta,
            onAgregarColeccion = editar::onAgregarColeccion,
            onQuitarColeccion = editar::onQuitarColeccion,
            onGuardar = editar::onGuardar,
            onDescartar = {
                editando = false
                editar.onEdicionCerrada()
            },
        )
    }
    if (eligiendoVoz) {
        SelectorDeVozSheet(
            voices = state.voices,
            vozActual = state.book?.voiceId,
            estadoMuestra = muestraMostrada,
            mensajeMuestra = mensajeDeMuestra,
            motivoSinMuestra = motivoSinMuestra,
            onEscucharMuestra = alternarMuestra,
            onElegir = { vozId ->
                viewModel.onAsignarVoz(vozId)
                eligiendoVoz = false
            },
            onCerrar = { eligiendoVoz = false },
        )
    }
    if (viendoMarcadores) {
        HojaMarcadoresDetalle(
            marcadores = marcadores,
            onIrA = { marcador ->
                viendoMarcadores = false
                onAbrirMarcador(marcador)
            },
            onBorrar = onBorrarMarcador,
            onActualizarNota = onActualizarNota,
            onCerrar = { viendoMarcadores = false },
        )
    }
    if (confirmandoBorrado) {
        DialogoBorrado(
            titulo = state.book?.title.orEmpty(),
            onConfirmar = {
                confirmandoBorrado = false
                viewModel.onBorrarDatos()
            },
            onCancelar = { confirmandoBorrado = false },
        )
    }
}

/** Parte presentacional: estado inmutable y callbacks, sin ViewModel. */
@Composable
internal fun ContenidoDetalleLibro(
    state: DetalleLibroUiState,
    vozEstado: EstadoProvisionalVoz = EstadoProvisionalVoz.Instalada,
    onReintentarVoz: () -> Unit = {},
    onAnclar: () -> Unit,
    onAbrirVoz: () -> Unit,
    onAbrirMarcadores: () -> Unit,
    onEditar: () -> Unit,
    onConvertir: (Int) -> Unit,
    onConvertirTodo: () -> Unit = {},
    onReintentarFallidos: () -> Unit,
    onReconvertirLiberados: () -> Unit,
    onBorrar: () -> Unit,
    onDescartarError: () -> Unit,
    onVolver: () -> Unit,
    onReproducir: () -> Unit,
    onLeer: () -> Unit = {},
    estadoMuestra: EstadoDeMuestra = EstadoDeMuestra.Inactivo,
    mensajeMuestra: String? = null,
    motivoSinMuestra: String? = null,
    onEscucharMuestra: () -> Unit = {},
    onExportarAudio: () -> Unit = {},
    onInformeExportacionVisto: () -> Unit = {},
    onGuardarCopia: () -> Unit = {},
    mensajeCopia: String? = null,
    onMensajeCopiaVisto: () -> Unit = {},
    onExportarM4b: () -> Unit = {},
    exportandoM4b: Boolean = false,
    progresoM4b: M4bProgress? = null,
    mensajeM4b: String? = null,
    onMensajeM4bVisto: () -> Unit = {},
    marcadores: List<BookmarkEntity> = emptyList(),
    modifier: Modifier = Modifier,
) {
    var avisoVozDescartado by rememberSaveable { mutableStateOf(false) }
    val book = state.book
    when {
        state.cargando -> EsqueletoDetalle(modifier)

        book == null -> LibroNoEncontrado(onVolver = onVolver, modifier = modifier)

        else -> Box(modifier = modifier.fillMaxSize()) {
            ListaDetalle(
                state = state,
                book = book,
                marcadores = marcadores,
                onAnclar = onAnclar,
                onAbrirVoz = onAbrirVoz,
                onAbrirMarcadores = onAbrirMarcadores,
                onEditar = onEditar,
                onConvertir = onConvertir,
                onConvertirTodo = onConvertirTodo,
                onReintentarFallidos = onReintentarFallidos,
                onReconvertirLiberados = onReconvertirLiberados,
                onBorrar = onBorrar,
                onDescartarError = onDescartarError,
                onReproducir = onReproducir,
                onLeer = onLeer,
                estadoMuestra = estadoMuestra,
                mensajeMuestra = mensajeMuestra,
                motivoSinMuestra = motivoSinMuestra,
                onEscucharMuestra = onEscucharMuestra,
                onExportarAudio = onExportarAudio,
                onInformeExportacionVisto = onInformeExportacionVisto,
                onGuardarCopia = onGuardarCopia,
                mensajeCopia = mensajeCopia,
                onMensajeCopiaVisto = onMensajeCopiaVisto,
                onExportarM4b = onExportarM4b,
                exportandoM4b = exportandoM4b,
                progresoM4b = progresoM4b,
                mensajeM4b = mensajeM4b,
                onMensajeM4bVisto = onMensajeM4bVisto,
                modifier = Modifier
                    .fillMaxSize()
                    .testTag(TAG_DETALLE_LIBRO),
            )
            if (vozEstado !is EstadoProvisionalVoz.Instalada && !avisoVozDescartado) {
                AvisoSinVoz(
                    estado = vozEstado,
                    onReintentar = onReintentarVoz,
                    onDescartar = { avisoVozDescartado = true },
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .navigationBarsPadding()
                        .padding(16.dp),
                )
            }
        }
    }
}

@Composable
private fun ListaDetalle(
    state: DetalleLibroUiState,
    book: BookEntity,
    marcadores: List<BookmarkEntity>,
    onAnclar: () -> Unit,
    onAbrirVoz: () -> Unit,
    onAbrirMarcadores: () -> Unit,
    onEditar: () -> Unit,
    onConvertir: (Int) -> Unit,
    onConvertirTodo: () -> Unit = {},
    onReintentarFallidos: () -> Unit,
    onReconvertirLiberados: () -> Unit,
    onBorrar: () -> Unit,
    onDescartarError: () -> Unit,
    onReproducir: () -> Unit,
    onLeer: () -> Unit = {},
    estadoMuestra: EstadoDeMuestra = EstadoDeMuestra.Inactivo,
    mensajeMuestra: String? = null,
    motivoSinMuestra: String? = null,
    onEscucharMuestra: () -> Unit = {},
    onExportarAudio: () -> Unit = {},
    onInformeExportacionVisto: () -> Unit = {},
    onGuardarCopia: () -> Unit = {},
    mensajeCopia: String? = null,
    onMensajeCopiaVisto: () -> Unit = {},
    onExportarM4b: () -> Unit = {},
    exportandoM4b: Boolean = false,
    progresoM4b: M4bProgress? = null,
    mensajeM4b: String? = null,
    onMensajeM4bVisto: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, top = 8.dp, end = 16.dp, bottom = 88.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        state.error?.let { error ->
            item(key = "error") {
                AvisoError(error = error, onDescartar = onDescartarError)
            }
        }
        state.informeExportacion?.let { mensaje ->
            item(key = "informe-exportacion") {
                AvisoInforme(texto = mensaje, onDescartar = onInformeExportacionVisto)
            }
        }
        mensajeCopia?.let { mensaje ->
            item(key = "informe-copia") {
                AvisoInforme(texto = mensaje, onDescartar = onMensajeCopiaVisto)
            }
        }
        mensajeM4b?.let { mensaje ->
            item(key = "informe-m4b") {
                AvisoInforme(texto = mensaje, onDescartar = onMensajeM4bVisto)
            }
        }
        item(key = "cabecera") {
            CabeceraDelLibro(book = book)
        }
        item(key = "chips") {
            ChipsMetadatos(book = book, voz = state.voz)
        }
        state.puntoReanudacion?.let { punto ->
            item(key = "progreso") {
                ProgresoDeEscucha(punto = punto, filas = state.chapters)
            }
        }
        item(key = "reproducir") {
            BotonReproducir(
                habilitado = state.puedeReproducir,
                texto = etiquetaReproducir(state),
                onReproducir = onReproducir,
            )
        }
        item(key = "acciones") {
            FilaAcciones(
                anclado = book.pinned,
                totalMarcadores = marcadores.size,
                onAnclar = onAnclar,
                onAbrirVoz = onAbrirVoz,
                onAbrirMarcadores = onAbrirMarcadores,
                onEditar = onEditar,
            )
        }
        item(key = "leer") {
            BotonLeer(habilitado = state.puedeLeer, onLeer = onLeer)
        }
        if (book.sourcePath.isNotBlank()) {
            item(key = "guardar-copia") {
                BotonGuardarCopia(onGuardarCopia = onGuardarCopia)
            }
        }
        if (state.puedeReproducir) {
            item(key = "exportar") {
                BotonExportarAudio(onExportar = onExportarAudio)
            }
            item(key = "exportar-m4b") {
                BotonExportarM4b(
                    exportando = exportandoM4b,
                    progreso = progresoM4b,
                    onExportar = onExportarM4b,
                )
            }
        }
        item(key = "conversion") {
            TarjetaConversion(
                state = state,
                onConvertirTodo = onConvertirTodo,
                onReintentarFallidos = onReintentarFallidos,
                onReconvertirLiberados = onReconvertirLiberados,
            )
        }
        item(key = "capitulos-titulo") {
            CabeceraSeccion(titulo = "Capítulos", contador = state.chapters.size)
        }
        if (state.chapters.isEmpty()) {
            item(key = "sin-capitulos") {
                Text(
                    text = "Este libro no tiene capítulos registrados.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        items(state.chapters, key = { it.index }) { fila ->
            FilaCapitulo(row = fila, onConvertir = onConvertir)
        }
        // Borrar deja de vivir escondido en «Más»: queda al final, separado
        // del flujo principal y con su confirmación.
        item(key = "borrar-libro") {
            TextButton(
                onClick = onBorrar,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(
                    text = "Borrar datos del libro",
                    color = MaterialTheme.colorScheme.error,
                )
            }
        }
    }
}

@Composable
private fun EsqueletoDetalle(modifier: Modifier = Modifier) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        BloqueShimmer(
            modifier = Modifier
                .width(ANCHO_PORTADA)
                .aspectRatio(2f / 3f),
            shape = RoundedCornerShape(12.dp),
        )
        BloqueShimmer(Modifier.width(220.dp).height(24.dp), CircleShape)
        BloqueShimmer(Modifier.width(140.dp).height(16.dp), CircleShape)
        BloqueShimmer(Modifier.fillMaxWidth().height(48.dp), CircleShape)
        BloqueShimmer(Modifier.fillMaxWidth().height(64.dp), RoundedCornerShape(RadioTarjeta))
    }
}

@Composable
private fun CabeceraDelLibro(book: BookEntity) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        PortadaLibro(
            coverPath = book.coverPath,
            titulo = book.title,
            modifier = Modifier
                .width(ANCHO_PORTADA)
                .aspectRatio(2f / 3f)
                .sombraDura(
                    color = MaterialTheme.coloresAurea.sombra,
                    desplazamiento = 5.dp,
                    radio = 10.dp,
                ),
            recorte = 10,
        )
        book.series?.let { serie ->
            val indice = book.seriesIndex?.let { " · VOL. " + it }.orEmpty()
            Sello(
                texto = serie + indice,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                rotacion = 0f,
            )
        }
        Text(
            text = book.title,
            style = MaterialTheme.typography.headlineLarge,
            textAlign = TextAlign.Center,
            maxLines = 3,
            overflow = TextOverflow.Ellipsis,
        )
        Text(
            text = book.author ?: "Autor desconocido",
            style = EstiloItalica.copy(fontSize = 15.sp),
            color = MaterialTheme.colorScheme.secondary,
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ChipsMetadatos(book: BookEntity, voz: VoiceEntity?) {
    FlowRow(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        ChipDeDato(R.drawable.ic_description, book.format?.name ?: "Formato desconocido")
        ChipDeDato(R.drawable.ic_translate, book.language ?: "Idioma sin declarar")
        ChipDeDato(R.drawable.ic_graphic_eq, voz?.let { "Voz: ${it.name}" } ?: "Sin voz")
    }
}

@Composable
private fun ChipDeDato(icono: Int, texto: String) {
    Surface(
        shape = CircleShape,
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(
            TrazoTinta,
            MaterialTheme.coloresAurea.borde.copy(alpha = 0.45f),
        ),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            modifier = Modifier.padding(horizontal = 11.dp, vertical = 6.dp),
        ) {
            Icon(
                painter = painterResource(icono),
                contentDescription = null,
                tint = MaterialTheme.colorScheme.secondary,
                modifier = Modifier.size(14.dp),
            )
            Text(
                text = texto,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurface,
            )
        }
    }
}

@Composable
private fun ProgresoDeEscucha(punto: PuntoReanudacion, filas: List<ChapterRow>) {
    val duracion = filas
        .firstOrNull { it.index == punto.chapterIndex }
        ?.durationMs
        ?.takeIf { it > 0 }
    val avance = duracion?.let { (punto.positionMs.toFloat() / it).coerceIn(0f, 1f) }

    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "Capítulo ${punto.capitulo} de ${filas.size}",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Text(
                text = avance?.let { "${(it * 100).roundToInt()} % del capítulo" }
                    ?: formatearTiempo(punto.positionMs),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.primary,
            )
        }
        BarraProgreso(
            progreso = avance ?: 0f,
            altura = 8.dp,
            modifier = Modifier.padding(top = 8.dp),
        )
    }
}

/**
 * Acción principal del detalle: abre el reproductor y reanuda por donde iba.
 * Sólo se habilita con algún capítulo convertido; con un `progress` vigente el
 * texto dice el capítulo y el minuto exactos.
 */
@Composable
private fun BotonReproducir(
    habilitado: Boolean,
    texto: String,
    onReproducir: () -> Unit,
) {
    BotonPrimario(
        texto = if (habilitado) texto else "Sin capítulos listos",
        onClick = onReproducir,
        icono = painterResource(R.drawable.ic_play_arrow_fill1),
        habilitado = habilitado,
        modifier = Modifier.fillMaxWidth(),
    )
}

/**
 * Abre el modo lectura (texto original por párrafos). Se habilita con
 * capítulos registrados, aunque no haya audio; en `NEEDS_OCR` queda
 * deshabilitado porque no hay texto que mostrar.
 */
@Composable
private fun BotonLeer(habilitado: Boolean, onLeer: () -> Unit) {
    BotonTonal(
        texto = if (habilitado) "Leer" else "Sin texto para leer",
        onClick = onLeer,
        icono = painterResource(R.drawable.ic_menu_book),
        habilitado = habilitado,
        modifier = Modifier.fillMaxWidth(),
    )
}

/**
 * «Escuchar muestra»: sintetiza las primeras frases del primer capítulo con la
 * voz y la velocidad vigentes, sin encolar capítulos ni escribir sidecars. El
 * mismo botón detiene la muestra mientras prepara o suena.
 *
 * Queda deshabilitado sin una voz instalada ([motivoDeshabilitado]) o sin texto
 * que leer; [mensaje] muestra el error breve de la preparación o del motor.
 */
@Composable
private fun BotonEscucharMuestra(
    estado: EstadoDeMuestra,
    mensaje: String?,
    motivoDeshabilitado: String?,
    onEscuchar: () -> Unit,
) {
    val preparando = estado is EstadoDeMuestra.Preparando
    val sonando = estado is EstadoDeMuestra.Sonando
    val activo = preparando || sonando
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        BotonContorno(
            texto = when {
                preparando -> "Preparando muestra…"
                sonando -> "Detener muestra"
                motivoDeshabilitado != null -> motivoDeshabilitado
                else -> "Escuchar muestra"
            },
            onClick = onEscuchar,
            icono = painterResource(
                if (sonando) R.drawable.ic_pause_fill1 else R.drawable.ic_play_arrow_fill1,
            ),
            habilitado = activo || motivoDeshabilitado == null,
            modifier = Modifier.fillMaxWidth(),
        )
        mensaje?.let { texto ->
            Text(
                text = texto,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error,
            )
        }
    }
}

/**
 * Exporta el audio convertido a la carpeta pública `Audiobooks/`; es la vía
 * honesta del destino «Audiobooks» (para EPUB/PDF la plataforma sólo admite
 * `Download/`, por eso existe además «Guardar en…»).
 */
@Composable
private fun BotonExportarAudio(onExportar: () -> Unit) {
    BotonContorno(
        texto = "Exportar capítulos a Audiobooks/",
        onClick = onExportar,
        icono = painterResource(R.drawable.ic_share),
        modifier = Modifier.fillMaxWidth(),
    )
}

/**
 * Exporta un único `.m4b` con capítulos y portada. Mientras trabaja sustituye
 * el botón por el progreso real del muxer, que corre en IO: no hay barra
 * falsa, el porcentaje sale de los capítulos recodificados y de los bytes
 * copiados al destino SAF.
 */
@Composable
private fun BotonExportarM4b(
    exportando: Boolean,
    progreso: M4bProgress?,
    onExportar: () -> Unit,
) {
    if (!exportando) {
        BotonContorno(
            texto = "Exportar todo en un M4B",
            onClick = onExportar,
            icono = painterResource(R.drawable.ic_audio_file),
            modifier = Modifier.fillMaxWidth(),
        )
        return
    }
    Surface(
        shape = RoundedCornerShape(RadioTarjeta),
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(
            TrazoTinta,
            MaterialTheme.coloresAurea.borde.copy(alpha = 0.45f),
        ),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("Exportando M4B…", style = MaterialTheme.typography.labelLarge)
                Text(
                    text = "${progreso?.percent ?: 0} %",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary,
                )
            }
            BarraProgreso(progreso = (progreso?.percent ?: 0) / 100f)
            progreso?.detail?.let { detalle ->
                Text(
                    text = detalle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

/**
 * Arma el pedido M4B con los capítulos ya convertidos y su audio publicado,
 * más la portada importada del libro (si existe). Devuelve `null` si ninguno
 * de los capítulos convertidos tiene ya su fichero de audio.
 */
private fun peticionM4bPara(
    book: BookEntity,
    chapters: List<ChapterRow>,
    audioRoot: File,
): M4bRequest? {
    val audioDir = bookAudioDir(audioRoot, book.id)
    val incluidos = chapters
        .filter { it.state == JobState.DONE }
        .sortedBy { it.index }
        .mapNotNull { fila ->
            val audio = chapterAudioFile(audioDir, fila.index) ?: return@mapNotNull null
            M4bChapter(
                title = fila.title?.takeIf { it.isNotBlank() } ?: "Capítulo ${fila.index + 1}",
                audioFile = audio,
            )
        }
    if (incluidos.isEmpty()) return null
    return M4bRequest(
        title = book.title,
        author = book.author,
        coverFile = book.coverPath?.let(::File)?.takeIf { it.isFile },
        chapters = incluidos,
    )
}

/** Mensaje del resultado del M4B, honesto sobre la portada no embebida. */
private fun mensajeDeM4b(resultado: M4bExportResult): String {
    val capitulos = if (resultado.chapters == 1) {
        "1 capítulo"
    } else {
        "${resultado.chapters} capítulos"
    }
    val base = "M4B guardado con $capitulos"
    return when {
        !resultado.coverRequested || resultado.coverEmbedded -> base
        else -> "$base; la portada no se embebió (sólo JPEG o PNG)"
    }
}

/**
 * Guarda una copia del origen (EPUB/PDF) con `ACTION_CREATE_DOCUMENT`, para
 * dejarla en la carpeta que elija el usuario (p. ej. `Audiobooks/`, que
 * MediaStore no admite para libros). Sólo se pinta si hay `sourcePath`.
 */
@Composable
private fun BotonGuardarCopia(onGuardarCopia: () -> Unit) {
    TextButton(onClick = onGuardarCopia, modifier = Modifier.fillMaxWidth()) {
        Text("Guardar copia en…")
    }
}

@Composable
private fun FilaAcciones(
    anclado: Boolean,
    totalMarcadores: Int,
    onAnclar: () -> Unit,
    onAbrirVoz: () -> Unit,
    onAbrirMarcadores: () -> Unit,
    onEditar: () -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        AccionIcono(
            icono = painterResource(R.drawable.ic_push_pin),
            etiqueta = if (anclado) "Anclado" else "Anclar",
            onClick = onAnclar,
            tint = if (anclado) {
                MaterialTheme.colorScheme.primary
            } else {
                MaterialTheme.colorScheme.onSurfaceVariant
            },
            modifier = Modifier.weight(1f),
        )
        AccionIcono(
            icono = painterResource(R.drawable.ic_record_voice_over),
            etiqueta = "Voz",
            onClick = onAbrirVoz,
            modifier = Modifier.weight(1f),
        )
        AccionConBadge(
            icono = R.drawable.ic_bookmarks,
            etiqueta = "Marcadores",
            contador = totalMarcadores,
            onClick = onAbrirMarcadores,
            modifier = Modifier.weight(1f),
        )
        AccionIcono(
            icono = painterResource(R.drawable.ic_edit),
            etiqueta = "Editar",
            onClick = onEditar,
            modifier = Modifier.weight(1f),
        )
    }
}

@Composable
private fun AccionConBadge(
    icono: Int,
    etiqueta: String,
    contador: Int,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Box(modifier = modifier, contentAlignment = Alignment.TopCenter) {
        AccionIcono(
            icono = painterResource(icono),
            etiqueta = etiqueta,
            onClick = onClick,
        )
        if (contador > 0) {
            Surface(
                shape = CircleShape,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.offset(x = 20.dp, y = (-4).dp),
            ) {
                Text(
                    text = contador.toString(),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onPrimary,
                    modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp),
                )
            }
        }
    }
}

@Composable
private fun TarjetaConversion(
    state: DetalleLibroUiState,
    onConvertirTodo: () -> Unit,
    onReintentarFallidos: () -> Unit,
    onReconvertirLiberados: () -> Unit,
) {
    val conversion = state.convertState
    TarjetaSeccion {
        when {
            state.requiereOcr -> {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    CuadroDeIcono(
                        icono = R.drawable.ic_warning,
                        color = MaterialTheme.colorScheme.error,
                        fondo = MaterialTheme.colorScheme.errorContainer,
                    )
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            text = "Requiere OCR",
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.error,
                        )
                        Text(
                            text = "Este PDF no tiene capa de texto: la conversión no está " +
                                "disponible en la v1 y no se promete OCR.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }

            conversion.total == 0 -> Text(
                text = "Sin capítulos que convertir.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            else -> Row(
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.Top,
            ) {
                CuadroDeIcono(
                    icono = R.drawable.ic_offline_pin,
                    color = MaterialTheme.colorScheme.tertiary,
                    fondo = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.3f),
                )
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = if (conversion.todosListos) {
                                "Sintetizador local listo"
                            } else {
                                "Conversión"
                            },
                            style = MaterialTheme.typography.titleSmall,
                        )
                        BadgeEstado(
                            texto = "${conversion.percent} %",
                            color = if (conversion.todosListos) {
                                MaterialTheme.coloresAurea.exito
                            } else {
                                MaterialTheme.coloresAurea.info
                            },
                        )
                    }
                    Text(
                        text = "${conversion.done} de ${conversion.total} capítulos listos",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    if (conversion.todosListos) {
                        Text(
                            text = "Síntesis neuronal de alta fidelidad completada sin conexión.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    } else {
                        BarraProgreso(
                            progreso = conversion.percent / 100f,
                            altura = 4.dp,
                            modifier = Modifier.padding(top = 4.dp),
                        )
                        BotonPrimario(
                            texto = "Convertir todo",
                            onClick = onConvertirTodo,
                            icono = painterResource(R.drawable.ic_play_arrow_fill1),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 4.dp),
                        )
                    }
                    if (conversion.hayFallidos) {
                        TextButton(onClick = onReintentarFallidos) {
                            Text("Reintentar ${conversion.failed} fallido(s)")
                        }
                    }
                    if (conversion.hayEvictados) {
                        TextButton(onClick = onReconvertirLiberados) {
                            Text("Reconvertir ${conversion.evicted} capítulo(s) liberado(s)")
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CuadroDeIcono(icono: Int, color: Color, fondo: Color) {
    Surface(shape = RoundedCornerShape(10.dp), color = fondo) {
        Icon(
            painter = painterResource(icono),
            contentDescription = null,
            tint = color,
            modifier = Modifier
                .padding(10.dp)
                .size(22.dp),
        )
    }
}

@Composable
private fun FilaCapitulo(row: ChapterRow, onConvertir: (Int) -> Unit) {
    Surface(
        shape = RoundedCornerShape(RadioTarjeta),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .background(MaterialTheme.colorScheme.surfaceContainerHigh, CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                if (row.state == JobState.RUNNING) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(20.dp),
                        strokeWidth = 2.dp,
                        color = MaterialTheme.coloresAurea.info,
                    )
                } else {
                    Icon(
                        painter = painterResource(iconoDe(row.state)),
                        contentDescription = null,
                        tint = colorDe(row.state),
                        modifier = Modifier.size(20.dp),
                    )
                }
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "${row.index + 1}. ${row.title ?: "Capítulo ${row.index + 1}"}",
                    style = MaterialTheme.typography.titleSmall,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = subtituloDe(row),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            BadgeEstado(texto = textoEstado(row), color = colorDe(row.state))
            when (row.state) {
                null -> TextButton(onClick = { onConvertir(row.index) }) { Text("Convertir") }
                JobState.FAILED -> TextButton(onClick = { onConvertir(row.index) }) {
                    Text("Reintentar")
                }
                JobState.EVICTED -> TextButton(onClick = { onConvertir(row.index) }) {
                    Text("Reconvertir")
                }
                JobState.PENDING, JobState.RUNNING, JobState.DONE -> Unit
            }
        }
    }
}

private fun textoEstado(row: ChapterRow): String = when (row.state) {
    JobState.DONE -> "Listo"
    JobState.RUNNING -> "${row.progress} %"
    JobState.FAILED -> "Error"
    JobState.EVICTED -> "Liberado"
    JobState.PENDING -> "Pendiente"
    null -> "Sin convertir"
}

@Composable
private fun colorDe(state: JobState?): Color = when (state) {
    JobState.DONE -> MaterialTheme.coloresAurea.exito
    JobState.RUNNING -> MaterialTheme.coloresAurea.info
    JobState.FAILED -> MaterialTheme.colorScheme.error
    JobState.EVICTED -> MaterialTheme.colorScheme.tertiary
    JobState.PENDING, null -> MaterialTheme.colorScheme.onSurfaceVariant
}

private fun iconoDe(state: JobState?): Int = when (state) {
    JobState.DONE -> R.drawable.ic_check_circle_fill1
    JobState.FAILED -> R.drawable.ic_warning
    JobState.EVICTED -> R.drawable.ic_refresh
    JobState.RUNNING -> R.drawable.ic_progress_activity
    JobState.PENDING -> R.drawable.ic_pending
    null -> R.drawable.ic_radio_button_unchecked
}

private fun subtituloDe(row: ChapterRow): String {
    val duracion = formatearDuracion(row.durationMs)
    val estado = when (row.state) {
        JobState.DONE -> "Listo"
        JobState.RUNNING -> "Convirtiendo…"
        JobState.FAILED -> row.error ?: "Error de conversión"
        JobState.EVICTED -> "Audio liberado para ahorrar espacio"
        JobState.PENDING -> "En cola"
        null -> "Sin convertir"
    }
    return listOfNotNull(duracion, estado).joinToString(" · ")
}

private fun formatearDuracion(ms: Long?): String? {
    if (ms == null || ms <= 0) return null
    val totalSegundos = ms / 1000
    val horas = totalSegundos / 3600
    val minutos = (totalSegundos % 3600) / 60
    val segundos = totalSegundos % 60
    return if (horas > 0) {
        "%d:%02d:%02d".format(horas, minutos, segundos)
    } else {
        "%d:%02d".format(minutos, segundos)
    }
}

@Composable
private fun AvisoSinVoz(
    estado: EstadoProvisionalVoz,
    onReintentar: () -> Unit,
    onDescartar: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val esError = estado is EstadoProvisionalVoz.Error
    val mensaje = when (estado) {
        is EstadoProvisionalVoz.Error ->
            "No hay voz instalada. La conversión se habilita cuando termine la descarga."
        else -> "La voz se está preparando. La conversión se habilita al terminar."
    }
    Surface(
        shape = RoundedCornerShape(RadioTarjeta),
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(TrazoTinta, MaterialTheme.coloresAurea.borde),
        modifier = modifier
            .fillMaxWidth()
            .sombraDura(
                color = MaterialTheme.coloresAurea.sombra,
                desplazamiento = 2.dp,
                radio = RadioTarjeta,
            ),
    ) {
        Row(
            modifier = Modifier.padding(start = 12.dp, top = 8.dp, end = 4.dp, bottom = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                painter = painterResource(R.drawable.ic_record_voice_over),
                contentDescription = null,
                tint = MaterialTheme.colorScheme.secondary,
                modifier = Modifier.size(20.dp),
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = mensaje,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                if (esError) {
                    TextButton(onClick = onReintentar) { Text("Reintentar descarga") }
                }
            }
            IconButton(onClick = onDescartar) {
                Icon(
                    painter = painterResource(R.drawable.ic_close),
                    contentDescription = "Descartar aviso de voz",
                )
            }
        }
    }
}

@Composable
private fun AvisoError(error: String, onDescartar: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.errorContainer, RoundedCornerShape(RadioTarjeta))
            .padding(12.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            painter = painterResource(R.drawable.ic_warning),
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onErrorContainer,
        )
        Text(
            text = error,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onErrorContainer,
            modifier = Modifier.weight(1f),
        )
        TextButton(onClick = onDescartar) { Text("Cerrar") }
    }
}

@Composable
private fun AvisoInforme(texto: String, onDescartar: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(
                MaterialTheme.colorScheme.secondaryContainer,
                RoundedCornerShape(RadioTarjeta),
            )
            .padding(12.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = texto,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSecondaryContainer,
            modifier = Modifier.weight(1f),
        )
        TextButton(onClick = onDescartar) { Text("Cerrar") }
    }
}

@Composable
private fun LibroNoEncontrado(onVolver: () -> Unit, modifier: Modifier = Modifier) {
    Column(
        modifier = modifier.fillMaxSize(),
        verticalArrangement = Arrangement.Center,
    ) {
        EstadoVacio(
            icono = painterResource(R.drawable.ic_menu_book),
            titulo = "Libro no encontrado",
            texto = "Este libro ya no está en la biblioteca",
            accion = {
                BotonPrimario(texto = "Volver", onClick = onVolver)
            },
        )
    }
}

@Composable
private fun HojaMarcadoresDetalle(
    marcadores: List<BookmarkEntity>,
    onIrA: (BookmarkEntity) -> Unit,
    onBorrar: (Long) -> Unit,
    onActualizarNota: (Long, String?) -> Unit,
    onCerrar: () -> Unit,
) {
    HojaBase(onDismiss = onCerrar) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text("Marcadores del libro", style = MaterialTheme.typography.titleLarge)
            ListaMarcadores(
                marcadores = marcadores,
                onIrA = onIrA,
                onBorrar = onBorrar,
                onActualizarNota = onActualizarNota,
            )
        }
    }
}

@Composable
private fun SelectorDeVozSheet(
    voices: List<VoiceEntity>,
    vozActual: String?,
    estadoMuestra: EstadoDeMuestra = EstadoDeMuestra.Inactivo,
    mensajeMuestra: String? = null,
    motivoSinMuestra: String? = null,
    onEscucharMuestra: () -> Unit = {},
    onElegir: (String?) -> Unit,
    onCerrar: () -> Unit,
) {
    HojaBase(onDismiss = onCerrar) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text("Voz del libro", style = MaterialTheme.typography.titleLarge)
            if (voices.isEmpty()) {
                Text(
                    text = "No hay voces instaladas: impórtalas desde Voces.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            FilaVoz(
                nombre = "Sin voz",
                detalle = "Usa la configuración global",
                seleccionada = vozActual == null,
                onClick = { onElegir(null) },
            )
            voices.forEach { voice ->
                FilaVoz(
                    nombre = voice.name,
                    detalle = detalleDe(voice),
                    seleccionada = vozActual == voice.id,
                    onClick = { onElegir(voice.id) },
                )
            }
            BotonEscucharMuestra(
                estado = estadoMuestra,
                mensaje = mensajeMuestra,
                motivoDeshabilitado = motivoSinMuestra,
                onEscuchar = onEscucharMuestra,
            )
        }
    }
}

@Composable
private fun FilaVoz(
    nombre: String,
    detalle: String,
    seleccionada: Boolean,
    onClick: () -> Unit,
) {
    Surface(
        shape = RoundedCornerShape(RadioTarjeta),
        color = if (seleccionada) {
            MaterialTheme.colorScheme.surfaceContainerHighest
        } else {
            MaterialTheme.colorScheme.surfaceContainer
        },
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            RadioButton(selected = seleccionada, onClick = onClick)
            Column {
                Text(nombre, style = MaterialTheme.typography.bodyLarge)
                Text(
                    text = detalle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

private fun detalleDe(voice: VoiceEntity): String = listOfNotNull(
    voice.language,
    voice.sizeBytes.takeIf { it > 0 }?.let { "${it / (1024 * 1024)} MB" },
    etiquetaHablante(voice.speakerId),
).joinToString(" · ").ifEmpty { "Instalada" }

@Composable
private fun DialogoBorrado(
    titulo: String,
    onConfirmar: () -> Unit,
    onCancelar: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onCancelar,
        icon = {
            Icon(
                painter = painterResource(R.drawable.ic_warning),
                contentDescription = null,
            )
        },
        title = { Text("Borrar datos del libro") },
        text = {
            Text(
                text = "Se borrarán el texto de origen, el audio convertido, sus sidecars " +
                    "y todas las filas de «$titulo». Si el libro se está reproduciendo, " +
                    "la reproducción se detendrá. Esta acción no se puede deshacer.",
            )
        },
        confirmButton = {
            TextButton(onClick = onConfirmar) { Text("Borrar") }
        },
        dismissButton = {
            TextButton(onClick = onCancelar) { Text("Cancelar") }
        },
    )
}

@Preview(showBackground = true)
@Composable
private fun PreviewDetalleLibro() {
    AureaTheme {
        ContenidoDetalleLibro(
            state = DetalleLibroUiState(
                cargando = false,
                book = BookEntity(
                    id = "1",
                    title = "Ficciones",
                    author = "Jorge Luis Borges",
                    series = "Clásicos",
                    seriesIndex = 2,
                    language = "es",
                    format = BookFormat.EPUB,
                    sourcePath = "sources/1.epub",
                    addedAt = 0,
                    voiceId = "helena",
                ),
                chapters = listOf(
                    ChapterRow(0, "El Sur", JobState.DONE, 100, 840_000, null),
                    ChapterRow(1, "El Aleph", JobState.RUNNING, 72, null, null),
                    ChapterRow(2, "Funes el memorioso", null, 0, null, null),
                ),
                convertState = ConvertState(
                    total = 3,
                    done = 1,
                    running = 1,
                    pending = 1,
                    percent = 57,
                ),
                voices = listOf(
                    VoiceEntity(id = "helena", name = "Helena Neural", installedAt = 0),
                ),
                progreso = ProgressEntity(
                    bookId = "1",
                    chapterIndex = 0,
                    sentenceIndex = 0,
                    positionMs = 300_000,
                    updatedAt = 0,
                ),
            ),
            marcadores = emptyList(),
            onAnclar = {},
            onAbrirVoz = {},
            onAbrirMarcadores = {},
            onEditar = {},
            onConvertir = {},
            onReintentarFallidos = {},
            onReconvertirLiberados = {},
            onBorrar = {},
            onDescartarError = {},
            onVolver = {},
            onReproducir = {},
        )
    }
}
