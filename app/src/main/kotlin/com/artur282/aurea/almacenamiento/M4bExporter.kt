package com.artur282.aurea.almacenamiento

import android.media.AudioFormat
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.os.Build
import android.media.MediaMuxer
import com.artur282.aurea.tts.audio.AudioContainer
import com.artur282.aurea.tts.audio.AudioEncoder
import com.artur282.aurea.tts.audio.EncoderFormat
import java.io.BufferedOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.OutputStream
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.file.Files
import java.util.concurrent.TimeUnit
import kotlin.math.abs
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext

/** Un capítulo ya convertido: título visible y fichero de audio publicado. */
data class M4bChapter(
    val title: String,
    val audioFile: File,
)

/** Pedido completo de exportación: metadatos del libro y capítulos en orden. */
data class M4bRequest(
    val title: String,
    val author: String? = null,
    val coverFile: File? = null,
    val chapters: List<M4bChapter>,
)

/** Progreso de la exportación: `0..100` y el paso actual en lenguaje humano. */
data class M4bProgress(
    val percent: Int,
    val detail: String? = null,
)

/** Resultado de una exportación completa; [bytes] es el tamaño del M4B. */
data class M4bExportResult(
    val chapters: Int,
    val durationMs: Long,
    val bytes: Long,
    val coverRequested: Boolean,
    val coverEmbedded: Boolean,
)

/**
 * Exporta varios capítulos convertidos a un único `.m4b` (MP4 con AAC, caja
 * `chpl` y metadatos iTunes), sin ffmpeg-kit ni dependencias externas.
 *
 * **Audio:**
 * - Un capítulo `.m4a` se copia tal cual: se leen sus muestras AAC con
 *   [MediaExtractor] y se escriben en un único [MediaMuxer] ajustando el
 *   `presentationTimeUs` por la duración acumulada.
 * - Un capítulo `.ogg` (Opus) se decodifica con [MediaCodec] a PCM y se
 *   re-codifica a AAC-LC con [AudioEncoder]; después se copian las muestras del
 *   `.m4a` temporal. Se usa el sample rate del primer `.m4a` (si hay alguno)
 *   o el del primer Opus, y [AudioEncoder] remuestrea cuando hace falta.
 *
 * **Metadatos:** tras muxar, [Mp4BoxEditor] inyecta `udta/chpl` y
 * `udta/meta/ilst` en el `moov` y el fichero se reescribe copiando el `mdat`
 * en streaming. Si el `moov` original estaba antes del `mdat`, se ajustan los
 * `stco`/`co64` por el crecimiento.
 *
 * **Destino:** el M4B se termina en [temporaryDirectory] y sólo entonces se
 * copia a [OutputStream]. Así el documento SAF nunca queda a medias: si algo
 * falla antes, el llamador borra el URI sin contenido válido.
 *
 * **Hilos:** [export] es `suspend` y trabaja en [Dispatchers.IO]; el callback
 * de progreso puede invocarse desde ese hilo.
 */
class M4bExporter(private val temporaryDirectory: File) {

    suspend fun export(
        request: M4bRequest,
        output: OutputStream,
        onProgress: (M4bProgress) -> Unit = {},
    ): M4bExportResult = withContext(Dispatchers.IO) {
        val chapters = request.chapters
        require(chapters.isNotEmpty()) { "No hay capítulos para exportar" }
        chapters.forEach { chapter ->
            require(chapter.audioFile.isFile) {
                "Falta el audio del capítulo '${chapter.title}': " +
                    chapter.audioFile.absolutePath
            }
        }
        temporaryDirectory.mkdirs()
        val work = Files.createTempDirectory(temporaryDirectory.toPath(), "m4b-").toFile()
        try {
            val probed = chapters.map { ProbedChapter(it, probeFormat(it.audioFile)) }
            val audioTarget = chooseTarget(probed)
            val prepared = prepare(probed, audioTarget, work) { done, total ->
                onProgress(
                    M4bProgress(
                        percent = PREPARE_PERCENT * done / total,
                        detail = "Preparando capítulos: $done de $total",
                    ),
                )
            }
            currentCoroutineContext().ensureActive()
            val muxed = File(work, "audio.mp4")
            val muxResult = mux(muxed, prepared) { done, total ->
                onProgress(
                    M4bProgress(
                        percent = PREPARE_PERCENT + MUX_PERCENT * done / total,
                        detail = "Uniendo audio: $done de $total",
                    ),
                )
            }
            onProgress(
                M4bProgress(
                    percent = PREPARE_PERCENT + MUX_PERCENT,
                    detail = "Escribiendo capítulos y portada",
                ),
            )
            val coverRequested = request.coverFile != null
            val cover = request.coverFile?.takeIf { it.isFile }?.let(::readCover)
            val tags = Mp4Tags(
                title = request.title.takeIf { it.isNotBlank() },
                artist = request.author?.takeIf { it.isNotBlank() },
                cover = cover,
            )
            val moov = readMoov(muxed)
            val metadataMoov = Mp4BoxEditor.addMetadata(moov, muxResult.marks, tags)
            val finalFile = File(work, "final.m4b")
            writeWithMetadata(muxed, finalFile, metadataMoov, moov)
            onProgress(M4bProgress(percent = COPY_PERCENT, detail = "Copiando al destino"))
            var lastCopyPercent = COPY_PERCENT
            copyTo(output, finalFile) { copied, total ->
                val fraction = if (total <= 0) 1f else copied.toFloat() / total
                val percent = COPY_PERCENT +
                    ((MAX_PERCENT - COPY_PERCENT) * fraction).toInt()
                if (percent != lastCopyPercent) {
                    lastCopyPercent = percent
                    onProgress(M4bProgress(percent = percent, detail = "Copiando al destino"))
                }
            }
            onProgress(M4bProgress(percent = MAX_PERCENT, detail = "M4B listo"))
            M4bExportResult(
                chapters = chapters.size,
                durationMs = muxResult.endUs / 1000,
                bytes = finalFile.length(),
                coverRequested = coverRequested,
                coverEmbedded = cover != null,
            )
        } finally {
            work.deleteRecursively()
        }
    }

    /** Formato de salida que se busca para todos los capítulos. */
    private data class AudioTarget(
        val sampleRate: Int,
        val channelCount: Int,
        val format: MediaFormat?,
    )

    private data class ProbedChapter(
        val chapter: M4bChapter,
        val format: MediaFormat,
    )

    private data class PreparedChapter(
        val title: String,
        val audioFile: File,
        val format: MediaFormat,
    )

    private data class MuxResult(
        val marks: List<ChapterMark>,
        val endUs: Long,
    )

    private data class TopLevelBox(
        val type: String,
        val offset: Long,
        val size: Long,
    )

    /**
     * Si hay algún `.m4a`, su formato manda (se copia sin re-codificar). Si
     * todo es Opus, se codifica AAC a la frecuencia del primer capítulo.
     */
    private fun chooseTarget(chapters: List<ProbedChapter>): AudioTarget {
        chapters.firstOrNull { isAudioMp4(it.format) }?.let { mp4 ->
            return AudioTarget(
                sampleRate = mp4.format.getInteger(MediaFormat.KEY_SAMPLE_RATE),
                channelCount = mp4.format.getInteger(MediaFormat.KEY_CHANNEL_COUNT),
                format = mp4.format,
            )
        }
        val sourceRate = chapters.first()
            .format
            .getInteger(MediaFormat.KEY_SAMPLE_RATE)
            .takeIf { it > 0 }
            ?: DEFAULT_AAC_SAMPLE_RATE
        return AudioTarget(
            sampleRate = aacSampleRate(sourceRate),
            channelCount = MONO_CHANNELS,
            format = null,
        )
    }

    private suspend fun prepare(
        chapters: List<ProbedChapter>,
        target: AudioTarget,
        work: File,
        onProgress: (Int, Int) -> Unit,
    ): List<PreparedChapter> {
        val prepared = mutableListOf<PreparedChapter>()
        chapters.forEachIndexed { index, probed ->
            currentCoroutineContext().ensureActive()
            val chapter = probed.chapter
            if (isAudioMp4(probed.format) && isCompatible(probed.format, target.format)) {
                prepared += PreparedChapter(chapter.title, chapter.audioFile, probed.format)
            } else {
                check(target.channelCount == MONO_CHANNELS) {
                    "No se puede re-codificar '${chapter.title}' a " +
                        "${target.channelCount} canales: el encoder de la app es mono"
                }
                val temp = File(work, "chapter-$index.m4a")
                reencode(chapter.audioFile, target.sampleRate, temp)
                prepared += PreparedChapter(chapter.title, temp, probeFormat(temp))
            }
            onProgress(index + 1, chapters.size)
        }
        return prepared
    }

    private fun isCompatible(format: MediaFormat, target: MediaFormat?): Boolean {
        if (target == null || !isAudioMp4(format)) return false
        if (format.getInteger(MediaFormat.KEY_SAMPLE_RATE) !=
            target.getInteger(MediaFormat.KEY_SAMPLE_RATE)
        ) {
            return false
        }
        if (format.getInteger(MediaFormat.KEY_CHANNEL_COUNT) !=
            target.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
        ) {
            return false
        }
        val csd = copyBytes(format.getByteBuffer(CSD_0))
        val targetCsd = copyBytes(target.getByteBuffer(CSD_0))
        return csd == null || targetCsd == null || csd.contentEquals(targetCsd)
    }

    private fun isAudioMp4(format: MediaFormat): Boolean {
        val mime = format.getString(MediaFormat.KEY_MIME) ?: return false
        return mime.equals(MediaFormat.MIMETYPE_AUDIO_AAC, ignoreCase = true)
    }

    private suspend fun reencode(source: File, targetSampleRate: Int, output: File) {
        val format = EncoderFormat(
            mimeType = EncoderFormat.AAC_MIME,
            sampleRate = targetSampleRate,
            bitrate = EncoderFormat.AAC_BITRATE,
            container = AudioContainer.M4A,
        )
        AudioEncoder(output, format).use { encoder ->
            decodeToPcm(source) { samples, sampleRate ->
                encoder.encode(samples, sampleRate)
            }
            encoder.finish()
        }
    }

    /**
     * Decodifica [source] a PCM y entrega bloques mono en `FloatArray`.
     * Acepta PCM 16 bits (lo normal en Opus), float y 8 bits, y mezcla a mono
     * si el decodificador devuelve más de un canal.
     */
    private suspend fun decodeToPcm(source: File, onSamples: (FloatArray, Int) -> Unit) {
        val extractor = MediaExtractor()
        var decoder: MediaCodec? = null
        try {
            extractor.setDataSource(source.absolutePath)
            val trackIndex = firstAudioTrack(extractor)
            val inputFormat = extractor.getTrackFormat(trackIndex)
            val mime = inputFormat.getString(MediaFormat.KEY_MIME)
                ?: error("La pista de audio de ${source.name} no declara MIME")
            extractor.selectTrack(trackIndex)
            var sampleRate = inputFormat.getInteger(MediaFormat.KEY_SAMPLE_RATE)
                .takeIf { it > 0 }
                ?: DEFAULT_AAC_SAMPLE_RATE
            var channelCount = inputFormat.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
                .takeIf { it > 0 }
                ?: MONO_CHANNELS
            var pcmEncoding = AudioFormat.ENCODING_PCM_16BIT
            val codec = MediaCodec.createDecoderByType(mime)
            decoder = codec
            codec.configure(inputFormat, null, null, 0)
            codec.start()
            val info = MediaCodec.BufferInfo()
            val deadlineNs = System.nanoTime() + TimeUnit.HOURS.toNanos(DECODE_TIMEOUT_HOURS)
            var inputDone = false
            var outputDone = false
            while (!outputDone) {
                currentCoroutineContext().ensureActive()
                check(System.nanoTime() < deadlineNs) {
                    "El decodificador no terminó '${source.name}' en " +
                        "$DECODE_TIMEOUT_HOURS h"
                }
                if (!inputDone) {
                    val inputIndex = codec.dequeueInputBuffer(DEQUEUE_TIMEOUT_US)
                    if (inputIndex >= 0) {
                        val input = codec.getInputBuffer(inputIndex)
                            ?: error("El decodificador no dio buffer de entrada")
                        val size = extractor.readSampleData(input, 0)
                        if (size < 0) {
                            codec.queueInputBuffer(
                                inputIndex,
                                0,
                                0,
                                0,
                                MediaCodec.BUFFER_FLAG_END_OF_STREAM,
                            )
                            inputDone = true
                        } else {
                            codec.queueInputBuffer(
                                inputIndex,
                                0,
                                size,
                                extractor.sampleTime,
                                0,
                            )
                            extractor.advance()
                        }
                    }
                }
                when (val outputIndex = codec.dequeueOutputBuffer(info, DEQUEUE_TIMEOUT_US)) {
                    MediaCodec.INFO_TRY_AGAIN_LATER -> Unit
                    MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                        val outputFormat = codec.outputFormat
                        // getInteger(key, default) es API 29; en 26–28 se lee
                        // el valor obligatorio y se conserva el fallback local.
                        sampleRate = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                            outputFormat.getInteger(MediaFormat.KEY_SAMPLE_RATE, sampleRate)
                        } else {
                            outputFormat.getInteger(MediaFormat.KEY_SAMPLE_RATE)
                        }
                        channelCount = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                            outputFormat.getInteger(MediaFormat.KEY_CHANNEL_COUNT, channelCount)
                        } else {
                            outputFormat.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
                        }
                        pcmEncoding = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                            outputFormat.getInteger(
                                MediaFormat.KEY_PCM_ENCODING,
                                AudioFormat.ENCODING_PCM_16BIT,
                            )
                        } else {
                            runCatching {
                                outputFormat.getInteger(MediaFormat.KEY_PCM_ENCODING)
                            }.getOrDefault(AudioFormat.ENCODING_PCM_16BIT)
                        }
                    }

                    else -> if (outputIndex >= 0) {
                        if (info.size > 0) {
                            val output = codec.getOutputBuffer(outputIndex)
                                ?: error("El decodificador no dio buffer de salida")
                            val samples = pcmToMonoFloat(
                                output,
                                info.offset,
                                info.size,
                                channelCount,
                                pcmEncoding,
                            )
                            if (samples.isNotEmpty()) onSamples(samples, sampleRate)
                        }
                        outputDone =
                            info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0
                        codec.releaseOutputBuffer(outputIndex, false)
                    }
                }
            }
        } finally {
            decoder?.let { codec ->
                try {
                    codec.stop()
                } catch (_: IllegalStateException) {
                    // Ya venía parado por un fallo anterior.
                }
                codec.release()
            }
            extractor.release()
        }
    }

    private fun pcmToMonoFloat(
        buffer: ByteBuffer,
        offset: Int,
        size: Int,
        channelCount: Int,
        pcmEncoding: Int,
    ): FloatArray {
        val channels = channelCount.coerceAtLeast(1)
        val view = buffer.duplicate().order(ByteOrder.LITTLE_ENDIAN)
        view.position(offset)
        view.limit(offset + size)
        return when (pcmEncoding) {
            AudioFormat.ENCODING_PCM_FLOAT -> {
                val frames = size / (Float.SIZE_BYTES * channels)
                FloatArray(frames) {
                    var sum = 0f
                    repeat(channels) { sum += view.float }
                    sum / channels
                }
            }

            AudioFormat.ENCODING_PCM_16BIT -> {
                val frames = size / (Short.SIZE_BYTES * channels)
                FloatArray(frames) {
                    var sum = 0f
                    repeat(channels) { sum += view.short / PCM16_SCALE }
                    sum / channels
                }
            }

            AudioFormat.ENCODING_PCM_8BIT -> {
                val frames = size / channels
                FloatArray(frames) {
                    var sum = 0f
                    repeat(channels) { sum += (view.get().toInt() and 0xFF) - 128 }
                    sum / (channels * 128f)
                }
            }

            else -> error("Codificación PCM no soportada: $pcmEncoding")
        }
    }

    private suspend fun mux(
        output: File,
        chapters: List<PreparedChapter>,
        onProgress: (Int, Int) -> Unit,
    ): MuxResult {
        val muxer = MediaMuxer(output.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
        var started = false
        try {
            val track = muxer.addTrack(muxerFormat(chapters.first().format))
            muxer.start()
            started = true
            val marks = mutableListOf<ChapterMark>()
            var baseUs = 0L
            chapters.forEachIndexed { index, chapter ->
                marks += ChapterMark(start100Ns = baseUs * 10, title = chapter.title)
                baseUs += copySamples(chapter, track, muxer, baseUs)
                onProgress(index + 1, chapters.size)
            }
            muxer.stop()
            started = false
            return MuxResult(marks, baseUs)
        } finally {
            if (started) {
                runCatching { muxer.stop() }
            }
            muxer.release()
        }
    }

    /** Formato limpio para el muxer: MIME, frecuencia, canales y `csd` copiados. */
    private fun muxerFormat(format: MediaFormat): MediaFormat {
        val mime = format.getString(MediaFormat.KEY_MIME)
            ?: error("El audio no declara MIME")
        val clean = MediaFormat.createAudioFormat(
            mime,
            format.getInteger(MediaFormat.KEY_SAMPLE_RATE),
            format.getInteger(MediaFormat.KEY_CHANNEL_COUNT),
        )
        if (format.containsKey(MediaFormat.KEY_BIT_RATE)) {
            clean.setInteger(
                MediaFormat.KEY_BIT_RATE,
                format.getInteger(MediaFormat.KEY_BIT_RATE),
            )
        }
        CSD_KEYS.forEach { key ->
            format.getByteBuffer(key)?.let { clean.setByteBuffer(key, it.duplicate()) }
        }
        return clean
    }

    /**
     * Copia las muestras de [chapter] desplazadas [baseUs] y devuelve cuánto
     * dura el capítulo en microsegundos.
     */
    private suspend fun copySamples(
        chapter: PreparedChapter,
        track: Int,
        muxer: MediaMuxer,
        baseUs: Long,
    ): Long {
        val extractor = MediaExtractor()
        try {
            extractor.setDataSource(chapter.audioFile.absolutePath)
            extractor.selectTrack(firstAudioTrack(extractor))
            val buffer = ByteBuffer.allocateDirect(SAMPLE_BUFFER_BYTES)
            val info = MediaCodec.BufferInfo()
            var firstSampleUs = -1L
            var lastRelativeUs = 0L
            while (true) {
                currentCoroutineContext().ensureActive()
                val size = extractor.readSampleData(buffer, 0)
                if (size < 0) break
                val sampleTimeUs = extractor.sampleTime
                if (sampleTimeUs >= 0) {
                    if (firstSampleUs < 0) firstSampleUs = sampleTimeUs
                    val relativeUs = (sampleTimeUs - firstSampleUs).coerceAtLeast(0L)
                    // No se reenvían los flags del extractor: SAMPLE_FLAG_PARTIAL_FRAME
                    // vale 4, el mismo bit que BUFFER_FLAG_END_OF_STREAM del muxer.
                    info.set(0, size, baseUs + relativeUs, MediaCodec.BUFFER_FLAG_KEY_FRAME)
                    buffer.position(0)
                    buffer.limit(size)
                    muxer.writeSampleData(track, buffer, info)
                    lastRelativeUs = relativeUs
                }
                extractor.advance()
            }
            val sampleRate = chapter.format
                .getInteger(MediaFormat.KEY_SAMPLE_RATE)
                .takeIf { it > 0 }
                ?: DEFAULT_AAC_SAMPLE_RATE
            return lastRelativeUs + AAC_FRAME_SAMPLE_COUNT * MICROS_PER_SECOND / sampleRate
        } finally {
            extractor.release()
        }
    }

    private fun firstAudioTrack(extractor: MediaExtractor): Int {
        for (index in 0 until extractor.trackCount) {
            val mime = extractor.getTrackFormat(index).getString(MediaFormat.KEY_MIME)
            if (mime?.startsWith("audio/") == true) return index
        }
        error("El archivo no tiene ninguna pista de audio")
    }

    private fun probeFormat(file: File): MediaFormat {
        val extractor = MediaExtractor()
        try {
            extractor.setDataSource(file.absolutePath)
            return extractor.getTrackFormat(firstAudioTrack(extractor))
        } finally {
            extractor.release()
        }
    }

    private fun readCover(file: File): CoverArt? =
        runCatching { CoverArt.from(file.readBytes()) }.getOrNull()

    private fun copyBytes(buffer: ByteBuffer?): ByteArray? {
        if (buffer == null) return null
        val duplicate = buffer.duplicate()
        val bytes = ByteArray(duplicate.remaining())
        duplicate.get(bytes)
        return bytes
    }

    private fun aacSampleRate(sourceRate: Int): Int =
        AAC_SAMPLE_RATES.minByOrNull { abs(it - sourceRate) } ?: DEFAULT_AAC_SAMPLE_RATE

    private fun readMoov(file: File): ByteArray {
        val moovs = topLevelBoxes(file).filter { it.type == "moov" }
        require(moovs.size == 1) {
            "El MP4 de trabajo debe tener una caja moov y tiene ${moovs.size}"
        }
        return readBox(file, moovs.single())
    }

    /**
     * Reescribe [source] en [target] conservando todas las cajas de nivel
     * superior en orden y sustituyendo `moov` por [newMoov]. El `mdat` se copia
     * en streaming, nunca entero en memoria.
     */
    private fun writeWithMetadata(
        source: File,
        target: File,
        newMoov: ByteArray,
        oldMoov: ByteArray,
    ) {
        val boxes = topLevelBoxes(source)
        val moov = boxes.singleOrNull { it.type == "moov" }
            ?: error("El MP4 de trabajo no tiene una única caja moov")
        val mdats = boxes.filter { it.type == "mdat" }
        val mdatStart = mdats.minOfOrNull { it.offset }
        val mdatEnd = mdats.maxOfOrNull { it.offset + it.size }
        val finalMoov = if (mdatStart != null && mdatEnd != null) {
            when {
                moov.offset < mdatStart -> {
                    val delta = (newMoov.size - oldMoov.size).toLong()
                    if (delta == 0L) {
                        newMoov
                    } else {
                        Mp4BoxEditor.shiftChunkOffsets(newMoov, delta)
                    }
                }

                moov.offset >= mdatEnd -> newMoov
                else -> error("La caja moov está intercalada entre fragmentos mdat")
            }
        } else {
            newMoov
        }
        BufferedOutputStream(FileOutputStream(target)).use { out ->
            RandomAccessFile(source, "r").use { raf ->
                boxes.forEach { box ->
                    if (box.type == "moov") {
                        out.write(finalMoov)
                    } else {
                        copyRange(raf, out, box.offset, box.size)
                    }
                }
            }
        }
    }

    private fun topLevelBoxes(file: File): List<TopLevelBox> {
        val boxes = mutableListOf<TopLevelBox>()
        RandomAccessFile(file, "r").use { raf ->
            val length = raf.length()
            var offset = 0L
            while (offset < length) {
                require(length - offset >= MP4_BOX_HEADER_SIZE) {
                    "Caja de nivel superior truncada en $offset"
                }
                raf.seek(offset)
                val size32 = raf.readInt().toLong() and 0xFFFFFFFFL
                val typeBytes = ByteArray(4)
                raf.readFully(typeBytes)
                val type = String(typeBytes, Charsets.ISO_8859_1)
                val headerSize: Long
                val size: Long = when (size32) {
                    0L -> {
                        headerSize = MP4_BOX_HEADER_SIZE.toLong()
                        length - offset
                    }

                    1L -> {
                        headerSize = MP4_LARGE_BOX_HEADER
                        raf.readLong()
                    }

                    else -> {
                        headerSize = MP4_BOX_HEADER_SIZE.toLong()
                        size32
                    }
                }
                require(size >= headerSize) { "Caja '$type' con tamaño inválido: $size" }
                require(offset + size <= length) { "Caja '$type' truncada" }
                boxes += TopLevelBox(type, offset, size)
                offset += size
            }
        }
        return boxes
    }

    private fun readBox(file: File, box: TopLevelBox): ByteArray {
        require(box.size <= MAX_EDITABLE_BOX_BYTES) {
            "La caja '${box.type}' es demasiado grande para editarla"
        }
        val bytes = ByteArray(box.size.toInt())
        RandomAccessFile(file, "r").use { raf ->
            raf.seek(box.offset)
            raf.readFully(bytes)
        }
        return bytes
    }

    private fun copyRange(
        raf: RandomAccessFile,
        out: BufferedOutputStream,
        offset: Long,
        size: Long,
    ) {
        raf.seek(offset)
        var remaining = size
        val buffer = ByteArray(COPY_BUFFER_BYTES)
        while (remaining > 0) {
            val read = raf.read(buffer, 0, minOf(buffer.size.toLong(), remaining).toInt())
            check(read > 0) { "Lectura truncada del MP4 de trabajo" }
            out.write(buffer, 0, read)
            remaining -= read
        }
    }

    private fun copyTo(output: OutputStream, source: File, onProgress: (Long, Long) -> Unit) {
        val total = source.length()
        var copied = 0L
        FileInputStream(source).use { input ->
            val buffer = ByteArray(COPY_BUFFER_BYTES)
            while (true) {
                val read = input.read(buffer)
                if (read < 0) break
                output.write(buffer, 0, read)
                copied += read
                onProgress(copied, total)
            }
        }
        output.flush()
    }

    private companion object {
        const val MONO_CHANNELS = 1
        const val PREPARE_PERCENT = 65
        const val MUX_PERCENT = 25
        const val COPY_PERCENT = 92
        const val MAX_PERCENT = 100
        const val AAC_FRAME_SAMPLE_COUNT = 1024L
        const val MICROS_PER_SECOND = 1_000_000L
        const val DEQUEUE_TIMEOUT_US = 10_000L
        const val DECODE_TIMEOUT_HOURS = 2L
        const val SAMPLE_BUFFER_BYTES = 1 shl 20
        const val COPY_BUFFER_BYTES = 64 * 1024
        const val MAX_EDITABLE_BOX_BYTES = 64L * 1024 * 1024
        const val PCM16_SCALE = 32_768f
        const val DEFAULT_AAC_SAMPLE_RATE = 48_000
        const val CSD_0 = "csd-0"
        const val MP4_LARGE_BOX_HEADER = 16L
        val CSD_KEYS = listOf("csd-0", "csd-1")
        val AAC_SAMPLE_RATES = intArrayOf(
            8_000,
            11_025,
            12_000,
            16_000,
            22_050,
            24_000,
            32_000,
            44_100,
            48_000,
        )
    }
}
