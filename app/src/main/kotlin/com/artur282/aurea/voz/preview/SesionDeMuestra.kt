package com.artur282.aurea.voz.preview

import com.artur282.aurea.core.model.Utterance
import com.artur282.aurea.tts.AudioPlayer
import com.artur282.aurea.tts.SpeechPipeline
import com.artur282.aurea.tts.TtsConfig
import com.artur282.aurea.tts.TtsEngine

/**
 * Una muestra ya abierta: motor y reproductor listos para sintetizar frases.
 *
 * Es el punto de sustitución de [VoicePreview] en los tests JVM. La
 * implementación de producción, [SesionSpeechPipeline], crea el motor de
 * sherpa-onnx y el `AudioTrack`; los tests usan dobles y no tocan ni Android
 * ni el motor nativo.
 */
interface SesionDeMuestra : AutoCloseable {

    /** Arranca la síntesis y la reproducción; vuelve enseguida. */
    fun reproducir()

    /**
     * Espera (bloqueante, con corte por interrupción) a que toda la muestra
     * suene.
     *
     * @return `true` si terminó sin fallo; `false` si venció el plazo o falló.
     */
    fun esperarFin(tiempoMaximoMs: Long): Boolean

    /** Motivo legible cuando [esperarFin] devolvió `false` y no fue el plazo. */
    val motivoDeFallo: String?

    /** Corta el audio, espera a los hilos y libera motor y reproductor. */
    override fun close()
}

/** Abre una [SesionDeMuestra] para una config y sus frases. */
fun interface FabricaDeSesionDeMuestra {
    fun abrir(config: TtsConfig, textos: List<String>): SesionDeMuestra
}

/**
 * La sesión real: [SpeechPipeline] sobre un [TtsEngine] y un [AudioPlayer].
 *
 * El motor y el reproductor se crean juntos y se liberan juntos en [close]: si
 * el `AudioTrack` no se puede crear, el motor se cierra antes de propagar el
 * error y no queda memoria nativa retenida. [close] es idempotente porque
 * [SpeechPipeline.stop] también lo es.
 */
class SesionSpeechPipeline(
    config: TtsConfig,
    textos: List<String>,
) : SesionDeMuestra {

    private val motor = TtsEngine(config)
    private val reproductor = try {
        AudioPlayer(motor.sampleRate)
    } catch (error: Throwable) {
        motor.close()
        throw error
    }
    private val pipeline = SpeechPipeline(motor, reproductor)
    private val utterances = textos.mapIndexed { index, texto ->
        Utterance(
            text = texto,
            chapterIndex = 0,
            paragraphIndex = index,
            charStart = 0,
            charEnd = texto.length,
        )
    }

    override fun reproducir() {
        pipeline.play(utterances)
    }

    override fun esperarFin(tiempoMaximoMs: Long): Boolean =
        pipeline.awaitCompletion(tiempoMaximoMs)

    override val motivoDeFallo: String?
        get() = pipeline.failureReason?.let(::mensajeBreve)

    override fun close() {
        pipeline.stop()
        motor.close()
    }
}

/** Mensaje corto de una excepción, con el tipo como respaldo. */
internal fun mensajeBreve(error: Throwable): String =
    error.message?.takeIf { it.isNotBlank() } ?: error::class.java.simpleName
