package com.artur282.aurea.tts

import com.k2fsa.sherpa.onnx.GeneratedAudio
import com.k2fsa.sherpa.onnx.OfflineTts
import com.k2fsa.sherpa.onnx.OfflineTtsConfig
import com.k2fsa.sherpa.onnx.OfflineTtsModelConfig
import com.k2fsa.sherpa.onnx.OfflineTtsVitsModelConfig
import java.util.concurrent.locks.ReentrantReadWriteLock

/**
 * Motor de sintesis offline sobre VITS/Piper.
 *
 * Uso:
 *   TtsEngine(config).use { engine -> engine.synthesize("Hola") }
 *
 * synthesize es bloqueante y consume CPU (cientos de ms por frase): los
 * llamadores deben invocarlo fuera del hilo principal. close espera a que
 * termine la sintesis en vuelo antes de liberar el nativo, y synthesize
 * posterior lanza IllegalStateException en vez de tocar memoria liberada.
 *
 * La frecuencia de muestreo depende del modelo (los Piper espanoles entre
 * 16000 y 22050 Hz): siempre se lee del motor.
 */
class TtsEngine(config: TtsConfig) : AutoCloseable {

    private val tts: OfflineTts = createTts(config)
    private val gate = NativeEngineGate(tts::release)

    /** Frecuencia de muestreo de la voz, tal como la publica el motor. */
    val sampleRate: Int = tts.sampleRate()

    /**
     * Sintetiza text a PCM float mono. Bloqueante: ver nota de hilos.
     *
     * El sid siempre es 0 porque el modelo es monohablante.
     */
    fun synthesize(text: String): GeneratedAudio =
        gate.runWithEngine { tts.generate(text = text, sid = TtsConfig.VITS_SPEAKER_ID, speed = 1.0f) }

    /** Libera el motor nativo esperando a la sintesis en vuelo. Idempotente. */
    override fun close() = gate.close()

    private companion object {
        const val PROVIDER = "cpu"
        const val MAX_NUM_SENTENCES = 1

        fun createTts(config: TtsConfig): OfflineTts {
            val model = OfflineTtsModelConfig(
                vits = vitsConfig(config),
                numThreads = config.numThreads,
                provider = PROVIDER,
            )
            val sherpaConfig = OfflineTtsConfig(
                model = model,
                maxNumSentences = MAX_NUM_SENTENCES,
            )
            return try {
                OfflineTts(config = sherpaConfig)
            } catch (error: IllegalArgumentException) {
                throw IllegalStateException(
                    "No se pudo crear el motor TTS VITS/Piper: ${error.message}",
                    error,
                )
            }
        }

        fun vitsConfig(config: TtsConfig): OfflineTtsVitsModelConfig =
            OfflineTtsVitsModelConfig(
                model = config.modelPath.absolutePath,
                lexicon = "",
                tokens = config.tokensPath.absolutePath,
                dataDir = config.espeakDataDir.absolutePath,
                dictDir = "",
                noiseScale = config.noiseScale,
                noiseScaleW = config.noiseScaleW,
                lengthScale = config.lengthScale,
            )
    }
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
