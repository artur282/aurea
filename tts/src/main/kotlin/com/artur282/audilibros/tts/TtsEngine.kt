package com.artur282.audilibros.tts

import com.k2fsa.sherpa.onnx.GeneratedAudio
import com.k2fsa.sherpa.onnx.OfflineTts
import com.k2fsa.sherpa.onnx.OfflineTtsConfig
import com.k2fsa.sherpa.onnx.OfflineTtsModelConfig
import com.k2fsa.sherpa.onnx.OfflineTtsVitsModelConfig
import java.util.concurrent.locks.ReentrantReadWriteLock

/**
 * Motor de síntesis offline sobre la voz VITS/Piper que describe [TtsConfig].
 *
 * Uso:
 * ```
 * TtsEngine(config).use { engine ->
 *     val audio = engine.synthesize("Hola")
 * }
 * ```
 *
 * **Hilos:** [synthesize] es bloqueante y consume CPU (cientos de ms por
 * frase); los llamadores deben invocarlo **fuera del hilo principal**. La
 * gestión de hilos/corrutinas llega en las tareas 4/5.
 *
 * **Vida del motor:** [close] espera a que termine la síntesis en vuelo antes
 * de liberar el nativo y [synthesize] posterior lanza `IllegalStateException`;
 * así un `stop()` que no pudo unir sus hilos no puede convertir un
 * use-after-free en un crash.
 */
class TtsEngine(config: TtsConfig) : AutoCloseable {

    private val tts: OfflineTts = createTts(config)
    private val gate = NativeEngineGate(tts::release)

    /** Frecuencia de muestreo de la voz (p. ej. 22050 Hz). */
    val sampleRate: Int = tts.sampleRate()

    /**
     * Sintetiza [text] a PCM float mono. Bloqueante: ver nota de hilos.
     *
     * @throws IllegalStateException si el motor ya se liberó.
     */
    fun synthesize(text: String): GeneratedAudio =
        gate.runWithEngine { tts.generate(text = text, sid = 0, speed = 1.0f) }

    /**
     * Libera el motor nativo esperando a la síntesis en vuelo. Idempotente.
     */
    override fun close() = gate.close()

    private companion object {
        const val PROVIDER = "cpu"
        const val MAX_NUM_SENTENCES = 1

        fun createTts(config: TtsConfig): OfflineTts {
            val vits = OfflineTtsVitsModelConfig(
                model = config.modelPath.absolutePath,
                tokens = config.tokensPath.absolutePath,
                dataDir = config.espeakDataDir.absolutePath,
            )
            val model = OfflineTtsModelConfig(
                vits = vits,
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
                    "No se pudo crear el motor TTS: ${error.message}",
                    error,
                )
            }
        }
    }
}

/**
 * Cerrojo de acceso al motor nativo: [runWithEngine] toma el lock de lectura y
 * [close] el de escritura, de modo que un release nunca pisa una generate en
 * vuelo (la síntesis nativa no es interrumpible). Tras [close], cualquier
 * [runWithEngine] falla con [IllegalStateException] en vez de tocar memoria ya
 * liberada, y [close] repetido libera una sola vez.
 */
internal class NativeEngineGate(private val releaseNative: () -> Unit) {

    private val lock = ReentrantReadWriteLock()

    @Volatile
    private var closed = false

    fun <T> runWithEngine(block: () -> T): T {
        val readLock = lock.readLock()
        readLock.lock()
        try {
            check(!closed) { "El motor TTS ya se liberó: no se puede sintetizar" }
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
