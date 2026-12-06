package com.artur282.aurea.voz

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.artur282.aurea.AureaApp
import com.artur282.aurea.data.VoiceEntity
import com.artur282.aurea.data.VoiceRepository
import com.artur282.aurea.data.settings.SettingsRepository
import com.artur282.aurea.tts.KokoroSpanishVoices
import com.artur282.aurea.red.MensajeDeRed
import com.artur282.aurea.voz.catalogo.FiltroDeVoces
import com.artur282.aurea.voz.catalogo.GeneroDeVoz
import com.artur282.aurea.voz.catalogo.OrigenDeVoz
import com.artur282.aurea.voz.catalogo.VocesRemotas
import com.artur282.aurea.voz.catalogo.VozRemota
import com.artur282.aurea.voz.descarga.DescargadorDeVoces
import com.artur282.aurea.voz.descarga.DescargadorDeVocesHttp
import com.artur282.aurea.voz.descarga.FaseDeDescarga
import com.artur282.aurea.voz.descarga.ProgresoDeDescarga
import com.artur282.aurea.voz.preview.EstadoDeMuestra
import com.artur282.aurea.voz.preview.SeleccionDePreviewLocal
import com.artur282.aurea.voz.preview.VoicePreview
import java.io.File
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/**
 * Una voz del catálogo remoto dentro de la pantalla: si está instalada, la
 * descarga en curso (con su fase y bytes) o el último error, con la oferta de
 * probar la fuente alternativa de Hugging Face cuando GitHub falla.
 */
data class EstadoVozRemota(
    val voz: VozRemota,
    val instalada: Boolean = false,
    val descarga: ProgresoDeDescarga? = null,
    val error: String? = null,
    val ofreceAlternativa: Boolean = false,
)

/** Estado observable de la pantalla de voces. */
data class VocesUiState(
    val voces: List<VoiceInfo> = emptyList(),
    val orden: VoiceOrder = VoiceOrder.NOMBRE,
    val predeterminada: String? = null,
    val importando: VoiceImportProgress? = null,
    val cargando: Boolean = true,
    val error: String? = null,
    val aBorrar: VoiceInfo? = null,
    val catalogoRemoto: List<EstadoVozRemota> = emptyList(),
    val muestraSonando: String? = null,
    val filtroOnline: FiltroDeVoces = FiltroDeVoces(),
    /** Voz cuya prueba local está preparando o sonando; la tarjeta ofrece «Detener». */
    val previewLocalSonando: String? = null,
    /** La muestra local todavía está cargando el motor (aún no suena). */
    val previewLocalPreparando: Boolean = false,
    /** Último fallo de la prueba local, listo para mostrar. */
    val previewLocalError: String? = null,
) {

    /** Voces con las 3 piezas: las únicas que puede resolver el motor. */
    val instaladas: List<VoiceInfo> get() = voces.filter { it.installed }

    /** Suma de los tamaños en disco de todo el catálogo. */
    val totalBytes: Long
        get() = voces
            .distinctBy { KokoroSpanishVoices.parse(it.id)?.first ?: it.id }
            .sumOf { it.sizeBytes }

    /** Sin voces ni importación en curso: estado vacío con CTA. */
    val vacia: Boolean get() = !cargando && voces.isEmpty()

    /** Voces en línea que pasan el filtro vigente, con su estado de descarga. */
    val catalogoOnlineVisible: List<EstadoVozRemota>
        get() = catalogoRemoto.filter { filtroOnline.coincide(it.voz) }

    /** Países presentes en el catálogo en línea, para los chips de filtro. */
    val paisesOnline: List<String>
        get() = catalogoRemoto.mapNotNull { it.voz.pais }.distinct().sorted()

    /** Voces del paquete Kokoro compartido: las tres comparten descarga. */
    val kokoroEnDisco: List<VoiceInfo>
        get() = voces.filter { esPaqueteKokoroCompartido(it.id) }

    /** Bytes del paquete Kokoro compartido, instalado o aún por descargar. */
    val kokoroBytes: Long
        get() = kokoroEnDisco.firstOrNull()?.sizeBytes
            ?: catalogoRemoto
                .firstOrNull { esPaqueteKokoroCompartido(it.voz.id) }
                ?.voz
                ?.sizeBytes
            ?: 0L

    /** Carpetas incompletas listadas: el motor no las puede usar. */
    val incompletas: Int get() = voces.count { !it.installed }
}

/**
 * Dueño de la pantalla de voces: lista lo instalado en disco, importa con SAF,
 * borra con confirmación y, desde la fase 7, descarga voces oficiales
 * (tabla «Voces en línea») con checksum verificado y muestra MP3 en streaming.
 *
 * La carpeta de disco es la verdad y Room es su índice: tras cada importación,
 * descarga o borrado se **reconcilia** (se dan de alta las voces completas con
 * su tamaño real, se actualiza el nombre/idioma y se borran las filas
 * huérfanas). La voz por defecto vive en [SettingsRepository]; si la elegida
 * desaparece, la reconciliación pasa a la primera instalada (o a ninguna).
 *
 * Las descargas son **una a la vez y cancelables**: el ViewModel publica la
 * fase y los bytes de [DescargadorDeVoces], ofrece la fuente de Hugging Face
 * si el tarball de GitHub falla, y al terminar reconcilia para pintar el
 * badge «Instalada». La descarga nunca toca la conversión ni la reproducción:
 * es red sólo bajo demanda.
 *
 * «Probar» es local: [onProbarVoz] resuelve la config de **esa** voz con
 * [VoiceResolver.findInstalled] y [previewLocal] sintetiza una frase corta con
 * su speakerId, sin navegar y sin red. [detenerPreview] corta el audio.
 *
 * [roots], [ahora] y [importer] son inyectables para los tests instrumentados,
 * que montan raíces temporales sin tocar el almacenamiento de la app; el
 * catálogo, el descargador, el reproductor de muestra y el preview local
 * también.
 */
class VocesViewModel(
    application: Application,
    private val voices: VoiceRepository,
    private val settings: SettingsRepository,
    private val roots: List<File> = VoiceResolver.roots(application),
    private val ahora: () -> Long = System::currentTimeMillis,
    private val importer: VoiceImporter = VoiceImporter(application, roots.first()),
    private val catalogo: List<VozRemota> = VocesRemotas.TODAS,
    private val descargador: DescargadorDeVoces,
    private val preview: ReproductorDeMuestra,
    private val previewLocal: VoicePreview = VoicePreview(),
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
) : AndroidViewModel(application) {

    private val _uiState = MutableStateFlow(
        VocesUiState(catalogoRemoto = catalogo.map { EstadoVozRemota(voz = it) }),
    )
    val uiState: StateFlow<VocesUiState> = _uiState.asStateFlow()

    private val reconciliarMutex = Mutex()
    private var descargaJob: Job? = null

    /** Descarta pruebas que quedaron resolviendo su config tras otro toque. */
    private var peticionPreview = 0

    init {
        observarVozPredeterminada()
        observarMuestra()
        observarPreviewLocal()
        refrescar()
    }

    fun onOrden(nuevo: VoiceOrder) {
        _uiState.update {
            it.copy(orden = nuevo, voces = VoiceCatalog.ordenar(it.voces, nuevo))
        }
    }

    /** Texto de búsqueda del catálogo en línea (nombre, idioma o id). */
    fun onBuscarOnline(texto: String) {
        _uiState.update { it.copy(filtroOnline = it.filtroOnline.copy(texto = texto)) }
    }

    /** Filtra el catálogo en línea por género; `null` quita el filtro. */
    fun onFiltrarGeneroOnline(genero: GeneroDeVoz?) {
        _uiState.update { it.copy(filtroOnline = it.filtroOnline.copy(genero = genero)) }
    }

    /** Filtra el catálogo en línea por país/acento; `null` quita el filtro. */
    fun onFiltrarPaisOnline(pais: String?) {
        _uiState.update { it.copy(filtroOnline = it.filtroOnline.copy(pais = pais)) }
    }

    /** Importa la carpeta elegida con SAF y reconcilia disco ↔ Room. */
    fun importar(treeUri: Uri) {
        if (_uiState.value.importando != null) return
        _uiState.update {
            it.copy(importando = VoiceImportProgress(0, 0, 0, 0), error = null)
        }
        viewModelScope.launch {
            try {
                importer.import(treeUri) { progreso ->
                    _uiState.update { it.copy(importando = progreso) }
                }
                reconciliar()
            } catch (cancelada: CancellationException) {
                throw cancelada
            } catch (error: Exception) {
                _uiState.update {
                    it.copy(error = "No se pudo importar la voz: ${error.readableMessage()}")
                }
            } finally {
                _uiState.update { it.copy(importando = null) }
            }
        }
    }

    /** Descarga la voz [id] de su fuente preferida (GitHub si existe). */
    fun onDescargarVoz(id: String) {
        val voz = catalogo.firstOrNull { it.id == id } ?: return
        iniciarDescarga(voz, voz.fuentes.firstOrNull()?.origen)
    }

    /** Descarga la voz [id] del mirror de Hugging Face (alternativa). */
    fun onDescargaAlternativa(id: String) {
        val voz = catalogo.firstOrNull { it.id == id } ?: return
        iniciarDescarga(voz, OrigenDeVoz.HUGGINGFACE_ARCHIVOS)
    }

    /** Cancela la descarga en curso; el `.part` de GitHub queda reanudable. */
    fun onCancelarDescarga() {
        descargaJob?.cancel()
    }

    /** Reproduce la muestra [url] en streaming (corta la anterior y la local). */
    fun onReproducirMuestra(url: String) {
        detenerPreview()
        try {
            preview.reproducir(url)
        } catch (error: Exception) {
            _uiState.update { it.copy(error = error.readableMessage()) }
        }
    }

    /** Corta la muestra en streaming que esté sonando. */
    fun onDetenerMuestra() {
        preview.detener()
    }

    /**
     * Prueba en el dispositivo la voz [id] con su propio hablante.
     *
     * Resuelve la config con [VoiceResolver.findInstalled] (nunca la voz por
     * defecto), así cada Kokoro sintetiza su speakerId, y sintetiza la frase
     * fija de [com.artur282.aurea.voz.preview.FraseDeMuestra]. No navega: el
     * audio sale por el AudioTrack del pipeline local.
     */
    fun onProbarVoz(id: String) {
        val voz = _uiState.value.voces.firstOrNull { it.id == id && it.installed } ?: return
        preview.detener()
        val peticion = ++peticionPreview
        _uiState.update {
            it.copy(
                previewLocalSonando = voz.id,
                previewLocalPreparando = true,
                previewLocalError = null,
            )
        }
        viewModelScope.launch {
            try {
                val muestra = withContext(ioDispatcher) {
                    SeleccionDePreviewLocal.para(roots, voz.id, voz.name)
                }
                if (peticion != peticionPreview) return@launch
                if (muestra == null) {
                    publicarErrorDePreview(
                        "No se encontró el paquete de ${voz.name} en el dispositivo.",
                        peticion,
                    )
                    return@launch
                }
                val velocidad = settings.velocidadPorDefecto.first()
                if (peticion != peticionPreview) return@launch
                previewLocal.iniciar(
                    clave = voz.id,
                    configVoz = muestra.config,
                    velocidad = velocidad,
                    textos = listOf(muestra.texto),
                )
            } catch (cancelada: CancellationException) {
                throw cancelada
            } catch (error: Exception) {
                publicarErrorDePreview(
                    "No se pudo preparar la muestra: " +
                        (error.message?.takeIf { it.isNotBlank() }
                            ?: error::class.java.simpleName),
                    peticion,
                )
            }
        }
    }

    /** Publica un fallo de la prueba local sólo si sigue vigente la petición. */
    private fun publicarErrorDePreview(mensaje: String, peticion: Int) {
        if (peticion != peticionPreview) return
        _uiState.update {
            it.copy(
                previewLocalSonando = null,
                previewLocalPreparando = false,
                previewLocalError = mensaje,
            )
        }
    }

    /** Corta la prueba local en curso y descarta una que aún se esté resolviendo. */
    fun detenerPreview() {
        peticionPreview++
        previewLocal.detener()
        _uiState.update {
            it.copy(
                previewLocalSonando = null,
                previewLocalPreparando = false,
                previewLocalError = null,
            )
        }
    }

    /** Abre la confirmación de borrado; el borrado real lo hace [confirmarBorrado]. */
    fun pedirBorrado(voz: VoiceInfo) {
        _uiState.update { it.copy(aBorrar = voz) }
    }

    fun cancelarBorrado() {
        _uiState.update { it.copy(aBorrar = null) }
    }

    /** Borra la carpeta de todas las raíces y su fila; nunca toca libros ni audio. */
    fun confirmarBorrado() {
        val voz = _uiState.value.aBorrar ?: return
        _uiState.update { it.copy(aBorrar = null, error = null) }
        viewModelScope.launch {
            try {
                withContext(Dispatchers.IO) { VoiceCatalog.deleteDirectories(roots, voz.id) }
                voices.delete(voz.id)
            } catch (cancelada: CancellationException) {
                throw cancelada
            } catch (error: Exception) {
                _uiState.update { it.copy(error = error.readableMessage()) }
            } finally {
                reconciliar()
            }
        }
    }

    /** Fija [id] como voz por defecto (persistida en DataStore). */
    fun marcarPredeterminada(id: String) {
        viewModelScope.launch { settings.setVozPorDefecto(id) }
    }

    /** Relee el disco y Room; la usa la UI al abrir y los tests al montar. */
    fun refrescar() {
        viewModelScope.launch { reconciliar() }
    }

    override fun onCleared() {
        descargaJob?.cancel()
        preview.liberar()
        previewLocal.close()
        super.onCleared()
    }

    private fun iniciarDescarga(voz: VozRemota, origen: OrigenDeVoz?) {
        if (descargaJob?.isActive == true) return
        val fuente = voz.fuentes.firstOrNull { it.origen == origen }
            ?: voz.fuentes.firstOrNull()
            ?: return
        actualizarRemota(voz.id) {
            it.copy(
                descarga = ProgresoDeDescarga(
                    vozId = voz.id,
                    fuente = fuente.origen,
                    fase = FaseDeDescarga.DESCARGANDO,
                    bytes = 0,
                    totalBytes = fuente.sizeBytes,
                    archivosHechos = 0,
                    archivosTotales = if (fuente.origen == OrigenDeVoz.HUGGINGFACE_ARCHIVOS) 0 else 1,
                ),
                error = null,
                ofreceAlternativa = false,
            )
        }
        descargaJob = viewModelScope.launch {
            try {
                withContext(ioDispatcher) {
                    descargador.descargar(voz, fuente) { progreso ->
                        actualizarRemota(progreso.vozId) { it.copy(descarga = progreso) }
                    }
                }
                reconciliar()
                actualizarRemota(voz.id) { it.copy(descarga = null) }
            } catch (cancelada: CancellationException) {
                actualizarRemota(voz.id) { it.copy(descarga = null) }
                throw cancelada
            } catch (error: Exception) {
                val alternativa = fuente.origen == OrigenDeVoz.GITHUB_TARBZ2 &&
                    voz.fuentes.any { it.origen == OrigenDeVoz.HUGGINGFACE_ARCHIVOS }
                actualizarRemota(voz.id) {
                    it.copy(
                        descarga = null,
                        error = error.readableMessage(),
                        ofreceAlternativa = alternativa,
                    )
                }
            }
        }
    }

    private fun observarVozPredeterminada() {
        viewModelScope.launch {
            settings.vozPorDefecto.collect { id ->
                _uiState.update { it.copy(predeterminada = id) }
            }
        }
    }

    private fun observarMuestra() {
        viewModelScope.launch {
            preview.urlSonando.collect { url ->
                _uiState.update { it.copy(muestraSonando = url) }
            }
        }
    }

    private fun observarPreviewLocal() {
        viewModelScope.launch {
            previewLocal.estado.collect { estado ->
                val clave = previewLocal.clave.value
                _uiState.update { it.conPreviewLocal(clave, estado) }
            }
        }
    }

    private fun actualizarRemota(
        id: String,
        transformar: (EstadoVozRemota) -> EstadoVozRemota,
    ) {
        _uiState.update { estado ->
            estado.copy(
                catalogoRemoto = estado.catalogoRemoto.map { remota ->
                    if (remota.voz.id == id) transformar(remota) else remota
                },
            )
        }
    }

    /**
     * Reconcilia disco ↔ Room en E/S y publica la lista ordenada.
     *
     * Sólo las voces con las 3 piezas se anotan; las incompletas se listan
     * (`installed = false`) para poder borrarlas, pero no generan fila. La
     * primera voz completa pasa a ser la predeterminada si no hay ninguna
     * válida elegida. En el mismo paso se marca qué voces del catálogo remoto
     * están ya instaladas (badge «Instalada», sin botón de descarga).
     */
    private suspend fun reconciliar() = reconciliarMutex.withLock {
        val (catalogoLocal, idsInstaladas) = withContext(Dispatchers.IO) {
            val conocidas = voices.observeAll().first().associateBy { it.id }
            val voces = VoiceCatalog.scan(roots, conocidas)
            val completas = voces.filter { it.installed }
            completas.forEach { info ->
                voices.upsert(
                    VoiceEntity(
                        id = info.id,
                        name = info.name,
                        language = info.language,
                        sizeBytes = info.sizeBytes,
                        speakerId = info.speakerId,
                        installedAt = conocidas[info.id]?.installedAt ?: ahora(),
                    ),
                )
            }
            val vigentes = completas.map { it.id }.toSet()
            conocidas.values.filterNot { it.id in vigentes }.forEach { voices.delete(it.id) }
            voces to vigentes
        }
        val predeterminada = _uiState.value.predeterminada
            ?.takeIf { it in idsInstaladas }
            ?: catalogoLocal.firstOrNull { it.installed }?.id
        if (predeterminada != _uiState.value.predeterminada) {
            settings.setVozPorDefecto(predeterminada)
        }
        _uiState.update {
            it.copy(
                voces = VoiceCatalog.ordenar(catalogoLocal, it.orden),
                cargando = false,
                catalogoRemoto = it.catalogoRemoto.map { remota ->
                    remota.copy(instalada = remota.voz.id in idsInstaladas)
                },
            )
        }
    }

    private fun Throwable.readableMessage(): String = MensajeDeRed.desde(this)

    companion object {

        /** Cablea la pantalla con el contenedor de la app (producción). */
        fun factory(app: AureaApp): ViewModelProvider.Factory = viewModelFactory {
            initializer {
                VocesViewModel(
                    application = app,
                    voices = app.voices,
                    settings = app.settings,
                    descargador = DescargadorDeVocesHttp(
                        red = app.descargadorHttp,
                        voicesRoot = File(app.filesDir, VoiceResolver.VOICES_DIR),
                    ),
                    preview = ExoPlayerMuestra(app),
                )
            }
        }
    }
}

/**
 * Proyecta el estado de [VoicePreview] en la pantalla.
 *
 * Es pura a propósito: los tests JVM comprueban, sin Android ni motor, que la
 * voz pedida es la que alterna a «Detener», que la fase de preparación se
 * distingue del audio y que un fallo libera la tarjeta y publica el mensaje.
 */
internal fun VocesUiState.conPreviewLocal(
    clave: String?,
    estado: EstadoDeMuestra,
): VocesUiState = when (estado) {
    EstadoDeMuestra.Inactivo -> copy(
        previewLocalSonando = null,
        previewLocalPreparando = false,
    )
    EstadoDeMuestra.Preparando -> copy(
        previewLocalSonando = clave,
        previewLocalPreparando = true,
        previewLocalError = null,
    )
    EstadoDeMuestra.Sonando -> copy(
        previewLocalSonando = clave,
        previewLocalPreparando = false,
        previewLocalError = null,
    )
    is EstadoDeMuestra.Error -> copy(
        previewLocalSonando = null,
        previewLocalPreparando = false,
        previewLocalError = estado.mensaje,
    )
}

/** ¿[id] es una de las 3 voces del paquete Kokoro que comparte descarga? */
internal fun esPaqueteKokoroCompartido(id: String): Boolean =
    KokoroSpanishVoices.parse(id)?.first == KokoroSpanishVoices.PACKAGE_ID
