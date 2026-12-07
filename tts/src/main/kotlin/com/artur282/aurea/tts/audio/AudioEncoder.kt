package com.artur282.aurea.tts.audio

import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaCodecList
import android.media.MediaFormat
import android.media.MediaMuxer
import com.artur282.aurea.tts.ZeroSampleAudioException
import java.io.File
import java.io.IOException
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.concurrent.TimeUnit
import kotlin.math.roundToInt

/**
 * Codifica PCM float mono a [format] (`AudioEncoder` → `MediaMuxer`).
 *
 * **Fichero `.part`:** durante la codificación se escribe
 * `<salida>.part` y el fichero final sólo aparece cuando [finish] termina bien
 * (renombrado en la misma carpeta). Así un corte a mitad nunca deja un
 * capítulo "válido" a medias, y [close] sin [finish] aborta y borra el `.part`.
 * Si la publicación falla después de haber codificado audio, el `.part` se
 * conserva para diagnóstico/recuperación en vez de destruirlo.
 *
 * **Uso:**
 * ```
 * AudioEncoder(chapterFile, EncoderFormat.choose(engine.sampleRate)).use {
 *     it.encode(audio.samples, engine.sampleRate)
 *     val encoded = it.finish()   // fichero final + duración + bytes
 * }
 * ```
 *
 * [encode] puede llamarse varias veces (una por frase): los frames y los
 * timestamps se acumulan. La entrada a una frecuencia distinta de
 * `format.sampleRate` se remuestrea con [LinearResampler].
 *
 * **Hilos:** no es seguro para uso concurrente; úsalo desde un solo hilo
 * (la tarea de conversión le dará su propio hilo).
 */
class AudioEncoder(
    val outputFile: File,
    val format: EncoderFormat,
) : AutoCloseable {

    private val partFile = File(outputFile.parentFile, outputFile.name + PART_SUFFIX)
    private val codec = createEncoder()
    private var muxer: MediaMuxer? = null
    private var trackIndex = NO_TRACK
    private var muxerStarted = false
    private var framesEncoded = 0L
    private var finished: EncodedAudio? = null
    private var released = false

    /**
     * Añade [samples] (float en [-1, 1] a [sourceSampleRate]) al capítulo.
     *
     * @throws IllegalStateException si el encoder ya se finalizó o liberó.
     */
    fun encode(samples: FloatArray, sourceSampleRate: Int) {
        checkUsable()
        if (samples.isEmpty()) return
        feed(toPcm16(LinearResampler.resample(samples, sourceSampleRate, format.sampleRate)))
    }

    /**
     * Señaliza EOS, drena el encoder, cierra el muxer y publica el fichero
     * final renombrando el `.part`. Idempotente: la segunda llamada devuelve el
     * mismo resultado.
     *
     * @throws IllegalStateException si no se añadió audio (entrada vacía) o si
     *   el encoder/muxer fallan antes de publicar.
     */
    fun finish(): EncodedAudio {
        finished?.let { return it }
        check(!released) { "El encoder ya se liberó" }
        var published = false
        try {
            if (framesEncoded == 0L) {
                throw ZeroSampleAudioException(
                    "No se puede finalizar el encoder: la entrada está vacía",
                )
            }
            signalEndOfInputStream()
            drainUntilEndOfStream()
            releaseCodecAndMuxer()
            publish()
            published = true
        } finally {
            if (!published) {
                releaseCodecAndMuxer()
                if (framesEncoded == 0L) partFile.delete()
            }
        }
        val result = EncodedAudio(
            file = outputFile,
            bytes = outputFile.length(),
            durationMs = framesEncoded * 1000L / format.sampleRate,
            frames = framesEncoded,
            format = format,
        )
        finished = result
        return result
    }

    /** Aborta sin publicar: libera codec/muxer y borra el `.part`. Idempotente. */
    override fun close() {
        if (finished != null || released) return
        releaseCodecAndMuxer()
        partFile.delete()
    }

    private fun createEncoder(): MediaCodec {
        partFile.parentFile?.mkdirs()
        val mediaFormat = codecFormat()
        val encoderName = MediaCodecList(MediaCodecList.REGULAR_CODECS)
            .findEncoderForFormat(mediaFormat)
        checkNotNull(encoderName) {
            "No hay encoder para ${format.mimeType} a ${format.sampleRate} Hz"
        }
        val newCodec = try {
            MediaCodec.createByCodecName(encoderName)
        } catch (error: IOException) {
            throw IllegalStateException("No se pudo crear el encoder '$encoderName'", error)
        }
        try {
            newCodec.configure(mediaFormat, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
            newCodec.start()
        } catch (error: RuntimeException) {
            newCodec.release()
            throw error
        }
        return newCodec
    }

    private fun codecFormat(): MediaFormat {
        val mediaFormat = MediaFormat.createAudioFormat(
            format.mimeType,
            format.sampleRate,
            MONO_CHANNELS,
        )
        mediaFormat.setInteger(MediaFormat.KEY_BIT_RATE, format.bitrate)
        // Sin KEY_MAX_INPUT_SIZE algunos encoders (el Opus del emulador a
        // 16000/24000 Hz, por ejemplo) entregan buffers de entrada de capacidad
        // cero: feed() no avanzaría y el capítulo moriría por timeout.
        mediaFormat.setInteger(MediaFormat.KEY_MAX_INPUT_SIZE, maxInputSizeBytes())
        if (format.mimeType == EncoderFormat.AAC_MIME) {
            mediaFormat.setInteger(
                MediaFormat.KEY_AAC_PROFILE,
                MediaCodecInfo.CodecProfileLevel.AACObjectLC,
            )
        }
        return mediaFormat
    }

    private fun feed(pcm: ByteArray) {
        var offset = 0
        while (offset < pcm.size) {
            val inputIndex = awaitInputBuffer()
            val buffer = codec.getInputBuffer(inputIndex)!!
            val size = minOf(buffer.capacity(), pcm.size - offset)
            check(size > 0) {
                "El encoder devolvió un buffer de entrada sin capacidad " +
                    "(capacidad=${buffer.capacity()}, formato=${format.mimeType} " +
                    "a ${format.sampleRate} Hz)"
            }
            buffer.clear()
            buffer.put(pcm, offset, size)
            codec.queueInputBuffer(inputIndex, 0, size, presentationTimeUs(), 0)
            offset += size
            framesEncoded += size / PCM_BYTES_PER_FRAME
            drainOutput()
        }
    }

    /**
     * Drena salida mientras haya. Con [timeoutUs] > 0 espera ese tiempo a que
     * aparezca un buffer: es lo que desbloquea al encoder cuando retiene los
     * buffers de entrada hasta que se liberan los de salida.
     */
    private fun drainOutput(timeoutUs: Long = 0L) {
        val info = MediaCodec.BufferInfo()
        while (true) {
            when (val outputIndex = codec.dequeueOutputBuffer(info, timeoutUs)) {
                MediaCodec.INFO_TRY_AGAIN_LATER -> return
                MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> startMuxer(codec.outputFormat)
                else -> if (outputIndex >= 0) writeOutput(outputIndex, info)
            }
        }
    }

    private fun drainUntilEndOfStream() {
        val info = MediaCodec.BufferInfo()
        val deadlineNs = System.nanoTime() + TimeUnit.SECONDS.toNanos(DRAIN_TIMEOUT_SECONDS)
        var sawEndOfStream = false
        while (!sawEndOfStream && System.nanoTime() < deadlineNs) {
            when (val outputIndex = codec.dequeueOutputBuffer(info, DEQUEUE_TIMEOUT_US)) {
                MediaCodec.INFO_TRY_AGAIN_LATER -> Unit
                MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> startMuxer(codec.outputFormat)
                else -> if (outputIndex >= 0) {
                    sawEndOfStream =
                        info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0
                    writeOutput(outputIndex, info)
                }
            }
        }
        check(sawEndOfStream) { "El encoder no alcanzó EOS en $DRAIN_TIMEOUT_SECONDS s" }
    }

    private fun signalEndOfInputStream() {
        val inputIndex = awaitInputBuffer()
        codec.queueInputBuffer(
            inputIndex,
            0,
            0,
            presentationTimeUs(),
            MediaCodec.BUFFER_FLAG_END_OF_STREAM,
        )
    }

    private fun writeOutput(outputIndex: Int, info: MediaCodec.BufferInfo) {
        val buffer = codec.getOutputBuffer(outputIndex)!!
        if (info.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG != 0) {
            info.size = 0
        }
        if (info.size > 0) {
            if (!muxerStarted) startMuxer(codec.outputFormat)
            val activeMuxer = checkNotNull(muxer) { "El muxer no se creó" }
            check(muxerStarted) { "El muxer no arrancó antes de escribir muestras" }
            buffer.position(info.offset)
            buffer.limit(info.offset + info.size)
            activeMuxer.writeSampleData(trackIndex, buffer, info)
        }
        codec.releaseOutputBuffer(outputIndex, false)
    }

    private fun startMuxer(codecOutput: MediaFormat) {
        if (muxerStarted) return
        val newMuxer = MediaMuxer(partFile.absolutePath, format.container.muxerOutput)
        muxer = newMuxer
        trackIndex = newMuxer.addTrack(codecOutput)
        newMuxer.start()
        muxerStarted = true
    }

    private fun awaitInputBuffer(): Int {
        val deadlineNs = System.nanoTime() + TimeUnit.SECONDS.toNanos(INPUT_TIMEOUT_SECONDS)
        while (System.nanoTime() < deadlineNs) {
            val inputIndex = codec.dequeueInputBuffer(DEQUEUE_TIMEOUT_US)
            if (inputIndex >= 0) return inputIndex
            // Sin buffer de entrada puede ser que el encoder esté esperando a
            // que se liberen buffers de salida (algunos C2 los retienen hasta
            // llenar una trama): drenar bloqueando un poco evita el deadlock.
            drainOutput(DEQUEUE_TIMEOUT_US)
        }
        error("El encoder no liberó un buffer de entrada en $INPUT_TIMEOUT_SECONDS s")
    }

    private fun releaseCodecAndMuxer() {
        if (released) return
        released = true
        try {
            codec.stop()
        } catch (_: IllegalStateException) {
            // El codec ya venía parado por un fallo anterior.
        }
        codec.release()
        val activeMuxer = muxer ?: return
        if (muxerStarted) {
            try {
                activeMuxer.stop()
            } catch (_: IllegalStateException) {
                // Sin muestras o ya parado: release() limpia igualmente.
            }
        }
        activeMuxer.release()
    }

    private fun publish() {
        if (partFile.renameTo(outputFile)) return
        try {
            partFile.copyTo(outputFile, overwrite = true)
        } catch (error: IOException) {
            throw IllegalStateException(
                "No se pudo publicar ${outputFile.absolutePath}: se conserva " +
                    partFile.absolutePath,
                error,
            )
        }
        partFile.delete()
    }

    private fun checkUsable() {
        check(!released) { "El encoder ya se liberó" }
        check(finished == null) { "El encoder ya se finalizó" }
    }

    /** 100 ms de PCM mono 16 bits: ventana cómoda para cualquier encoder. */
    private fun maxInputSizeBytes(): Int =
        (format.sampleRate * PCM_BYTES_PER_FRAME / INPUT_WINDOW_DIVISOR)
            .coerceAtLeast(MIN_INPUT_BYTES)

    private fun presentationTimeUs(): Long =
        framesEncoded * MICROSECONDS_PER_SECOND / format.sampleRate

    private fun toPcm16(samples: FloatArray): ByteArray {
        val pcm = ByteBuffer.allocate(samples.size * PCM_BYTES_PER_FRAME)
            .order(ByteOrder.LITTLE_ENDIAN)
        samples.forEach { pcm.putShort(sampleToPcm16(it)) }
        return pcm.array()
    }

    private fun sampleToPcm16(sample: Float): Short =
        (sample.coerceIn(-1f, 1f) * Short.MAX_VALUE).roundToInt().toShort()

    private companion object {
        const val MONO_CHANNELS = 1
        const val PCM_BYTES_PER_FRAME = 2
        const val NO_TRACK = -1
        const val PART_SUFFIX = ".part"
        const val DEQUEUE_TIMEOUT_US = 10_000L
        const val INPUT_TIMEOUT_SECONDS = 10L
        const val DRAIN_TIMEOUT_SECONDS = 10L
        const val MICROSECONDS_PER_SECOND = 1_000_000L

        /** Divisor de 1 s: los buffers de entrada piden 100 ms de PCM. */
        const val INPUT_WINDOW_DIVISOR = 10

        /** Piso de capacidad para frecuencias muy bajas. */
        const val MIN_INPUT_BYTES = 1_024
    }
}

/** Resultado de codificar un capítulo: fichero final, bytes y duración. */
data class EncodedAudio(
    val file: File,
    val bytes: Long,
    val durationMs: Long,
    val frames: Long,
    val format: EncoderFormat,
)
