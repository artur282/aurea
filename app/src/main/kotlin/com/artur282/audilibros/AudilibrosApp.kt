package com.artur282.audilibros

import android.app.Application
import android.content.pm.PackageInfo
import android.os.Build
import android.util.Log
import androidx.work.Configuration
import androidx.work.WorkManager
import com.artur282.audilibros.almacenamiento.BibliotecaPublica
import com.artur282.audilibros.almacenamiento.BibliotecaPublicaMediaStore
import com.artur282.audilibros.almacenamiento.CacheManager
import com.artur282.audilibros.almacenamiento.ExportadorDeAudio
import com.artur282.audilibros.almacenamiento.ExportarAudiobooks
import com.artur282.audilibros.biblioteca.BookDataCleaner
import com.artur282.audilibros.biblioteca.BookImporter
import com.artur282.audilibros.biblioteca.CoverStore
import com.artur282.audilibros.biblioteca.ImportadorBiblioteca
import com.artur282.audilibros.biblioteca.ImportadorDeApp
import com.artur282.audilibros.biblioteca.ListadorDeCarpetaDocumentFile
import com.artur282.audilibros.biblioteca.SafDocumentOpener
import com.artur282.audilibros.conversion.BookIntake
import com.artur282.audilibros.conversion.ChapterWorkerFactory
import com.artur282.audilibros.conversion.ConversionDependencies
import com.artur282.audilibros.conversion.ConversionQueue
import com.artur282.audilibros.conversion.ConversionStorage
import com.artur282.audilibros.conversion.EpubChapterSource
import com.artur282.audilibros.conversion.WorkManagerScheduler
import com.artur282.audilibros.core.text.PronunciationDictionary
import com.artur282.audilibros.core.text.PronunciationDictionaryJson
import com.artur282.audilibros.crash.CrashContext
import com.artur282.audilibros.crash.CrashRecorder
import com.artur282.audilibros.crash.LogcatTail
import com.artur282.audilibros.crash.crashDestinations
import com.artur282.audilibros.data.AudilibrosDatabase
import com.artur282.audilibros.data.BookRepository
import com.artur282.audilibros.data.BookmarkRepository
import com.artur282.audilibros.data.ChapterRepository
import com.artur282.audilibros.data.CollectionRepository
import com.artur282.audilibros.data.ConversionJobRepository
import com.artur282.audilibros.data.ListeningSessionRepository
import com.artur282.audilibros.data.ProgressRepository
import com.artur282.audilibros.data.VoiceRepository
import com.artur282.audilibros.data.settings.SettingsRepository
import com.artur282.audilibros.descargas.BookDownloader
import com.artur282.audilibros.gutendex.ClienteGutendex
import com.artur282.audilibros.gutendex.ClienteGutendexHttp
import com.artur282.audilibros.lector.FuenteDeTextoDeApp
import com.artur282.audilibros.lector.FuenteDeTextoDeLibro
import com.artur282.audilibros.lector.LectorTextCache
import com.artur282.audilibros.pdf.PdfBoxInspector
import com.artur282.audilibros.pdf.PdfBoxTextProvider
import com.artur282.audilibros.playback.EffectsState
import com.artur282.audilibros.playback.PlaybackConnection
import com.artur282.audilibros.red.DescargadorHttp
import com.artur282.audilibros.red.DescargadorHttpUrlConnection
import java.io.File
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first

/**
 * Contenedor de la app: base de datos, repositorios, cola de conversión e
 * importador de biblioteca.
 *
 * Implementa [Configuration.Provider] para entregar a WorkManager el
 * [ChapterWorkerFactory] que construye el Worker con sus dependencias. Por eso
 * el manifiesto elimina el arranque automático de WorkManager
 * (`WorkManagerInitializer`): la configuración con factoría propia se aplica en
 * la inicialización bajo demanda.
 *
 * [conversionQueue] la arranca `MainActivity` al abrir la app (recuperación de
 * trabajos interrumpidos + observación de la cola), no el proceso en segundo
 * plano: así los tests instrumentados no tocan la cola real.
 */
class AudilibrosApp : Application(), Configuration.Provider {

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
    }

    /** Base de datos Room compartida por todos los repositorios. */
    val db: AudilibrosDatabase by lazy { AudilibrosDatabase.create(this) }

    /** Cola de conversión que la UI observa y programa. */
    val conversionQueue: ConversionQueue by lazy {
        ConversionQueue(
            conversionJobs,
            WorkManagerScheduler(WorkManager.getInstance(this)),
            applicationScope,
            isAppForeground = { appForegroundState.isInForeground },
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
    val bookIntake: BookIntake by lazy { BookIntake(storage, books, conversionQueue) }

    /**
     * Descarga HTTPS reanudable por `Range`, con `User-Agent` identificable.
     * Sólo la usan las pantallas de descarga manual (Gutenberg, voces).
     */
    val descargadorHttp: DescargadorHttp by lazy { DescargadorHttpUrlConnection() }

    /** Búsqueda paginada en Gutendex (Project Gutenberg), con ritmo y caché. */
    val clienteGutendex: ClienteGutendex by lazy {
        ClienteGutendexHttp(descargadorHttp)
    }

    /**
     * Copia pública en `Download/Audilibros/` (MediaStore, API 29+). En API
     * 26–28 devuelve `null` y la pantalla ofrece «Guardar en…».
     */
    val bibliotecaPublica: BibliotecaPublica by lazy { BibliotecaPublicaMediaStore(this) }

    /** Descarga + integridad + copia pública + auto-alta de un EPUB público. */
    val bookDownloader: BookDownloader by lazy {
        BookDownloader(
            http = descargadorHttp,
            importer = { documento -> bookImporter.importDocuments(listOf(documento)) },
            publica = bibliotecaPublica,
            descargasDir = File(filesDir, "descargas"),
        )
    }

    /** Exporta el audio convertido a la carpeta pública `Audiobooks/`. */
    val exportarAudiobooks: ExportadorDeAudio by lazy {
        ExportarAudiobooks(this, storage.audioRoot)
    }

    /** Puerta de importación de la Biblioteca: SAF múltiple o carpeta. */
    val importadorBiblioteca: ImportadorBiblioteca by lazy {
        ImportadorDeApp(
            importer = bookImporter,
            listador = ListadorDeCarpetaDocumentFile(this),
        )
    }

    override val workManagerConfiguration: Configuration
        get() = Configuration.Builder()
            .setWorkerFactory(ChapterWorkerFactory(conversionDependencies))
            .build()

    private val applicationScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    private val storage: ConversionStorage by lazy { ConversionStorage(filesDir) }

    private val coverStore: CoverStore by lazy { CoverStore(filesDir) }

    private val conversionDependencies: ConversionDependencies by lazy {
        ConversionDependencies(
            jobs = conversionJobs,
            chapters = EpubChapterSource(storage, ::diccionarioVigente),
            storage = storage,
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
     * `adb pull /sdcard/Android/data/com.artur282.audilibros/files/crashes/<fichero>`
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
        const val TAG = "AudilibrosApp"

        /** Carpeta interna de los informes de cierre inesperado. */
        const val CRASHES_DIR = "crashes"

        const val VERSION_UNKNOWN = "desconocida"
    }
}
