package com.artur282.aurea.tts

import com.k2fsa.sherpa.onnx.GeneratedAudio
import com.k2fsa.sherpa.onnx.OfflineTts
import com.k2fsa.sherpa.onnx.OfflineTtsConfig
import com.k2fsa.sherpa.onnx.OfflineTtsKokoroModelConfig
import com.k2fsa.sherpa.onnx.OfflineTtsModelConfig
import com.k2fsa.sherpa.onnx.OfflineTtsVitsModelConfig
import java.util.concurrent.locks.ReentrantReadWriteLock

/**
 * Motor de sintesis offline sobre Kokoro 82M o VITS/Piper, segun
 * [TtsConfig.kind].
 *
 * Uso:
 *   TtsEngine(config).use { engine -> engine.synthesize("Hola") }
 *
 * synthesize es bloqueante y consume CPU (cientos de ms por frase): los
 * llamadores deben invocarlo fuera del hilo principal. close espera a que
 * termine la sintesis en vuelo antes de liberar el nativo, y synthesize
 * posterior lanza IllegalStateException en vez de tocar memoria liberada.
 *
 * La frecuencia de muestreo depende del modelo (Kokoro sintetiza a 24000 Hz;
 * los Piper espanoles entre 16000 y 22050 Hz): siempre se lee del motor.
 */
class TtsEngine(config: TtsConfig) : AutoCloseable {

    private val tts: OfflineTts = createTts(config)
    private val gate = NativeEngineGate(tts::release)
    private val speakerId = config.speakerId

    /** Frecuencia de muestreo de la voz, tal como la publica el motor. */
    val sampleRate: Int = tts.sampleRate()

    /**
     * Sintetiza text a PCM float mono. Bloqueante: ver nota de hilos.
     *
     * En VITS/Piper el sid siempre es 0 porque el modelo es monohablante.
     */
    fun synthesize(text: String): GeneratedAudio =
        gate.runWithEngine { tts.generate(text = text, sid = speakerId, speed = 1.0f) }

    /** Libera el motor nativo esperando a la sintesis en vuelo. Idempotente. */
    override fun close() = gate.close()

    private companion object {
        const val PROVIDER = "cpu"
        const val MAX_NUM_SENTENCES = 1

        fun createTts(config: TtsConfig): OfflineTts {
            val model = when (config.kind) {
                TtsKind.KOKORO -> OfflineTtsModelConfig(
                    kokoro = kokoroConfig(config),
                    numThreads = config.numThreads,
                    provider = PROVIDER,
                )
                TtsKind.VITS -> OfflineTtsModelConfig(
                    vits = vitsConfig(config),
                    numThreads = config.numThreads,
                    provider = PROVIDER,
                )
            }
            val sherpaConfig = OfflineTtsConfig(
                model = model,
                maxNumSentences = MAX_NUM_SENTENCES,
            )
            return try {
                OfflineTts(config = sherpaConfig)
            } catch (error: IllegalArgumentException) {
                throw IllegalStateException(
                    "No se pudo crear el motor TTS ${config.kind.label}: ${error.message}",
                    error,
                )
            }
        }

        fun kokoroConfig(config: TtsConfig): OfflineTtsKokoroModelConfig {
            val voices = requireNotNull(config.voicesPath) {
                "Kokoro necesita voices.bin: ${config.modelPath.absolutePath}"
            }
            return OfflineTtsKokoroModelConfig(
                model = config.modelPath.absolutePath,
                voices = voices.absolutePath,
                tokens = config.tokensPath.absolutePath,
                dataDir = config.espeakDataDir.absolutePath,
                lexicon = config.lexicon,
                lang = config.lang,
                dictDir = "",
                lengthScale = config.lengthScale,
            )
        }

        fun vitsConfig(config: TtsConfig): OfflineTtsVitsModelConfig =
            OfflineTtsVitsModelConfig(
                model = config.modelPath.absolutePath,
                lexicon = config.lexicon,
                tokens = config.tokensPath.absolutePath,
                dataDir = config.espeakDataDir.absolutePath,
                dictDir = "",
                noiseScale = config.noiseScale,
                noiseScaleW = config.noiseScaleW,
                lengthScale = config.lengthScale,
            )
    }
}

/** Etiqueta del motor para los mensajes de error. */
private val TtsKind.label: String
    get() = when (this) {
        TtsKind.KOKORO -> "Kokoro"
        TtsKind.VITS -> "VITS/Piper"
    }

/**
 * Cerrojo de acceso al motor nativo: runWithEngine toma el lock de lectura y
 * close el de escritura, de modo que un release nunca pisa una generate en
 * vuelo (la sintesis nativa no es interrumpible).
 */
internal class NativeEngineGate(private val releaseNative: () -> Unit) {

    private val lock = ReentrantReadWriteLock()

    @Volatile
    private var closed = false

    fun <T> runWithEngine(block: () -> T): T {
        val readLock = lock.readLock()
        readLock.lock()
        try {
            check(!closed) { "El motor TTS ya se libro: no se puede sintetizar" }
            return block()
        } finally {
            readLock.unlock()
        }
    }

    fun close() {
        val writeLock = lock.writeLock()
        writeLock.lock()
        try {
            if (closed) return
            closed = true
            releaseNative()
        } finally {
            writeLock.unlock()
        }
    }
}
