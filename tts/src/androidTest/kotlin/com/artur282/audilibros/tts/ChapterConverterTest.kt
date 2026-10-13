package com.artur282.audilibros.tts

import android.content.Context
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.util.Log
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.artur282.audilibros.core.model.ExtractedChapter
import com.artur282.audilibros.core.model.Utterance
import com.artur282.audilibros.core.text.BookSegmenter
import com.artur282.audilibros.tts.audio.EncoderFormat
import java.io.File
import java.util.concurrent.TimeUnit
import kotlin.math.abs
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Conversión completa con voz real: 10 frases del Quijote segmentadas por
 * [BookSegmenter] → audio publicado + sidecar que cuadra con la duración
 * decodificada (±1 s, PLAN.md fase 3).
 *
 * El sidecar se lee con `JSONObject` (framework, no hay parser en `:core` a
 * propósito) y se compara entrada a entrada con las [Utterance] originales.
 * El audio se decodifica con `MediaExtractor` + `MediaCodec` porque sólo el
 * round-trip real prueba que el contenedor es legible.
 *
 * Sin voz provisionada, [VoiceProvisioning.resolveOrSkip] salta los tests con
 * las instrucciones de `adb push`.
 */
@RunWith(AndroidJUnit4::class)
class ChapterConverterTest {

    private val context: Context = InstrumentationRegistry.getInstrumentation().targetContext
    private val voiceProvisioning = VoiceProvisioning()
    private val converter = ChapterConverter()

    @Test
    fun convierteDiezFrasesYElSidecarCuadraConLaDuracionDecodificada() {
        val utterances = quijoteUtterances()
        assertEquals(UTTERANCE_COUNT, utterances.size)
        val voiceDir = voiceProvisioning.resolveOrSkip()

        TtsEngine(configIn(voiceDir)).use { engine ->
            val audioPath = freshOutput(engine.sampleRate)
            val progress = mutableListOf<Pair<Int, Int>>()

            val result = runBlocking {
                converter.convert(
                    chapterIndex = CHAPTER_INDEX,
                    utterances = utterances,
                    voiceName = VOICE_NAME,
                    audioPath = audioPath,
                    engine = engine,
                    onProgress = { done, total -> progress += done to total },
                )
            }

            assertEquals(audioPath, result.audioPath)
            assertEquals(sidecarOf(audioPath), result.sidecarPath)
            assertEquals(UTTERANCE_COUNT, result.utteranceCount)
            assertEquals((1..UTTERANCE_COUNT).map { it to UTTERANCE_COUNT }, progress)

            assertTrue("No se publicó el audio", audioPath.isFile)
            assertTrue("El audio quedó vacío", audioPath.length() > 0)
            assertFalse("Quedó un .part tras publicar", partOf(audioPath).exists())
            assertTrue("No se escribió el sidecar", result.sidecarPath.isFile)

            val decodedMs = decodeDurationMs(audioPath)
            val deltaMs = abs(result.durationMs - decodedMs)
            Log.i(
                TAG,
                "convertido: audio=${audioPath.name} bytes=${audioPath.length()} " +
                    "endMs=${result.durationMs} decodedMs=$decodedMs deltaMs=$deltaMs",
            )
            assertTrue(
                "endMs de la última frase=${result.durationMs} vs audio decodificado=$decodedMs",
                deltaMs <= DURATION_TOLERANCE_MS,
            )

            val json = JSONObject(result.sidecarPath.readText())
            assertEquals(CHAPTER_INDEX, json.getInt("chapter"))
            assertEquals(result.durationMs, json.getLong("durationMs"))
            assertEquals(VOICE_NAME, json.getString("voice"))
            val entries = json.getJSONArray("utterances")
            assertEquals(UTTERANCE_COUNT, entries.length())

            var previousEndMs = 0L
            for (index in utterances.indices) {
                val entry = entries.getJSONObject(index)
                val utterance = utterances[index]
                assertEquals(index, entry.getInt("i"))
                assertEquals(utterance.paragraphIndex, entry.getInt("para"))
                assertEquals(utterance.text, entry.getString("text"))
                assertEquals(utterance.charStart, entry.getInt("charStart"))
                assertEquals(utterance.charEnd, entry.getInt("charEnd"))
                val startMs = entry.getLong("startMs")
                val endMs = entry.getLong("endMs")
                assertEquals("El start de la frase $index no encadena", previousEndMs, startMs)
                assertTrue("endMs < startMs en la frase $index", endMs >= startMs)
                previousEndMs = endMs
            }
            assertEquals("durationMs debe ser el endMs final", result.durationMs, previousEndMs)
            Log.i(
                TAG,
                "sidecar: entradas=${entries.length()} primerStartMs=" +
                    "${entries.getJSONObject(0).getLong("startMs")} ultimoEndMs=" +
                    "${entries.getJSONObject(UTTERANCE_COUNT - 1).getLong("endMs")} " +
                    "texto0=\"${entries.getJSONObject(0).getString("text")}\"",
            )
        }
    }

    @Test
    fun cancelarTrasLaTerceraFraseNoDejaAudioNiSidecarNiPart() {
        val utterances = quijoteUtterances()
        val voiceDir = voiceProvisioning.resolveOrSkip()

        TtsEngine(configIn(voiceDir)).use { engine ->
            val audioPath = freshOutput(engine.sampleRate)
            val sidecarPath = sidecarOf(audioPath)
            var lastProgress = 0
            var cancelJob: Job? = null

            runBlocking {
                val job = launch {
                    converter.convert(
                        chapterIndex = CHAPTER_INDEX,
                        utterances = utterances,
                        voiceName = VOICE_NAME,
                        audioPath = audioPath,
                        engine = engine,
                        onProgress = { done, _ ->
                            lastProgress = done
                            if (done == CANCEL_AFTER) cancelJob?.cancel()
                        },
                    )
                }
                cancelJob = job
                job.join()
                assertTrue("La conversión debió quedar cancelada", job.isCancelled)
            }

            assertEquals(CANCEL_AFTER, lastProgress)
            Log.i(
                TAG,
                "cancelado: progreso=$lastProgress audio=${audioPath.exists()} " +
                    "sidecar=${sidecarPath.exists()} part=${partOf(audioPath).exists()}",
            )
            assertFalse("Se publicó audio de una conversión cancelada", audioPath.exists())
            assertFalse("Quedó el sidecar de una conversión cancelada", sidecarPath.exists())
            assertFalse("Quedó un .part tras cancelar", partOf(audioPath).exists())
        }
    }

    @Test
    fun cancelarUnaReconversionSobreUnaParejaExistenteDejaLaParejaIntacta() {
        val utterances = quijoteUtterances()
        val voiceDir = voiceProvisioning.resolveOrSkip()

        TtsEngine(configIn(voiceDir)).use { engine ->
            val audioPath = freshOutput(engine.sampleRate)
            val sidecarPath = sidecarOf(audioPath)
            audioPath.writeBytes(PREEXISTING_AUDIO)
            sidecarPath.writeText(PREEXISTING_SIDECAR)

            var lastProgress = 0
            var cancelJob: Job? = null
            runBlocking {
                val job = launch {
                    converter.convert(
                        chapterIndex = CHAPTER_INDEX,
                        utterances = utterances,
                        voiceName = VOICE_NAME,
                        audioPath = audioPath,
                        engine = engine,
                        onProgress = { done, _ ->
                            lastProgress = done
                            if (done == CANCEL_AFTER_FIRST) cancelJob?.cancel()
                        },
                    )
                }
                cancelJob = job
                job.join()
                assertTrue("La reconversión debió quedar cancelada", job.isCancelled)
            }

            assertEquals(CANCEL_AFTER_FIRST, lastProgress)
            assertArrayEquals(
                "El audio preexistente cambió tras cancelar la reconversión",
                PREEXISTING_AUDIO,
                audioPath.readBytes(),
            )
            assertEquals(
                "El sidecar preexistente cambió tras cancelar la reconversión",
                PREEXISTING_SIDECAR,
                sidecarPath.readText(),
            )
            assertFalse("Quedó el .part del audio nuevo", partOf(audioPath).exists())
            assertFalse("Quedó el .part del sidecar nuevo", sidecarPartOf(audioPath).exists())
        }
    }

    private fun quijoteUtterances(): List<Utterance> {
        val chapter = ExtractedChapter(
            index = CHAPTER_INDEX,
            title = "Don Quijote de la Mancha",
            paragraphs = QUIJOTE_PARAGRAPHS,
        )
        return BookSegmenter.segment(chapter).take(UTTERANCE_COUNT)
    }

    private fun freshOutput(engineSampleRate: Int): File {
        val format = EncoderFormat.choose(engineSampleRate)
        val dir = File(context.filesDir, TEST_DIR)
        dir.mkdirs()
        val audioPath = File(dir, "capitulo${format.container.extension}")
        audioPath.delete()
        partOf(audioPath).delete()
        sidecarOf(audioPath).delete()
        return audioPath
    }

    private fun decodeDurationMs(file: File): Long {
        val extractor = MediaExtractor()
        extractor.setDataSource(file.absolutePath)
        try {
            val trackIndex = (0 until extractor.trackCount).firstOrNull { index ->
                extractor.getTrackFormat(index).getString(MediaFormat.KEY_MIME)
                    ?.startsWith("audio/") == true
            } ?: error("El contenedor no tiene pista de audio: ${file.name}")
            extractor.selectTrack(trackIndex)
            val inputFormat = extractor.getTrackFormat(trackIndex)
            val mimeType = inputFormat.getString(MediaFormat.KEY_MIME)!!
            val decoder = MediaCodec.createDecoderByType(mimeType)
            try {
                decoder.configure(inputFormat, null, null, 0)
                decoder.start()
                val frames = drainFrames(decoder, extractor, inputFormat)
                val sampleRate = decoder.outputFormat
                    .getInteger(MediaFormat.KEY_SAMPLE_RATE)
                return frames * 1000L / sampleRate
            } finally {
                try {
                    decoder.stop()
                } catch (_: IllegalStateException) {
                    // El decoder ya venía parado por un fallo anterior.
                }
                decoder.release()
            }
        } finally {
            extractor.release()
        }
    }

    private fun drainFrames(
        decoder: MediaCodec,
        extractor: MediaExtractor,
        inputFormat: MediaFormat,
    ): Long {
        val info = MediaCodec.BufferInfo()
        var channels = inputFormat.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
        var samplesDecoded = 0L
        var inputFinished = false
        var outputFinished = false
        val deadlineNs = System.nanoTime() + TimeUnit.SECONDS.toNanos(DECODE_TIMEOUT_SECONDS)

        while (!outputFinished && System.nanoTime() < deadlineNs) {
            if (!inputFinished) {
                val inputIndex = decoder.dequeueInputBuffer(DEQUEUE_TIMEOUT_US)
                if (inputIndex >= 0) {
                    val buffer = decoder.getInputBuffer(inputIndex)!!
                    val size = extractor.readSampleData(buffer, 0)
                    if (size < 0) {
                        decoder.queueInputBuffer(
                            inputIndex,
                            0,
                            0,
                            0,
                            MediaCodec.BUFFER_FLAG_END_OF_STREAM,
                        )
                        inputFinished = true
                    } else {
                        decoder.queueInputBuffer(inputIndex, 0, size, extractor.sampleTime, 0)
                        extractor.advance()
                    }
                }
            }
            when (val outputIndex = decoder.dequeueOutputBuffer(info, DEQUEUE_TIMEOUT_US)) {
                MediaCodec.INFO_TRY_AGAIN_LATER -> Unit
                MediaCodec.INFO_OUTPUT_FORMAT_CHANGED ->
                    channels = decoder.outputFormat.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
                else -> if (outputIndex >= 0) {
                    if (info.size > 0) {
                        samplesDecoded += info.size / PCM_BYTES_PER_SAMPLE
                    }
                    outputFinished = info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0
                    decoder.releaseOutputBuffer(outputIndex, false)
                }
            }
        }
        check(outputFinished) { "El decodificador no alcanzó EOS en $DECODE_TIMEOUT_SECONDS s" }
        return samplesDecoded / channels
    }

    private fun partOf(audioPath: File): File =
        File(audioPath.parentFile, audioPath.name + PART_SUFFIX)

    private fun sidecarOf(audioPath: File): File =
        File(audioPath.parentFile, audioPath.nameWithoutExtension + ".json")

    private fun sidecarPartOf(audioPath: File): File =
        File(sidecarOf(audioPath).path + PART_SUFFIX)

    private fun configIn(voiceDir: File) = TtsConfig(
        modelPath = File(voiceDir, MODEL_NAME),
        tokensPath = File(voiceDir, TOKENS_NAME),
        espeakDataDir = File(voiceDir, ESPEAK_DIR),
    )

    private companion object {
        const val TAG = "ChapterConverterTest"
        const val TEST_DIR = "chapter-converter"
        const val PART_SUFFIX = ".part"
        const val CHAPTER_INDEX = 0
        const val UTTERANCE_COUNT = 10
        const val CANCEL_AFTER = 3
        const val CANCEL_AFTER_FIRST = 1
        const val DURATION_TOLERANCE_MS = 1000L
        const val DEQUEUE_TIMEOUT_US = 10_000L
        const val DECODE_TIMEOUT_SECONDS = 180L
        const val PCM_BYTES_PER_SAMPLE = 2

        /** Bytes arbitrarios que hacen de audio preexistente de una pareja válida. */
        val PREEXISTING_AUDIO = "audio-preexistente-de-la-pareja".toByteArray()

        /** Sidecar preexistente mínimo; sólo se comprueba su contenido literal. */
        val PREEXISTING_SIDECAR =
            """{"chapter":0,"durationMs":42,"voice":"$VOICE_NAME","utterances":[]}"""

        /** Diez frases reales del capítulo I del Quijote, en tres párrafos. */
        val QUIJOTE_PARAGRAPHS = listOf(
            "En un lugar de la Mancha, de cuyo nombre no quiero acordarme, no ha " +
                "mucho tiempo que vivía un hidalgo de los de lanza en astillero, " +
                "adarga antigua, rocín flaco y galgo corredor. Una olla de algo " +
                "más vaca que carnero, salpicón las más noches, duelos y " +
                "quebrantos los sábados, lentejas los viernes, algún palomino de " +
                "añadido los domingos, consumían las tres partes de su hacienda. " +
                "El resto della concluían sayo de velarte, calzas de velludo para " +
                "las fiestas, con sus pantuflos de lo mesmo, y los días de " +
                "entresemana se honraba con su vellorí de lo más fino. Tenía en " +
                "su casa una ama que pasaba de los cuarenta y una sobrina que no " +
                "llegaba a los veinte, y un mozo de campo y plaza que así " +
                "ensillaba el rocín como tomaba la podadera.",
            "Frisaba la edad de nuestro hidalgo con los cincuenta años. Era de " +
                "complexión recia, seco de carnes, enjuto de rostro, gran " +
                "madrugador y amigo de la caza. Quieren decir que tenía el " +
                "sobrenombre de Quijada, o Quesada, que en esto hay alguna " +
                "diferencia en los autores que deste caso escriben, aunque por " +
                "conjeturas verosímiles se deja entender que se llamaba Quejana. " +
                "Es, pues, de saber que este sobredicho hidalgo, los ratos que " +
                "estaba ocioso, que eran los más del año, se daba a leer libros " +
                "de caballerías, con tanta afición y gusto, que olvidó casi de " +
                "todo punto el ejercicio de la caza y aun la administración de su " +
                "hacienda.",
            "Y llegó a tanto su curiosidad y desatino en esto, que vendió muchas " +
                "fanegas de tierra de sembradura para comprar libros de " +
                "caballerías en que leer. Con estas razones perdía el pobre " +
                "caballero el juicio, y desvelábase por entenderlas y " +
                "desentrañarles el sentido, que no se lo sacara ni las entendiera " +
                "el mesmo Aristóteles, si resucitara para sólo ello.",
        )
    }
}
