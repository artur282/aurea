package com.artur282.aurea.tts

import com.artur282.aurea.core.model.ChapterSidecar
import com.artur282.aurea.core.model.SidecarUtterance
import com.artur282.aurea.core.model.Utterance
import com.artur282.aurea.tts.audio.AudioEncoder
import com.artur282.aurea.tts.audio.EncoderFormat
import com.k2fsa.sherpa.onnx.GeneratedAudio
import java.io.File
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicLong
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive

/**
 * Convierte un capítulo ya segmentado (`List<Utterance>`) en un fichero de
 * audio y su sidecar de frases (ARQUITECTURA.md §9).
 *
 * **Tiempos:** se sintetiza la voz sin redondear y `startMs`/`endMs` salen de
 * `samplesAcumulados * 1000 / sampleRate`, así que el `endMs` de una frase
 * coincide exactamente con el `startMs` de la siguiente. El remuestreo al
 * formato del encoder lo hace [AudioEncoder]; el timeline va a la frecuencia
 * del motor.
 *
 * **Paralelismo:** con `parallelism > 1` las frases se sintetizan por ventanas
 * en `Dispatchers.Default` y se codifican en orden de índice. La ventana mide
 * `parallelism * 4` frases y la siguiente se lanza antes de codificar la
 * actual, así que la codificación se solapa con la síntesis. El sidecar se
 * calcula siempre en orden, nunca en orden de finalización.
 *
 * **Publicación:** el audio se escribe en `<audioPath>.part` y sólo aparece en
 * [audioPath] cuando [AudioEncoder.finish] termina; el sidecar se escribe
 * primero en `<audioPath base>.json.part` y sólo aparece con un `rename`
 * atómico cuando está completo.
 *
 * **Propiedad de la limpieza:** al fallar o cancelarse sólo se borran los
 * ficheros creados por esta ejecución. Si el fallo llega después de publicar el
 * audio pero antes de publicar el sidecar, se borran el audio de esta ejecución
 * y el `.part` del sidecar: nunca queda un audio publicado sin su mapa.
 *
 * **Hilos:** [convert] es `suspend` y no cambia de dispatcher por sí misma; la
 * síntesis nativa es bloqueante. La cancelación se comprueba entre frases con
 * `ensureActive()`; una síntesis en vuelo no es interrumpible, pero su
 * resultado se descarta y no se publica nada.
 */
class ChapterConverter {

    /**
     * Convierte [utterances] con un único [engine] compartido por el llamador
     * (sin paralelismo). Es la ruta de los tests y de un motor aislado.
     */
    suspend fun convert(
        chapterIndex: Int,
        utterances: List<Utterance>,
        voiceName: String,
        audioPath: File,
        engine: TtsEngine,
        onProgress: suspend (done: Int, total: Int) -> Unit = { _, _ -> },
    ): ConversionResult = converterInterno(
        chapterIndex = chapterIndex,
        utterances = utterances,
        voiceName = voiceName,
        audioPath = audioPath,
        sampleRate = engine.sampleRate,
        parallelism = 1,
        synthesize = { texto -> engine.synthesize(texto) },
        onProgress = onProgress,
    )

    /**
     * Convierte [utterances] repartiendo la síntesis entre los motores del
     * [pool] y codificando siempre en orden.
     *
     * @param sampleRate frecuencia del PCM del motor; fija el timeline del
     *   sidecar y el formato del encoder.
     * @param parallelism frases que se intentan sintetizar a la vez; 1 es la
     *   ruta serie.
     * @param onProgress aviso `suspend` tras cada frase: `(hechas, total)`.
     */
    suspend fun convert(
        chapterIndex: Int,
        utterances: List<Utterance>,
        voiceName: String,
        audioPath: File,
        sampleRate: Int,
        parallelism: Int = 1,
        pool: TtsEnginePool,
        onProgress: suspend (done: Int, total: Int) -> Unit = { _, _ -> },
    ): ConversionResult {
        pool.consumirNanosSintesis()
        val resultado = converterInterno(
            chapterIndex = chapterIndex,
            utterances = utterances,
            voiceName = voiceName,
            audioPath = audioPath,
            sampleRate = sampleRate,
            parallelism = parallelism,
            synthesize = { texto -> pool.withEngine { motor -> motor.synthesize(texto) } },
            onProgress = onProgress,
        )
        return resultado.copy(synthMs = pool.consumirNanosSintesis() / NANOS_PER_MS)
    }

    private suspend fun converterInterno(
        chapterIndex: Int,
        utterances: List<Utterance>,
        voiceName: String,
        audioPath: File,
        sampleRate: Int,
        parallelism: Int = 1,
        synthesize: suspend (String) -> GeneratedAudio,
        onProgress: suspend (done: Int, total: Int) -> Unit = { _, _ -> },
    ): ConversionResult {
        ChapterPublishPolicy.requireUtterances(chapterIndex, utterances.size)
        val sidecarPath = sidecarPathFor(audioPath)
        val sidecarPart = partFileFor(sidecarPath)
        val entries = mutableListOf<SidecarUtterance>()
        val synthNanos = AtomicLong(0L)
        val encodeNanos = AtomicLong(0L)
        var totalSamples = 0L
        var audioPublished = false

        try {
            AudioEncoder(audioPath, EncoderFormat.choose(sampleRate)).use { encoder ->
                coroutineScope {
                    val tamano = (parallelism.coerceAtLeast(1) * FRASES_POR_MOTOR)
                        .coerceAtMost(utterances.size)
                    val ventanas = utterances.indices.chunked(tamano)

                    fun lanzar(ventana: List<Int>) = async(Dispatchers.Default) {
                        val parcial = AtomicLong(0L)
                        val audios = ventana.map { indice ->
                            async {
                                currentCoroutineContext().ensureActive()
                                val inicio = System.nanoTime()
                                val audio = synthesize(utterances[indice].text)
                                parcial.addAndGet(System.nanoTime() - inicio)
                                audio
                            }
                        }.awaitAll()
                        VentanaSintetizada(ventana, audios, parcial.get())
                    }

                    var actual = lanzar(ventanas.first())
                    for (posicion in ventanas.indices) {
                        val ventana = actual.await()
                        synthNanos.addAndGet(ventana.nanos)
                        val siguiente = ventanas.getOrNull(posicion + 1)?.let { lanzar(it) }
                        ventana.indices.forEachIndexed { desplazamiento, indice ->
                            currentCoroutineContext().ensureActive()
                            val audio = ventana.audios[desplazamiento]
                            check(audio.sampleRate == sampleRate) {
                                "La voz devolvió ${audio.sampleRate} Hz y el motor declara " +
                                    "$sampleRate Hz"
                            }
                            val inicioMuestras = totalSamples
                            totalSamples += audio.samples.size
                            entries += SidecarUtterance(
                                index = indice,
                                paragraphIndex = utterances[indice].paragraphIndex,
                                startMs = toMs(inicioMuestras, sampleRate),
                                endMs = toMs(totalSamples, sampleRate),
                                text = utterances[indice].text,
                                charStart = utterances[indice].charStart,
                                charEnd = utterances[indice].charEnd,
                            )
                            val inicioEncode = System.nanoTime()
                            encoder.encode(audio.samples, audio.sampleRate)
                            encodeNanos.addAndGet(System.nanoTime() - inicioEncode)
                            onProgress(indice + 1, utterances.size)
                        }
                        if (siguiente != null) actual = siguiente
                    }
                }
                ChapterPublishPolicy.requireAudio(chapterIndex, totalSamples)
                currentCoroutineContext().ensureActive()
                encoder.finish()
                audioPublished = true
            }
            currentCoroutineContext().ensureActive()
            sidecarPart.writeText(
                ChapterSidecar(
                    chapter = chapterIndex,
                    durationMs = entries.last().endMs,
                    voice = voiceName,
                    utterances = entries,
                ).toJson(),
            )
            publishSidecar(sidecarPart, sidecarPath)
        } catch (error: Exception) {
            if (audioPublished) {
                discardPublishedAudio(audioPath, sidecarPart)
            } else {
                discardPartials(audioPath, sidecarPart)
            }
            throw error
        }

        return ConversionResult(
            audioPath = audioPath,
            sidecarPath = sidecarPath,
            durationMs = entries.last().endMs,
            utteranceCount = entries.size,
            synthMs = TimeUnit.NANOSECONDS.toMillis(synthNanos.get()),
            encodeMs = TimeUnit.NANOSECONDS.toMillis(encodeNanos.get()),
        )
    }

    private fun discardPartials(audioPath: File, sidecarPart: File) {
        partFileFor(audioPath).delete()
        sidecarPart.delete()
    }

    private fun discardPublishedAudio(audioPath: File, sidecarPart: File) {
        audioPath.delete()
        discardPartials(audioPath, sidecarPart)
    }

    private fun publishSidecar(sidecarPart: File, sidecarPath: File) {
        Files.move(
            sidecarPart.toPath(),
            sidecarPath.toPath(),
            StandardCopyOption.ATOMIC_MOVE,
            StandardCopyOption.REPLACE_EXISTING,
        )
    }

    private fun sidecarPathFor(audioPath: File): File =
        File(audioPath.parentFile, audioPath.nameWithoutExtension + SIDECAR_EXTENSION)

    private fun partFileFor(audioPath: File): File =
        File(audioPath.parentFile, audioPath.name + PART_SUFFIX)

    private fun toMs(samples: Long, sampleRate: Int): Long = samples * 1000L / sampleRate

    private data class VentanaSintetizada(
        val indices: List<Int>,
        val audios: List<GeneratedAudio>,
        val nanos: Long,
    )

    private companion object {
        const val SIDECAR_EXTENSION = ".json"
        const val PART_SUFFIX = ".part"

        /**
         * Frases por motor y ventana: amortiza la barrera entre ventanas. Con 8,
         * una ventana de dos motores son 16 frases; la memoria sigue acotada por
         * ventana y el siguiente lote se sintetiza mientras se codifica el actual.
         */
        const val FRASES_POR_MOTOR = 8

        const val NANOS_PER_MS = 1_000_000L
    }
}

/** Resultado de convertir un capítulo: ficheros publicados, duración y tiempos. */
data class ConversionResult(
    val audioPath: File,
    val sidecarPath: File,
    val durationMs: Long,
    val utteranceCount: Int,
    val synthMs: Long,
    val encodeMs: Long,
)
