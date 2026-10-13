package com.artur282.audilibros.voz

import android.app.Application
import android.net.Uri
import android.util.Log
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.artur282.audilibros.AudilibrosApp
import com.artur282.audilibros.core.model.ExtractedChapter
import com.artur282.audilibros.core.model.Utterance
import com.artur282.audilibros.core.text.BookSegmenter
import com.artur282.audilibros.core.text.TextNormalizer
import com.artur282.audilibros.tts.AudioPlayer
import com.artur282.audilibros.tts.SpeechPipeline
import com.artur282.audilibros.tts.TtsEngine
import com.artur282.audilibros.tts.VoiceFiles
import java.io.File
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** Estado observable de la pantalla de voz. */
sealed interface UiState {
    /** No hay ninguna voz provisionada en ninguna raíz de voces. */
    data object SinVoz : UiState

    /** El usuario eligió una carpeta y [VoiceImporter] la está copiando. */
    data class Importando(val progreso: VoiceImportProgress) : UiState

    /** Cargando el modelo en sherpa-onnx (~21 s en emulador). */
    data object CreandoMotor : UiState

    /** Motor cargado y listo para leer. */
    data class Listo(val nombreVoz: String) : UiState

    /** Lectura en curso; [frase] va de 1 a [total]. */
    data class Leyendo(val frase: Int, val total: Int) : UiState

    /** Lectura terminada con el resumen de calidad medido por el pipeline. */
    data class Terminado(
        val frases: Int,
        val audioMs: Long,
        val maxGapMs: Long,
        val underruns: Int,
    ) : UiState

    /** Algo falló; [mensaje] es lo que verá el usuario. */
    data class Error(val mensaje: String) : UiState
}

/**
 * Dueño del ciclo de vida del motor TTS y del pipeline de lectura.
 *
 * El motor tarda ~21 s en cargar y la síntesis es bloqueante, así que **todo**
 * ese trabajo va en [Dispatchers.Default]; la UI sólo observa [estado]. La voz
 * se resuelve en este orden: `filesDir/voices` y después cada
 * `getExternalMediaDirs()/voices`, buscando el subdirectorio válido más
 * reciente (ver [VoiceFiles]).
 *
 * **Cargas serializadas:** sólo puede haber una carga de motor activa. Cada
 * [iniciar] cancela y espera (`cancelAndJoin`) a la anterior y entra en
 * [loadMutex], de modo que la última petición gana y nunca hay dos motores
 * compitiendo por instalarse; además una importación cancela la carga en vuelo
 * antes de tocar el estado. Antes de cerrar un motor anterior siempre se para
 * el pipeline que lo usa ([reemplazarMotor]).
 *
 * El párrafo fijo pasa por el pipeline real de la fase 1:
 * `TextNormalizer.normalize` **antes** de `BookSegmenter.segment`. El orden
 * importa: la normalización reescribe el texto (abreviaturas, números,
 * espacios, guiones de final de línea), así que segmentar después garantiza
 * que cada [Utterance.text] es exactamente lo que se sintetiza y que sus
 * `charStart`/`charEnd` apuntan al texto normalizado. Al revés, los offsets
 * quedarían sobre el texto original y la normalización podría cambiar dónde
 * acaba una frase después de haberla cortado.
 */
class VozViewModel(
    application: Application,
    private val defaultVoiceId: suspend () -> String? = { null },
) : AndroidViewModel(application) {

    /** Vista pública del párrafo (el original, para mostrar en pantalla). */
    val parrafo: String = PARRAFO_QUIJOTE

    val totalFrases: Int get() = utterances.size

    private val utterances: List<Utterance> = segmentarParrafo(PARRAFO_QUIJOTE)

    private val _estado = MutableStateFlow<UiState>(UiState.SinVoz)
    val estado: StateFlow<UiState> = _estado.asStateFlow()

    private val voicesRoots: List<File> = VoiceResolver.roots(application)
    private val importer = VoiceImporter(application, voicesRoots.first())

    private val engineLock = Any()
    private var engine: TtsEngine? = null
    private var voiceName: String? = null
    private var pipeline: SpeechPipeline? = null
    private var readingJob: Job? = null

    @Volatile
    private var cleared = false

    private val loadMutex = Mutex()

    @Volatile
    private var loadJob: Job? = null

    @Volatile
    private var importEnCurso = false

    private val shutdownScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    @Volatile
    private var stoppedByUser = false

    init {
        iniciar()
    }

    /**
     * (Re)busca la voz y carga el motor fuera del hilo principal.
     *
     * Cancela y espera a la carga anterior antes de empezar: la última llamada
     * gana y [loadMutex] impide que dos cargas construyan motores a la vez.
     */
    fun iniciar() {
        val anterior = loadJob
        _estado.value = UiState.CreandoMotor
        loadJob = viewModelScope.launch(Dispatchers.Default) {
            anterior?.cancelAndJoin()
            loadMutex.withLock { cargarVoz() }
        }
    }

    private suspend fun cargarVoz() {
        importer.cleanStaleImports()
        val config = VoiceSelection(
            roots = voicesRoots,
            voiceIdForBook = { null },
            defaultVoiceId = defaultVoiceId,
        ).select(bookId = null)
        if (config == null) {
            publicarSiSigueCargando(UiState.SinVoz)
            return
        }
        try {
            val nuevoMotor = TtsEngine(config)
            if (!currentCoroutineContext().isActive || cleared) {
                nuevoMotor.close()
                return
            }
            reemplazarMotor(
                nuevoMotor = nuevoMotor,
                nombreVoz = config.modelPath.parentFile?.name ?: FALLBACK_VOICE_NAME,
            )
            publicarSiSigueCargando(UiState.Listo(nombreDeVoz()))
        } catch (error: CancellationException) {
            throw error
        } catch (error: Exception) {
            publicarSiSigueCargando(
                UiState.Error("No se pudo crear el motor: ${error.readableMessage()}"),
            )
        }
    }

    /** Lee el párrafo entero con una instancia nueva de pipeline. */
    fun leer() {
        if (readingJob?.isActive == true) return
        stoppedByUser = false
        readingJob = viewModelScope.launch(Dispatchers.Default) {
            val (lectura, reproductor, sampleRate) = synchronized(engineLock) {
                val motor = engine ?: return@launch
                val player = AudioPlayer(motor.sampleRate)
                Triple(SpeechPipeline(motor, player).also { pipeline = it }, player, motor.sampleRate)
            }
            val progreso = launch { publicarProgreso(lectura) }
            try {
                _estado.value = UiState.Leyendo(frase = 1, total = utterances.size)
                lectura.play(utterances)
                val completada = lectura.awaitCompletion(READ_TIMEOUT_MS)
                val underruns = reproductor.underrunCount
                val informes = lectura.reports
                _estado.value = when {
                    completada -> {
                        val terminado = UiState.Terminado(
                            frases = informes.size,
                            audioMs = informes.sumOf { it.frames.toLong() } *
                                MILLIS_PER_SECOND / sampleRate,
                            maxGapMs = informes.maxOfOrNull { it.gapMs } ?: 0L,
                            underruns = underruns,
                        )
                        emitirInforme(terminado)
                        terminado
                    }
                    stoppedByUser -> UiState.Listo(nombreDeVoz())
                    else -> UiState.Error(
                        "La lectura se interrumpió: " +
                            (lectura.failureReason?.readableMessage() ?: "tiempo agotado"),
                    )
                }
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                _estado.value = if (stoppedByUser) {
                    UiState.Listo(nombreDeVoz())
                } else {
                    UiState.Error("La lectura falló: ${error.readableMessage()}")
                }
            } finally {
                progreso.cancel()
                lectura.stop()
                synchronized(engineLock) { if (pipeline === lectura) pipeline = null }
            }
        }
    }

    /**
     * Emite la línea `TOTAL …` de la lectura terminada: a Logcat (para
     * `adb logcat -s $REPORT_TAG:V`) y a `filesDir/$REPORT_FILE_NAME`
     * (sobrescrito), la evidencia que pide el runbook del S23.
     */
    private fun emitirInforme(terminado: UiState.Terminado) {
        val linea = formatoTotal(terminado)
        Log.i(REPORT_TAG, linea)
        runCatching {
            File(getApplication<Application>().filesDir, REPORT_FILE_NAME)
                .writeText("$linea\n")
        }.onFailure { error ->
            Log.w(REPORT_TAG, "No se pudo escribir $REPORT_FILE_NAME", error)
        }
    }

    /** Pide al pipeline en curso que se detenga; el estado vuelve a [UiState.Listo]. */
    fun parar() {
        stoppedByUser = true
        val activa = synchronized(engineLock) { pipeline } ?: return
        viewModelScope.launch(Dispatchers.Default) { activa.stop() }
    }

    /**
     * Importa con SAF la carpeta elegida y recarga el motor al terminar.
     *
     * Publica [UiState.Importando] de inmediato (a prueba de doble toque) y
     * cancela la carga en vuelo: sus publicaciones quedan descartadas por
     * [publicarSiSigueCargando] y no pueden pisar el estado de la importación.
     */
    fun importarVoz(treeUri: Uri) {
        if (importEnCurso) return
        importEnCurso = true
        loadJob?.cancel()
        _estado.value = UiState.Importando(VoiceImportProgress(0, 0, 0, 0))
        viewModelScope.launch(Dispatchers.IO) {
            try {
                importer.import(treeUri) { progreso ->
                    _estado.value = UiState.Importando(progreso)
                }
                iniciar()
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                _estado.value = UiState.Error(
                    "No se pudo importar la voz: ${error.readableMessage()}",
                )
            } finally {
                importEnCurso = false
            }
        }
    }

    /**
     * Libera motor y pipeline **sin bloquear** al llamador.
     *
     * El `stop` del pipeline espera hasta 2 s por hilo, así que el apagado
     * corre en [shutdownScope]: primero se para el pipeline y después se cierra
     * el motor, de modo que ningún hilo productor pueda usar el motor ya
     * liberado. La captura bajo [engineLock] evita perder el motor si una carga
     * estaba instalándolo justo al limpiar el ViewModel.
     */
    override fun onCleared() {
        stoppedByUser = true
        val motor: TtsEngine?
        val lectura: SpeechPipeline?
        synchronized(engineLock) {
            cleared = true
            motor = engine
            engine = null
            lectura = pipeline
        }
        shutdownScope.launch {
            lectura?.stop()
            motor?.close()
        }
    }

    /**
     * Instala [nuevoMotor] y cierra el anterior, parando antes su pipeline.
     * No suspende: la cancelación no puede dejarlo a medias.
     */
    private fun reemplazarMotor(nuevoMotor: TtsEngine, nombreVoz: String) {
        val anterior: TtsEngine?
        val lectura: SpeechPipeline?
        synchronized(engineLock) {
            if (cleared) {
                nuevoMotor.close()
                return
            }
            anterior = engine
            lectura = pipeline
            engine = nuevoMotor
            voiceName = nombreVoz
        }
        if (anterior == null) return
        stoppedByUser = true
        lectura?.stop()
        anterior.close()
    }

    private suspend fun publicarProgreso(lectura: SpeechPipeline) {
        while (currentCoroutineContext().isActive) {
            delay(PROGRESS_POLL_MS)
            val sintetizadas = lectura.reports.size
            _estado.update { actual ->
                if (actual is UiState.Leyendo) {
                    UiState.Leyendo(
                        frase = (sintetizadas + 1).coerceAtMost(utterances.size),
                        total = utterances.size,
                    )
                } else {
                    actual
                }
            }
        }
    }

    /** Publica sólo si la carga sigue en curso, para no pisar una importación. */
    private fun publicarSiSigueCargando(nuevo: UiState) {
        _estado.update { actual -> if (actual is UiState.CreandoMotor) nuevo else actual }
    }

    private fun nombreDeVoz(): String = voiceName ?: FALLBACK_VOICE_NAME

    private fun segmentarParrafo(parrafo: String): List<Utterance> {
        val normalizado = TextNormalizer.normalize(parrafo)
        return BookSegmenter.segment(
            ExtractedChapter(index = 0, title = null, paragraphs = listOf(normalizado)),
        )
    }

    private fun Throwable.readableMessage(): String =
        message?.takeIf { it.isNotBlank() } ?: this::class.java.simpleName

    companion object {
        const val FALLBACK_VOICE_NAME = "voz"

        /** Tag y fichero del resumen que verifica el runbook del S23. */
        const val REPORT_TAG = "VoiceReport"
        const val REPORT_FILE_NAME = "voice-report.txt"
        const val MILLIS_PER_SECOND = 1000L

        /** Margen amplio: en emulador el motor tarda ~21 s y la síntesis es lenta. */
        const val READ_TIMEOUT_MS = 180_000L
        const val PROGRESS_POLL_MS = 200L

        /** Cablea la pantalla con el contenedor de la app (voz por defecto). */
        fun factory(app: AudilibrosApp): ViewModelProvider.Factory = viewModelFactory {
            initializer {
                VozViewModel(app) { app.settings.vozPorDefecto.first() }
            }
        }
    }
}

/** Línea estable del resumen de lectura que buscan Logcat y `voice-report.txt`. */
internal fun formatoTotal(terminado: UiState.Terminado): String =
    "TOTAL frases=${terminado.frases} audio_ms=${terminado.audioMs} " +
        "max_gap_ms=${terminado.maxGapMs} underruns=${terminado.underruns}"

/**
 * Párrafo público del comienzo del Quijote (dominio público, 1605), elegido
 * como texto fijo de la fase 2: frases reales con abreviaturas y puntuación
 * variada para que el pipeline de `:core` trabaje en serio. Supera los 1400
 * caracteres para que una pulsación de «Leer» rinda > 60 s de audio a la
 * velocidad medida de la voz (~20,6 caracteres/s).
 */
internal val PARRAFO_QUIJOTE =
    "En un lugar de la Mancha, de cuyo nombre no quiero acordarme, no ha mucho " +
        "tiempo que vivía un hidalgo de los de lanza en astillero, adarga " +
        "antigua, rocín flaco y galgo corredor. Una olla de algo más vaca que " +
        "carnero, salpicón las más noches, duelos y quebrantos los sábados, " +
        "lantejas los viernes, algún palomino de añadidura los domingos, " +
        "consumían las tres partes de su hacienda. El resto della concluían " +
        "sayo de velarte, calzas de velludo para las fiestas, con sus pantuflas " +
        "de lo mesmo, y los días de entresemana se honraba con su vellorí de lo " +
        "más fino. Tenía en su casa una ama que pasaba de los cuarenta y una " +
        "sobrina que no llegaba a los veinte, y un mozo de campo y plaza que " +
        "así ensillaba el rocín como tomaba la podadera. Frisaba la edad de " +
        "nuestro hidalgo con los cincuenta años. Era de complexión recia, seco " +
        "de carnes, enjuto de rostro y gran madrugador y amigo de la caza. " +
        "Quieren decir que tenía el sobrenombre de Quijada, o Quesada, que en " +
        "esto hay alguna diferencia en los autores que deste caso escriben, " +
        "aunque por conjeturas verosímiles se deja entender que se llamaba " +
        "Quejana. Pero esto importa poco a nuestro cuento: basta que en la " +
        "narración dél no se salga un punto de la verdad. Es, pues, de saber " +
        "que este sobredicho hidalgo, los ratos que estaba ocioso, que eran " +
        "los más del año, se daba a leer libros de caballerías, con tanta " +
        "afición y gusto, que olvidó casi de todo punto el ejercicio de la " +
        "caza y aun la administración de su hacienda. Y llegó a tanto su " +
        "curiosidad y desatino en esto, que vendió muchas hanegas de tierra " +
        "de sembradura para comprar libros de caballerías en que leer, y así, " +
        "llevó a su casa todos cuantos pudo haber dellos."
