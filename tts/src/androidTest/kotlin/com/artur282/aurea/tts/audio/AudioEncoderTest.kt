package com.artur282.aurea.tts.audio

import android.content.Context
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaPlayer
import android.os.Build
import android.util.Log
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.artur282.aurea.tts.ESPEAK_DIR
import com.artur282.aurea.tts.MODEL_NAME
import com.artur282.aurea.tts.TOKENS_NAME
import com.artur282.aurea.tts.TtsConfig
import com.artur282.aurea.tts.TtsEngine
import com.artur282.aurea.tts.VoiceProvisioning
import java.io.File
import java.io.IOException
import java.nio.ByteOrder
import java.util.Locale
import java.util.concurrent.TimeUnit
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin
import kotlin.math.sqrt
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Spike del encoder (riesgo nº 2 de `ARQUITECTURA.md` §5): sintetiza voz real,
 * codifica con [AudioEncoder] y **valida el fichero decodificándolo** con
 * `MediaExtractor` + `MediaCodec`, que es la única prueba de que el contenedor
 * y el flujo son legibles (un `MediaMetadataRetriever` sólo leería metadatos).
 *
 * Además de decodificar, se comprueba el **contenido**: un tono de 440 Hz debe
 * conservar sus cruces por cero tras el round-trip (detecta silencio,
 * byte-order invertido y mapeos de canal mal) y la voz decodificada debe tener
 * RMS distinto de cero.
 *
 * El presupuesto de tamaño se mide en **MB/h decimales** (20 MB/h = 20·10⁶ B/h)
 * con una muestra de ≥3 min de voz; se afirma también el equivalente en MiB/h.
 *
 * Vuelca a `filesDir/audio-encoder-report.txt` las capacidades reales del
 * dispositivo, el formato elegido, duraciones, tamaños, RMS y cruces por cero.
 *
 * Sin voz provisionada, [VoiceProvisioning.resolveOrSkip] salta los tests que
 * sintetizan con las instrucciones de `adb push`.
 */
@RunWith(AndroidJUnit4::class)
class AudioEncoderTest {

    private val context: Context = InstrumentationRegistry.getInstrumentation().targetContext
    private val voiceProvisioning = VoiceProvisioning()

    @Test
    fun codificaVozRealYLaValidaDecodificandoConMediaExtractor() {
        val voice = synthesizeVoice()
        val format = EncoderFormat.choose(voice.sampleRate)
        val output = outputFileNamed("voz-real", format)
        val validated = encodeAndValidate(voice, format, output, MAX_DURATION_DRIFT_MS)

        assertSizeBudget(validated.encoded, format)
        assertTrue(
            String.format(
                Locale.US,
                "La voz decodificada parece silencio (rms=%.3f)",
                validated.decoded.rms,
            ),
            validated.decoded.rms > MIN_VOICE_RMS,
        )

        val playerDurationMs = verifyPlatformCanPlay(output)
        informe(
            "voz-real",
            listOf(
                "fichero=${output.absolutePath}",
                String.format(
                    Locale.US,
                    "formato=%s rate=%d origenRate=%d bitrate=%d contenedor=%s",
                    format.mimeType,
                    format.sampleRate,
                    voice.sampleRate,
                    format.bitrate,
                    format.container.extension,
                ),
                String.format(
                    Locale.US,
                    "entradaMs=%d codificadoBytes=%d codificadoMs=%d mbDecimalesPorHora=%.2f " +
                        "rms=%.3f reproductorMs=%d",
                    voice.samples.size * 1000L / voice.sampleRate,
                    validated.encoded.bytes,
                    validated.encoded.durationMs,
                    decimalMegabytesPerHour(validated.encoded),
                    validated.decoded.rms,
                    playerDurationMs,
                ),
            ),
        )
    }

    /**
     * El fallback AAC-LC se mide con el mismo presupuesto decimal de 20 MB/h.
     *
     * **Por qué queda exento del gate de duración ±100 ms:** `MediaMuxer` no
     * escribe edit list ni recorta el priming/relleno que el encoder AAC añade
     * al principio y al final del flujo (Opus sólo arrastra ~6.5 ms de preskip
     * y sí entra en ±100 ms). Compensarlo exigiría parsear y reescribir el MP4
     * (mp4parser), fuera del alcance del spike; se documenta y acota el desfase
     * real (≤250 ms) en lugar de ocultarlo. Sólo afecta a API 26–28, donde no
     * hay encoder Opus y el read-along ya asume corrección en tareas futuras.
     */
    @Test
    fun elFormatoDeRespaldoAacTambienSeDecodifica() {
        val voice = synthesizeVoice()
        val format = aacFallbackFormat(voice.sampleRate)
        val output = outputFileNamed("voz-real-aac", format)
        val validated = encodeAndValidate(voice, format, output, AAC_DURATION_DRIFT_MS)

        assertSizeBudget(validated.encoded, format)
        informe(
            "voz-real-aac",
            listOf(
                String.format(
                    Locale.US,
                    "codificadoBytes=%d codificadoMs=%d mbDecimalesPorHora=%.2f rms=%.3f " +
                        "driftMaxMs=%d",
                    validated.encoded.bytes,
                    validated.encoded.durationMs,
                    decimalMegabytesPerHour(validated.encoded),
                    validated.decoded.rms,
                    AAC_DURATION_DRIFT_MS,
                ),
            ),
        )
    }

    /**
     * Round-trip de contenido en ambos formatos: un tono de 440 Hz debe
     * conservar sus cruces por cero (±5 %) al codificar y decodificar. Un flujo
     * mudo daría 0 cruces, un byte-order invertido dispararía el contador y un
     * mapeo de canal erróneo rompería la forma de onda.
     */
    @Test
    fun elTonoDe440HzSobreviveElRoundTripEnOpusYAac() {
        val sampleRate = 22_050
        val tone = sineWave(TONE_HZ, sampleRate, TONE_MS)
        assertToneRoundTrip(tone, sampleRate, EncoderFormat.choose(sampleRate))
        assertToneRoundTrip(tone, sampleRate, aacFallbackFormat(sampleRate))
    }

    /**
     * Camino de las voces de 16 kHz (`x_low`): Opus puede codificar a la misma
     * frecuencia del motor sin remuestrear. Se valida aparte porque un encoder
     * que anuncie la frecuencia y no consuma PCM dejaría el capítulo colgado.
     */
    @Test
    fun elTonoDe440HzSobreviveCuandoLaVozEsDe16k() {
        val sampleRate = 16_000
        val tone = sineWave(TONE_HZ, sampleRate, TONE_MS)
        assertToneRoundTrip(tone, sampleRate, EncoderFormat.choose(sampleRate))
    }
    @Test
    fun informaCapacidadesDeOpusYAacYPruebaConfigurarlos() {
        val lines = mutableListOf(
            "dispositivo=${Build.MODEL} api=${Build.VERSION.SDK_INT} abi=${Build.SUPPORTED_ABIS.first()}",
        )
        lines += describeEncoders(EncoderFormat.OPUS_MIME)
        lines += describeEncoders(EncoderFormat.AAC_MIME)
        lines += "configurar opus a 22050 Hz: ${tryConfigure(EncoderFormat.OPUS_MIME, 22_050)}"
        lines += "configurar opus a 48000 Hz: ${tryConfigure(EncoderFormat.OPUS_MIME, 48_000)}"
        lines += "configurar aac a 22050 Hz: ${tryConfigure(EncoderFormat.AAC_MIME, 22_050)}"
        val chosen = EncoderFormat.choose(22_050)
        lines += String.format(
            Locale.US,
            "elegido=%s rate=%d bitrate=%d contenedor=%s opusDisponible=%b",
            chosen.mimeType,
            chosen.sampleRate,
            chosen.bitrate,
            chosen.container.extension,
            EncoderFormat.hasEncoder(EncoderFormat.OPUS_MIME),
        )
        informe("capacidades", lines)

        assertTrue(
            "Sin encoder AAC: el fallback de API 26-28 no existiría",
            EncoderFormat.hasEncoder(EncoderFormat.AAC_MIME),
        )
        if (Build.VERSION.SDK_INT >= EncoderFormat.MIN_OPUS_API &&
            EncoderFormat.hasEncoder(EncoderFormat.OPUS_MIME)
        ) {
            assertEquals(
                "Con Opus disponible en API 29+ el formato elegido debe ser Ogg",
                AudioContainer.OGG,
                chosen.container,
            )
        }
    }

    /**
     * La frecuencia elegida para Opus debe ser la más chica que cubra la voz:
     * 16 kHz queda en 16 kHz (sin remuestreo) y 22,05 kHz en 24 kHz (la mitad
     * de PCM que a 48 kHz); 48 kHz queda sólo como respaldo del dispositivo.
     */
    @Test
    fun eligeLaFrecuenciaOpusMasChicaQueCubraLaVoz() {
        if (Build.VERSION.SDK_INT < EncoderFormat.MIN_OPUS_API ||
            !EncoderFormat.hasEncoder(EncoderFormat.OPUS_MIME)
        ) {
            return
        }
        assertFrecuenciaOpusEsperada(16_000)
        assertFrecuenciaOpusEsperada(22_050)
    }

    private fun assertFrecuenciaOpusEsperada(engineSampleRate: Int) {
        val preferida = OpusRates.preferredFor(engineSampleRate)
        val esperada = when {
            EncoderFormat.hasEncoderForSampleRate(EncoderFormat.OPUS_MIME, preferida) -> preferida
            EncoderFormat.hasEncoderForSampleRate(
                EncoderFormat.OPUS_MIME,
                EncoderFormat.OPUS_FALLBACK_SAMPLE_RATE,
            ) -> EncoderFormat.OPUS_FALLBACK_SAMPLE_RATE
            else -> return
        }
        val elegido = EncoderFormat.choose(engineSampleRate)
        assertEquals(
            "Para $engineSampleRate Hz debe elegir Opus a $esperada Hz",
            esperada,
            elegido.sampleRate,
        )
        assertEquals(AudioContainer.OGG, elegido.container)
    }
    @Test
    fun finalizarSinMuestrasFallaConErrorClaroYNoDejaFicheros() {
        val format = EncoderFormat.choose(22_050)
        val output = outputFileNamed("vacio", format)
        val part = partFileOf(output)
        output.delete()
        part.delete()

        val encoder = AudioEncoder(output, format)
        val error = try {
            assertThrows(IllegalStateException::class.java) { encoder.finish() }
        } finally {
            encoder.close()
        }

        assertTrue(
            "El error debe explicar que no hay audio: '${error.message}'",
            error.message.orEmpty().contains("vacía"),
        )
        assertFalse("Quedó el fichero final", output.exists())
        assertFalse("Quedó el .part a medias", part.exists())
    }

    private fun encodeAndValidate(
        voice: VoicePcm,
        format: EncoderFormat,
        output: File,
        toleranceMs: Long,
    ): ValidatedAudio {
        val encoded = encode(voice.samples, voice.sampleRate, format, output)
        val inputMs = voice.samples.size * 1000L / voice.sampleRate
        val decoded = decodeWithMediaExtractor(output)
        val decodedMs = decoded.frames * 1000L / decoded.sampleRate

        assertEquals("El contenedor declara otro MIME", format.mimeType, decoded.mimeType)
        assertEquals("El audio decodificado no es mono", 1, decoded.channels)
        assertTrue("El decodificador no produjo muestras", decoded.frames > 0)
        assertTrue("El encoder no escribió bytes", encoded.bytes > 0)
        assertFalse("Quedó un .part tras finish()", partFileOf(output).exists())
        assertTrue(
            "duración decodificada $decodedMs ms vs entrada $inputMs ms (tolerancia $toleranceMs)",
            abs(decodedMs - inputMs) <= toleranceMs,
        )
        return ValidatedAudio(encoded, decoded)
    }

    private fun assertToneRoundTrip(samples: FloatArray, sampleRate: Int, format: EncoderFormat) {
        val output = outputFileNamed("tono-440", format)
        encode(samples, sampleRate, format, output)
        val decoded = decodeWithMediaExtractor(output)
        val expectedCrossings = 2.0 * TONE_HZ * samples.size / sampleRate
        val deviation = abs(decoded.zeroCrossings - expectedCrossings) / expectedCrossings

        assertTrue(
            String.format(
                Locale.US,
                "%s: %d cruces por cero vs %.0f esperados (%.2f %%)",
                format.mimeType,
                decoded.zeroCrossings,
                expectedCrossings,
                deviation * 100,
            ),
            deviation <= TONE_CROSSING_TOLERANCE,
        )
        assertTrue(
            String.format(Locale.US, "Tono silencioso (rms=%.3f)", decoded.rms),
            decoded.rms > MIN_TONE_RMS,
        )
        informe(
            "tono-440",
            listOf(
                String.format(
                    Locale.US,
                    "formato=%s bytes=%d cruces=%d esperados=%.0f rms=%.3f",
                    format.mimeType,
                    output.length(),
                    decoded.zeroCrossings,
                    expectedCrossings,
                    decoded.rms,
                ),
            ),
        )
    }

    private fun assertSizeBudget(encoded: EncodedAudio, format: EncoderFormat) {
        val bytesPerHour = encoded.bytes * 3_600_000L / encoded.durationMs
        val mebibytesPerHour = encoded.bytes * 3_600_000.0 / encoded.durationMs / MEBIBYTE
        val detail = String.format(
            Locale.US,
            "%s (%d kbps): %d B en %d ms = %d B/h decimales (%.2f MiB/h), límite %d B/h",
            format.mimeType,
            format.bitrate / 1000,
            encoded.bytes,
            encoded.durationMs,
            bytesPerHour,
            mebibytesPerHour,
            MAX_DECIMAL_BYTES_PER_HOUR,
        )
        assertTrue(detail, bytesPerHour <= MAX_DECIMAL_BYTES_PER_HOUR)
        assertTrue(detail, mebibytesPerHour <= MAX_MEBIBYTES_PER_HOUR)
    }

    private fun decimalMegabytesPerHour(encoded: EncodedAudio): Double =
        encoded.bytes * 3_600_000.0 / encoded.durationMs / DECIMAL_MEGABYTE

    private fun encode(
        samples: FloatArray,
        sourceSampleRate: Int,
        format: EncoderFormat,
        output: File,
    ): EncodedAudio {
        output.delete()
        partFileOf(output).delete()
        return AudioEncoder(output, format).use { encoder ->
            encoder.encode(samples, sourceSampleRate)
            encoder.finish()
        }
    }

    private fun synthesizeVoice(minMs: Long = TARGET_MIN_MS): VoicePcm {
        val voiceDir = voiceProvisioning.resolveOrSkip()
        return TtsEngine(configIn(voiceDir)).use { engine ->
            val chunks = mutableListOf<FloatArray>()
            var frames = 0L
            var attempt = 0
            while (frames * 1000L / engine.sampleRate < minMs && attempt < MAX_SYNTHESIS_ATTEMPTS) {
                val audio = engine.synthesize(SENTENCES[attempt % SENTENCES.size])
                attempt++
                if (audio.samples.isEmpty()) continue
                chunks += audio.samples
                frames += audio.samples.size
            }
            VoicePcm(engine.sampleRate, joinCapped(chunks, engine.sampleRate))
        }
    }

    private fun joinCapped(chunks: List<FloatArray>, sampleRate: Int): FloatArray {
        val maxFrames = (sampleRate * TARGET_MAX_MS / 1000L).toInt()
        val joined = FloatArray(minOf(chunks.sumOf { it.size }, maxFrames))
        var offset = 0
        for (chunk in chunks) {
            val count = minOf(chunk.size, joined.size - offset)
            if (count <= 0) break
            System.arraycopy(chunk, 0, joined, offset, count)
            offset += count
        }
        return joined
    }

    private fun sineWave(frequency: Double, sampleRate: Int, durationMs: Long): FloatArray {
        val frames = (sampleRate * durationMs / 1000L).toInt()
        return FloatArray(frames) { index ->
            (TONE_AMPLITUDE * sin(2.0 * PI * frequency * index / sampleRate)).toFloat()
        }
    }

    private fun decodeWithMediaExtractor(file: File): DecodedData {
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
                val stats = drainDecoder(decoder, extractor, inputFormat)
                return DecodedData(
                    mimeType,
                    stats.sampleRate,
                    stats.channels,
                    stats.frames,
                    stats.rms,
                    stats.zeroCrossings,
                )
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

    private fun drainDecoder(
        decoder: MediaCodec,
        extractor: MediaExtractor,
        inputFormat: MediaFormat,
    ): PcmStats {
        val info = MediaCodec.BufferInfo()
        var sampleRate = inputFormat.getInteger(MediaFormat.KEY_SAMPLE_RATE)
        var channels = inputFormat.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
        var samplesDecoded = 0L
        var sumSquares = 0.0
        var zeroCrossings = 0L
        var lastSign = 0
        var inputFinished = false
        var outputFinished = false
        val deadlineNs = System.nanoTime() + TimeUnit.SECONDS.toNanos(DECODE_TIMEOUT_SECONDS)

        while (!outputFinished && System.nanoTime() < deadlineNs) {
            if (!inputFinished) {
                val inputIndex = decoder.dequeueInputBuffer(DECODE_TIMEOUT_US)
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
            when (val outputIndex = decoder.dequeueOutputBuffer(info, DECODE_TIMEOUT_US)) {
                MediaCodec.INFO_TRY_AGAIN_LATER -> Unit
                MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                    val outputFormat = decoder.outputFormat
                    sampleRate = outputFormat.getInteger(MediaFormat.KEY_SAMPLE_RATE)
                    channels = outputFormat.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
                }
                else -> if (outputIndex >= 0) {
                    if (info.size > 0) {
                        val buffer = decoder.getOutputBuffer(outputIndex)!!
                            .order(ByteOrder.LITTLE_ENDIAN)
                        buffer.position(info.offset)
                        buffer.limit(info.offset + info.size)
                        val shorts = buffer.asShortBuffer()
                        while (shorts.hasRemaining()) {
                            val sample = shorts.get()
                            sumSquares += sample.toDouble() * sample
                            samplesDecoded++
                            val sign = sample.compareTo(0)
                            if (sign != 0) {
                                if (lastSign != 0 && sign != lastSign) zeroCrossings++
                                lastSign = sign
                            }
                        }
                    }
                    outputFinished =
                        info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0
                    decoder.releaseOutputBuffer(outputIndex, false)
                }
            }
        }
        check(outputFinished) { "El decodificador no alcanzó EOS en $DECODE_TIMEOUT_SECONDS s" }
        val frames = samplesDecoded / channels
        return PcmStats(
            sampleRate,
            channels,
            frames,
            rms = if (samplesDecoded == 0L) 0.0 else sqrt(sumSquares / samplesDecoded),
            zeroCrossings = zeroCrossings,
        )
    }

    private fun verifyPlatformCanPlay(file: File): Long {
        val player = MediaPlayer()
        return try {
            player.setDataSource(file.absolutePath)
            player.prepare()
            player.start()
            assertTrue("MediaPlayer no arrancó ${file.name}", player.isPlaying)
            Thread.sleep(PLAYBACK_PROBE_MS)
            player.duration.toLong()
        } finally {
            try {
                player.stop()
            } catch (_: IllegalStateException) {
                // Nunca arrancó: release() limpia igualmente.
            }
            player.release()
        }
    }

    private fun describeEncoders(mimeType: String): List<String> {
        val encoders = EncoderFormat.encodersFor(mimeType)
        if (encoders.isEmpty()) return listOf("$mimeType: sin encoders")
        return encoders.map { info ->
            val audio = info.getCapabilitiesForType(mimeType).audioCapabilities
            val rates = SAMPLE_RATE_CANDIDATES.filter { audio?.isSampleRateSupported(it) == true }
            "$mimeType: ${info.name} sampleRates=$rates bitrate=${audio?.bitrateRange}"
        }
    }

    private fun tryConfigure(mimeType: String, sampleRate: Int): String {
        val codec = try {
            MediaCodec.createEncoderByType(mimeType)
        } catch (error: IOException) {
            return "no se pudo crear (${error.message})"
        }
        return try {
            val mediaFormat = MediaFormat.createAudioFormat(mimeType, sampleRate, 1)
            mediaFormat.setInteger(MediaFormat.KEY_BIT_RATE, PROBE_BITRATE)
            codec.configure(mediaFormat, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
            codec.start()
            codec.stop()
            "aceptado"
        } catch (error: Exception) {
            "${error.javaClass.simpleName}: ${error.message}"
        } finally {
            codec.release()
        }
    }

    private fun aacFallbackFormat(sampleRate: Int): EncoderFormat = EncoderFormat(
        mimeType = EncoderFormat.AAC_MIME,
        sampleRate = sampleRate,
        bitrate = EncoderFormat.AAC_BITRATE,
        container = AudioContainer.M4A,
    )

    private fun informe(section: String, lines: List<String>) {
        val formatted = lines.map { "[$section] $it" }
        File(context.filesDir, REPORT_NAME)
            .appendText(formatted.joinToString(separator = "\n", postfix = "\n"))
        formatted.forEach { Log.i(TAG, it) }
    }

    private fun outputFileNamed(name: String, format: EncoderFormat): File =
        File(context.filesDir, "$name${format.container.extension}")

    private fun partFileOf(output: File): File =
        File(output.parentFile, output.name + PART_SUFFIX)

    private fun configIn(voiceDir: File) = TtsConfig(
        modelPath = File(voiceDir, MODEL_NAME),
        tokensPath = File(voiceDir, TOKENS_NAME),
        espeakDataDir = File(voiceDir, ESPEAK_DIR),
    )

    private data class VoicePcm(val sampleRate: Int, val samples: FloatArray)

    private data class ValidatedAudio(val encoded: EncodedAudio, val decoded: DecodedData)

    private data class DecodedData(
        val mimeType: String,
        val sampleRate: Int,
        val channels: Int,
        val frames: Long,
        val rms: Double,
        val zeroCrossings: Long,
    )

    private data class PcmStats(
        val sampleRate: Int,
        val channels: Int,
        val frames: Long,
        val rms: Double,
        val zeroCrossings: Long,
    )

    private companion object {
        const val TAG = "AudioEncoderTest"
        const val REPORT_NAME = "audio-encoder-report.txt"
        const val PART_SUFFIX = ".part"
        const val DECIMAL_MEGABYTE = 1_000_000.0
        const val MEBIBYTE = 1024.0 * 1024.0

        /** Presupuesto de `ChapterConverter`: 20 MB/h decimales (20·10⁶ B/h). */
        const val MAX_DECIMAL_BYTES_PER_HOUR = 20_000_000L

        /** Se afirma también el equivalente estricto en MiB/h. */
        const val MAX_MEBIBYTES_PER_HOUR = 20.0
        const val MAX_DURATION_DRIFT_MS = 100L

        /** AAC añade priming y relleno de trama que MediaMuxer no recorta. */
        const val AAC_DURATION_DRIFT_MS = 250L

        /** Muestra mínima de síntesis para medir el presupuesto de tamaño. */
        const val TARGET_MIN_MS = 180_000L
        const val TARGET_MAX_MS = 210_000L
        const val MAX_SYNTHESIS_ATTEMPTS = 200
        const val PLAYBACK_PROBE_MS = 500L
        const val PCM_BYTES_PER_FRAME = 2L
        const val DECODE_TIMEOUT_US = 10_000L

        /**
         * El decoder software de Opus del emulador corre más lento que tiempo
         * real: la muestra de ≥3 min superó los 30 s de la versión anterior.
         */
        const val DECODE_TIMEOUT_SECONDS = 180L
        const val PROBE_BITRATE = 32_000

        /** RMS mínimo en unidades PCM16 (la voz callada ronda el silencio). */
        const val MIN_VOICE_RMS = 50.0

        const val TONE_HZ = 440.0
        const val TONE_MS = 2_000L
        const val TONE_AMPLITUDE = 0.5
        const val TONE_CROSSING_TOLERANCE = 0.05
        const val MIN_TONE_RMS = 1_000.0

        val SENTENCES = listOf(
            "El que lee mucho y anda mucho, ve mucho y sabe mucho.",
            "La libertad, Sancho, es uno de los más preciosos dones que a los " +
                "hombres dieron los cielos.",
        )

        val SAMPLE_RATE_CANDIDATES = listOf(8_000, 12_000, 16_000, 22_050, 24_000, 32_000, 44_100, 48_000)
    }
}
