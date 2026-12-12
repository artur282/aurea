package com.artur282.aurea

import android.app.ActivityManager
import android.app.Application
import android.content.pm.PackageInfo
import android.os.Build
import android.util.Log
import androidx.work.Configuration
import androidx.work.DelegatingWorkerFactory
import androidx.work.WorkManager
import com.artur282.aurea.almacenamiento.CacheManager
import com.artur282.aurea.actualizaciones.UpdateRepository
import com.artur282.aurea.actualizaciones.UpdateScheduler
import com.artur282.aurea.almacenamiento.ExportadorDeAudio
import com.artur282.aurea.almacenamiento.ExportarAudiobooks
import com.artur282.aurea.biblioteca.AureaBundleImporter
import com.artur282.aurea.biblioteca.BookDataCleaner
import com.artur282.aurea.biblioteca.BookImporter
import com.artur282.aurea.biblioteca.CoverStore
import com.artur282.aurea.biblioteca.ImportadorBiblioteca
import com.artur282.aurea.biblioteca.ImportadorDeApp
import com.artur282.aurea.biblioteca.ListadorDeCarpetaDocumentFile
import com.artur282.aurea.biblioteca.SafDocumentOpener
import com.artur282.aurea.conversion.BookIntake
import com.artur282.aurea.conversion.ChapterWorkerFactory
import com.artur282.aurea.conversion.ConversionDependencies
import com.artur282.aurea.conversion.ConversionQueue
import com.artur282.aurea.conversion.ConversionStorage
import com.artur282.aurea.conversion.EpubChapterSource
import com.artur282.aurea.conversion.WorkManagerScheduler
import com.artur282.aurea.tts.TtsEngine
import com.artur282.aurea.tts.TtsEnginePool
import com.artur282.aurea.core.text.PronunciationDictionary
import com.artur282.aurea.core.text.PronunciationDictionaryJson
import com.artur282.aurea.crash.CrashContext
import com.artur282.aurea.crash.CrashRecorder
import com.artur282.aurea.crash.LogcatTail
import com.artur282.aurea.voz.ProvisionamientoDeVoz
import com.artur282.aurea.voz.VoiceResolver
import com.artur282.aurea.crash.crashDestinations
import com.artur282.aurea.data.AureaDatabase
import com.artur282.aurea.data.BookRepository
import com.artur282.aurea.data.BookmarkRepository
import com.artur282.aurea.data.ChapterRepository
import com.artur282.aurea.data.CollectionRepository
import com.artur282.aurea.data.ConversionJobRepository
import com.artur282.aurea.data.ListeningSessionRepository
import com.artur282.aurea.data.ProgressRepository
import com.artur282.aurea.data.VoiceRepository
import com.artur282.aurea.data.settings.SettingsRepository
import com.artur282.aurea.lector.FuenteDeTextoDeApp
import com.artur282.aurea.lector.FuenteDeTextoDeLibro
import com.artur282.aurea.lector.LectorTextCache
import com.artur282.aurea.pdf.PdfBoxInspector
import com.artur282.aurea.pdf.PdfBoxTextProvider
import com.artur282.aurea.playback.EffectsState
import com.artur282.aurea.playback.PlaybackConnection
import com.artur282.aurea.red.DescargadorHttp
import com.artur282.aurea.red.DescargadorHttpUrlConnection
import java.io.File
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/**
 * Contenedor de la app: base de datos, repositorios, cola de conversión e
 * importador de biblioteca.
 *
 * Implementa [Configuration.Provider] para entregar a WorkManager las
 * factorías que construyen sus Workers (conversión y provisión de voz) con
 * sus dependencias. Por eso el manifiesto elimina el arranque automático de
 * WorkManager
 * (`WorkManagerInitializer`): la configuración con factoría propia se aplica en
 * la inicialización bajo demanda.
 *
 * [conversionQueue] la arranca `MainActivity` al abrir la app (recuperación de
 * trabajos interrumpidos + observación de la cola), no el proceso en segundo
 * plano: así los tests instrumentados no tocan la cola real.
 */
class AureaApp : Application(), Configuration.Provider {

    /** Estado de primer plano del proceso: lo consulta el cerrojo de la cola. */
    private val appForegroundState = AppForegroundState()

    /**
     * Primera cosa del proceso: instala el manejador global de cierres (sin él,
     * una excepción no capturada no deja rastro) y conecta el ciclo de vida que
     * la cola usa para no encolar capítulos en segundo plano.
     */
    override fun onCreate() {
        super.onCreate()
        installCrashRecorder()
        registerActivityLifecycleCallbacks(appForegroundState)
        applicationScope.launch {
            val automaticas = settings.actualizacionesAutomaticas.first()
            if (automaticas) {
                UpdateScheduler.programar(this@AureaApp)
            } else {
                UpdateScheduler.cancelar(this@AureaApp)
            }
        }
    }

    /** Base de datos Room compartida por todos los repositorios. */
    val db: AureaDatabase by lazy { AureaDatabase.create(this) }

    /** Cola de conversión que la UI observa y programa. */
    val conversionQueue: ConversionQueue by lazy {
        ConversionQueue(
            conversionJobs,
            WorkManagerScheduler(WorkManager.getInstance(this)),
            applicationScope,
            isAppForeground = { appForegroundState.isInForeground },
            vozDisponible = { VoiceResolver.resolve(this) != null },
            onIdle = { enginePool.close() },
        )
    }

    /** Estados por capítulo que la pantalla de conversión observa. */
    val conversionJobs: ConversionJobRepository by lazy {
        ConversionJobRepository(db.conversionJobDao())
    }

    /** Biblioteca: altas de importación y metadatos. */
    val books: BookRepository by lazy { BookRepository(db.bookDao()) }

    /** Capítulos de un libro para el detalle. */
    val chapters: ChapterRepository by lazy { ChapterRepository(db.chapterDao()) }

    /** Punto de reanudación que lee y escribe el reproductor de la fase 5. */
    val progress: ProgressRepository by lazy { ProgressRepository(db.progressDao()) }

    /** Sesiones de escucha que el servicio abre y cierra mientras suena. */
    val listeningSessions: ListeningSessionRepository by lazy {
        ListeningSessionRepository(db.listeningSessionDao())
    }

    /** Marcadores con nota del libro (fase 5, tarea 5). */
    val bookmarks: BookmarkRepository by lazy { BookmarkRepository(db.bookmarkDao()) }

    private val playbackConnectionDelegate = lazy {
        PlaybackConnection(this, conversionJobs, chapters, progress, books)
    }

    /** Puente de la UI con el servicio de reproducción de Media3. */
    val playbackConnection: PlaybackConnection by playbackConnectionDelegate

    /**
     * La conexión sólo si el reproductor ya se abrió alguna vez. El shell la
     * consulta para pintar el mini-player sin crear el `MediaController` (ni
     * enganchar el servicio) por el mero hecho de arrancar la app.
     */
    val playbackConnectionIfStarted: PlaybackConnection?
        get() = if (playbackConnectionDelegate.isInitialized()) {
            playbackConnectionDelegate.value
        } else {
            null
        }

    /** Catálogo de voces para asignar una a cada libro. */
    val voices: VoiceRepository by lazy { VoiceRepository(db.voiceDao()) }

    /**
     * Voz por defecto: si al arrancar no hay ninguna provisionada, encola en
     * WorkManager la descarga de la primera voz del catálogo y publica el progreso.
     */
    val provisionamientoDeVoz: ProvisionamientoDeVoz by lazy {
        ProvisionamientoDeVoz(
            context = this,
            workManager = WorkManager.getInstance(this),
            scope = applicationScope,
        )
    }

    /** Etiquetas y colecciones (chips del editor de metadatos). */
    val collections: CollectionRepository by lazy { CollectionRepository(db.collectionDao()) }

    /** Borrado de los ficheros de un libro (origen, portada, audio y sidecars). */
    val bookDataCleaner: BookDataCleaner by lazy { BookDataCleaner(storage) }

    /** Caché del texto de lectura (`filesDir/read/<bookId>/<cap>.json`). */
    val lectorTextCache: LectorTextCache by lazy { LectorTextCache(storage.readRoot) }

    /** Extracción del texto original (EPUB/PDF) para el modo lectura. */
    val fuenteDeTextoDeLibro: FuenteDeTextoDeLibro by lazy {
        FuenteDeTextoDeApp(PdfBoxTextProvider(this))
    }

    /** Caché de audio: uso real, límite configurable y desalojo LRU (fase 6). */
    val cacheManager: CacheManager by lazy { CacheManager(storage, conversionJobs) }

    /** Ajustes de UI persistidos en DataStore (por ahora, el tema). */
    val settings: SettingsRepository by lazy { SettingsRepository(this) }

    /**
     * Estado de los efectos de audio (EQ y graves) que el [PlaybackService]
     * escribe al aplicarlos sobre su reproductor y que Ajustes observa. El
     * servicio es el único escritor; la UI sólo lo lee.
     */
    val effectsState: MutableStateFlow<EffectsState> = MutableStateFlow(EffectsState())

    /** Importación de la biblioteca: SAF múltiple, metadatos, portada y cola. */
    val bookImporter: BookImporter by lazy {
        BookImporter(
            storage = storage,
            covers = coverStore,
            books = books,
            queue = conversionQueue,
            pdfInspector = PdfBoxInspector(this),
            openDocument = SafDocumentOpener(contentResolver),
        )
    }

    /** Alta de EPUB: identifica, copia a `filesDir/sources` y encola capítulos. */
    val bookIntake: BookIntake by lazy {
        BookIntake(storage, books, conversionQueue, PdfBoxInspector(this))
    }

    /**
     * Descarga HTTPS reanudable por `Range`, con `User-Agent` identificable.
     * Sólo la usa el catálogo de voces online.
     */
    val descargadorHttp: DescargadorHttp by lazy { DescargadorHttpUrlConnection() }

    /** Chequeo y descarga de la última release de GitHub. */
    val actualizaciones: UpdateRepository by lazy {
        UpdateRepository(this, descargadorHttp, BuildConfig.VERSION_NAME)
    }

    /** Exporta el audio convertido a la carpeta pública `Audiobooks/`. */
    val exportarAudiobooks: ExportadorDeAudio by lazy {
        ExportarAudiobooks(this, storage.audioRoot)
    }

    /** Importa bundles ZIP ya convertidos por Aurea Studio. */
    private val aureaBundleImporter by lazy {
        AureaBundleImporter(
            resolver = contentResolver,
            cacheDir = cacheDir,
            storage = storage,
            covers = coverStore,
            books = books,
            db = db,
        )
    }

    /** Puerta de importación de la Biblioteca: SAF múltiple o carpeta. */
    val importadorBiblioteca: ImportadorBiblioteca by lazy {
        ImportadorDeApp(
            importer = bookImporter,
            listador = ListadorDeCarpetaDocumentFile(this),
            bundleImporter = aureaBundleImporter,
        )
    }

    override val workManagerConfiguration: Configuration
        get() = Configuration.Builder()
            .setWorkerFactory(
                DelegatingWorkerFactory().apply {
                    addFactory(ChapterWorkerFactory(conversionDependencies))
                },
            )
            .build()

    private val applicationScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    private val storage: ConversionStorage by lazy { ConversionStorage(filesDir) }

    private val coverStore: CoverStore by lazy { CoverStore(filesDir) }

    /**
     * Motores TTS reutilizables entre capítulos. La cola los libera cuando no
     * queda trabajo (`ConversionQueue.onIdle`).
     */
    private val enginePool: TtsEnginePool by lazy {
        TtsEnginePool(
            maxEngines = motoresDeSintesis(),
            factory = { config -> TtsEngine(config) },
        )
    }

    /**
     * Frases que se sintetizan a la vez. VITS no escala con hilos intra-op, así
     * que el paralelismo se consigue con varias sesiones; en un móvil de RAM
     * baja se queda en una.
     */
    private fun motoresDeSintesis(): Int {
        val gestor = getSystemService(ActivityManager::class.java) ?: return 1
        return if (gestor.isLowRamDevice) 1 else MOTORES_DE_SINTESIS
    }

    private val conversionDependencies: ConversionDependencies by lazy {
        ConversionDependencies(
            jobs = conversionJobs,
            chapters = EpubChapterSource(storage, ::diccionarioVigente),
            storage = storage,
            enginePool = enginePool,
            parallelism = motoresDeSintesis(),
            voiceIdForBook = { bookId -> books.find(bookId)?.voiceId },
            defaultVoiceId = { settings.vozPorDefecto.first() },
            recordDuration = { bookId, chapterIndex, durationMs ->
                chapters.setDuration(bookId, chapterIndex, durationMs)
            },
        )
    }

    /**
     * Manejador global de excepciones no capturadas: escribe
     * `filesDir/crashes/crash-<timestamp>.txt` y, además, la misma copia en
     * `getExternalFilesDir("crashes")`, de donde se puede sacar con
     * `adb pull /sdcard/Android/data/com.artur282.aurea/files/crashes/<fichero>`
     * aunque el APK instalado sea un release no depurable. Después delega en el
     * manejador anterior (Android cierra el proceso ahí: no se cambia el
     * comportamiento del sistema, sólo se añade evidencia).
     */
    private fun installCrashRecorder() {
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler(
            CrashRecorder(
                crashesDirs = crashDestinations(
                    internalDir = File(filesDir, CRASHES_DIR),
                    externalDir = getExternalFilesDir(CRASHES_DIR),
                ),
                contextFactory = ::crashContext,
                previous = previous,
                logTail = LogcatTail::capture,
            ),
        )
    }

    private fun crashContext(timestampMillis: Long, threadName: String): CrashContext {
        val info = runCatching { packageManager.getPackageInfo(packageName, 0) }.getOrNull()
        return CrashContext(
            timestampMillis = timestampMillis,
            appVersion = "${info?.versionName ?: VERSION_UNKNOWN} (${info.versionCodeCompat()})",
            device = "${Build.MANUFACTURER} ${Build.MODEL}",
            apiLevel = Build.VERSION.SDK_INT,
            threadName = threadName,
        )
    }

    @Suppress("DEPRECATION")
    private fun PackageInfo?.versionCodeCompat(): Long = when {
        this == null -> 0L
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.P -> longVersionCode
        else -> versionCode.toLong()
    }

    /**
     * Diccionario de pronunciación que se aplica en la próxima conversión: sale
     * del JSON que guarda Ajustes. Un JSON corrupto no tumba la conversión
     * —la UI valida antes de escribir, así que no puede producirlo—: se
     * convierte sin reglas y se deja constancia en el log.
     */
    private suspend fun diccionarioVigente(): PronunciationDictionary =
        runCatching {
            PronunciationDictionary.of(
                PronunciationDictionaryJson.parse(settings.diccionarioPronunciacion.first()),
            )
        }.getOrElse { error ->
            Log.w(TAG, "Diccionario de pronunciación inválido: se convierte sin reglas", error)
            PronunciationDictionary.EMPTY
        }

    private companion object {
        /** Etiqueta de los avisos del contenedor de la app. */
        const val TAG = "AureaApp"

        /** Carpeta interna de los informes de cierre inesperado. */
        const val CRASHES_DIR = "crashes"

        const val VERSION_UNKNOWN = "desconocida"

        /**
         * Motores de síntesis en paralelo. VITS no escala con hilos intra-op;
         * 2 sesiones independientes ya usan dos núcleos. Subirlo multiplica la
         * memoria nativa (cada sesión ronda 200-400 MB).
         */
        const val MOTORES_DE_SINTESIS = 2
    }
}
