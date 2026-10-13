package com.artur282.audilibros.tts

import com.artur282.audilibros.core.model.ChapterSidecar
import com.artur282.audilibros.core.model.SidecarUtterance
import com.artur282.audilibros.core.model.Utterance
import com.artur282.audilibros.tts.audio.AudioEncoder
import com.artur282.audilibros.tts.audio.EncoderFormat
import java.io.File
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive

/**
 * Convierte un capítulo ya segmentado (`List<Utterance>`) en un fichero de
 * audio y su sidecar de frases (ARQUITECTURA.md §9).
 *
 * **Tiempos:** se sintetiza frase a frase y se acumulan *samples* de la voz sin
 * redondear; `startMs`/`endMs` salen de `samplesAcumulados * 1000 /
 * sampleRate`, así que no arrastran error de redondeo y el `endMs` de una frase
 * coincide exactamente con el `startMs` de la siguiente. El remuestreo al
 * formato del encoder lo hace [AudioEncoder]; el timeline va a la frecuencia
 * del motor.
 *
 * **Publicación:** el audio se escribe en `<audioPath>.part` y sólo aparece en
 * [audioPath] cuando [AudioEncoder.finish] termina; el sidecar se escribe
 * primero en `<audioPath base>.json.part` y sólo aparece en
 * `<audioPath base>.json` con un `rename` atómico cuando está completo.
 *
 * **Propiedad de la limpieza:** al fallar o cancelarse sólo se borran los
 * ficheros creados por esta ejecución. Si el fallo llega antes de publicar, se
 * borran el `.part` del audio y el del sidecar, y cualquier audio o sidecar
 * preexistente queda intacto: reconvertir sobre una pareja válida no la
 * destruye. Si el fallo llega después de publicar el audio pero antes de
 * publicar el sidecar, se borran el audio de esta ejecución y el `.part` del
 * sidecar: nunca queda un audio publicado sin su mapa.
 *
 * **Hilos:** [convert] es `suspend` y no cambia de dispatcher por sí misma; la
 * síntesis nativa es bloqueante, así que el llamador (el Worker) debe
 * ejecutarla en un dispatcher de fondo. La cancelación se comprueba entre
 * frases con `ensureActive()`: una síntesis en vuelo no es interrumpible, pero
 * su resultado se descarta y no se publica nada.
 */
class ChapterConverter {

    /**
     * Sintetiza [utterances] con [engine] y publica el audio en [audioPath] y
     * el sidecar en `<audioPath base>.json`.
     *
     * @param chapterIndex índice del capítulo que se escribe en el sidecar.
     * @param voiceName nombre de la voz que se escribe en el sidecar.
     * @param audioPath fichero final; el llamador elige la extensión según
     *   [EncoderFormat.choose] (el formato lo decide el encoder).
     * @param onProgress aviso `suspend` tras cada frase: `(hechas, total)`. Es
     *   `suspend` para que el Worker pueda persistir el progreso y actualizar la
     *   notificación sin abrir un hilo aparte.
     * @return rutas, duración final y número de frases del capítulo convertido.
     * @throws kotlinx.coroutines.CancellationException si se cancela; limpia
     *   los ficheros de esta ejecución antes de propagarla.
     */
    suspend fun convert(
        chapterIndex: Int,
        utterances: List<Utterance>,
        voiceName: String,
        audioPath: File,
        engine: TtsEngine,
        onProgress: suspend (done: Int, total: Int) -> Unit = { _, _ -> },
    ): ConversionResult {
        ChapterPublishPolicy.requireUtterances(chapterIndex, utterances.size)
        val sampleRate = engine.sampleRate
        val sidecarPath = sidecarPathFor(audioPath)
        val sidecarPart = partFileFor(sidecarPath)
        val entries = mutableListOf<SidecarUtterance>()
        var totalSamples = 0L
        var audioPublished = false

        try {
            AudioEncoder(audioPath, EncoderFormat.choose(sampleRate)).use { encoder ->
                utterances.forEachIndexed { index, utterance ->
                    currentCoroutineContext().ensureActive()
                    val audio = engine.synthesize(utterance.text)
                    check(audio.sampleRate == sampleRate) {
                        "La voz devolvió ${audio.sampleRate} Hz y el motor declara $sampleRate Hz"
                    }
                    val startSamples = totalSamples
                    totalSamples += audio.samples.size
                    entries += SidecarUtterance(
                        index = index,
                        paragraphIndex = utterance.paragraphIndex,
                        startMs = toMs(startSamples, sampleRate),
                        endMs = toMs(totalSamples, sampleRate),
                        text = utterance.text,
                        charStart = utterance.charStart,
                        charEnd = utterance.charEnd,
                    )
                    encoder.encode(audio.samples, audio.sampleRate)
                    onProgress(index + 1, utterances.size)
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

    private companion object {
        const val SIDECAR_EXTENSION = ".json"
        const val PART_SUFFIX = ".part"
    }
}

/** Resultado de convertir un capítulo: ficheros publicados y duración. */
data class ConversionResult(
    val audioPath: File,
    val sidecarPath: File,
    val durationMs: Long,
    val utteranceCount: Int,
)
