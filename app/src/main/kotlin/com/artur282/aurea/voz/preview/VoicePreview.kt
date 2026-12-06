package com.artur282.aurea.voz.preview

import com.artur282.aurea.core.model.Utterance
import com.artur282.aurea.data.BookEntity
import com.artur282.aurea.tts.AudioPlayer
import com.artur282.aurea.tts.SpeechPipeline
import com.artur282.aurea.tts.TtsConfig
import com.artur282.aurea.tts.TtsEngine
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.isActive
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.runInterruptible

/** Estado observable de la muestra de voz del detalle. */
sealed interface EstadoDeMuestra {

    /** No hay muestra en curso. */
    data object Inactivo : EstadoDeMuestra

    /** Cargando el motor o esperando el primer audio. */
    data object Preparando : EstadoDeMuestra

    /** La muestra se está reproduciendo. */
    data object Sonando : EstadoDeMuestra

    /** Algo falló; [mensaje] es lo que verá el usuario. */
    data class Error(val mensaje: String) : EstadoDeMuestra
}

/**
 * Muestra de voz del detalle: sintetiza unas pocas frases y las reproduce en
 * orden, sin crear capítulos ni sidecars.
 *
 * Todo el trabajo (carga del motor, síntesis y reproducción) corre en [scope],
 * que por defecto usa [Dispatchers.IO]. [iniciar] vuelve de inmediato y la UI
 * observa [estado]. [detener] cancela la muestra en curso y [close] libera el
 * scope; la pantalla debe llamar a [close] al salir.
 *
 * **Velocidad:** la conversión sintetiza a 1× y el reproductor global aplica la
 * velocidad al reproducir. Aquí no hay Media3: la velocidad vigente se aplica
 * al motor con `lengthScale` (menor escala = voz más rápida), de modo que la
 * muestra suena al mismo ritmo que tendrá el audiolibro.
 *
 * **Recursos:** el motor, el [AudioPlayer] y el [SpeechPipeline] se crean por
 * muestra y se liberan en el `finally` tanto al terminar como al detener. La
 * síntesis nativa no es interrumpible; [detener] corta el audio ya encolado y
 * espera (en segundo plano) a que el motor pueda cerrarse sin tocar memoria
 * liberada.
 */
class VoicePreview(
    private val scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.IO),
) : AutoCloseable {

    private val _estado = MutableStateFlow<EstadoDeMuestra>(EstadoDeMuestra.Inactivo)

    /** Estado actual de la muestra; la UI lo colecciona y pinta play/stop. */
    val estado: StateFlow<EstadoDeMuestra> = _estado.asStateFlow()

    private var trabajo: Job? = null
    private var libroActual: String? = null
    private var cerrado = false

    /** Token de la muestra vigente: un trabajo viejo no pisa el estado nuevo. */
    private var token: Any? = null

    /**
     * Sintetiza y reproduce [textos] con [configVoz] y [velocidad].
     *
     * [book] identifica el libro de la muestra: una segunda llamada para el
     * mismo libro mientras prepara o suena no duplica el trabajo.
     *
     * @param textos frases ya seleccionadas y normalizadas (ver
     *   [SeleccionDeMuestra]); las vacías se ignoran.
     */
    fun iniciar(
        book: BookEntity,
        configVoz: TtsConfig,
        velocidad: Float,
        textos: List<String>,
    ) {
        if (cerrado) return
        val frases = textos.filter { it.isNotBlank() }
        if (frases.isEmpty()) {
            detener()
            _estado.value = EstadoDeMuestra.Error("No hay texto para la muestra")
            return
        }
        val estadoActual = _estado.value
        val sigueActiva = estadoActual is EstadoDeMuestra.Preparando ||
            estadoActual is EstadoDeMuestra.Sonando
        if (libroActual == book.id && sigueActiva) return
        detener()
        libroActual = book.id
        val miToken = Any()
        token = miToken
        _estado.value = EstadoDeMuestra.Preparando
        trabajo = scope.launch {
            var motor: TtsEngine? = null
            var reproductor: AudioPlayer? = null
            var lectura: SpeechPipeline? = null

            fun publicar(nuevo: EstadoDeMuestra) {
                if (token === miToken) _estado.value = nuevo
            }
            try {
                val config = configVoz.paraVelocidad(velocidad)
                val nuevoMotor = TtsEngine(config)
                motor = nuevoMotor
                currentCoroutineContext().ensureActive()
                val nuevoReproductor = AudioPlayer(nuevoMotor.sampleRate)
                reproductor = nuevoReproductor
                val pipeline = SpeechPipeline(nuevoMotor, nuevoReproductor)
                lectura = pipeline
                currentCoroutineContext().ensureActive()
                val utterances = frases.mapIndexed { index, frase ->
                    Utterance(
                        text = frase,
                        chapterIndex = 0,
                        paragraphIndex = index,
                        charStart = 0,
                        charEnd = frase.length,
                    )
                }
                currentCoroutineContext().ensureActive()
                pipeline.play(utterances)
                publicar(EstadoDeMuestra.Sonando)
                val termino = runInterruptible { pipeline.awaitCompletion(TIEMPO_MAXIMO_MS) }
                when {
                    termino -> publicar(EstadoDeMuestra.Inactivo)
                    currentCoroutineContext().isActive ->
                        publicar(EstadoDeMuestra.Error(pipeline.mensajeDeFallo()))
                }
            } catch (cancelada: CancellationException) {
                throw cancelada
            } catch (error: Exception) {
                if (currentCoroutineContext().isActive) {
                    publicar(
                        EstadoDeMuestra.Error(
                            "No se pudo escuchar la muestra: " + mensajeBreve(error),
                        ),
                    )
                }
            } finally {
                lectura?.stop()
                if (lectura == null) reproductor?.release()
                motor?.close()
            }
        }
    }

    /** Corta la muestra en curso y vuelve a [EstadoDeMuestra.Inactivo]. */
    fun detener() {
        token = null
        trabajo?.cancel()
        trabajo = null
        libroActual = null
        _estado.value = EstadoDeMuestra.Inactivo
    }

    /** Detiene la muestra y libera el scope; no se puede volver a iniciar. */
    override fun close() {
        cerrado = true
        detener()
        scope.cancel()
    }

    private fun SpeechPipeline.mensajeDeFallo(): String =
        "No se pudo reproducir la muestra: " +
            (failureReason?.let(::mensajeBreve) ?: "tiempo agotado")

    /**
     * Aplica la velocidad de escucha al motor: Kokoro usa `lengthScale` como
     * duración por fonema, así que la escala es inversa a la velocidad.
     */
    private fun TtsConfig.paraVelocidad(velocidad: Float): TtsConfig {
        val ritmo = velocidad.takeIf { it.isFinite() && it > 0f } ?: 1f
        val escala = lengthScale.takeIf { it > 0f } ?: 1f
        return copy(lengthScale = escala / ritmo)
    }

    private fun mensajeBreve(error: Throwable): String =
        error.message?.takeIf { it.isNotBlank() } ?: error::class.java.simpleName

    private companion object {
        /** Margen amplio: el motor tarda en cargar y la síntesis es lenta. */
        const val TIEMPO_MAXIMO_MS = 180_000L
    }
}
