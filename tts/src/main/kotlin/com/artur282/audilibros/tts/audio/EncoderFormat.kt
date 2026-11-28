package com.artur282.audilibros.tts.audio

import android.media.MediaCodecInfo
import android.media.MediaCodecList
import android.media.MediaMuxer
import android.os.Build

/**
 * Contenedor del fichero codificado y su extensión (con punto, lista para
 * componer el nombre del capítulo).
 */
enum class AudioContainer(val extension: String, internal val muxerOutput: Int) {
    OGG(".ogg", MediaMuxer.OutputFormat.MUXER_OUTPUT_OGG),
    M4A(".m4a", MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4),
}

/**
 * Formato de salida decidido en runtime: MIME, frecuencia de entrada del
 * encoder, bitrate y contenedor.
 *
 * **Por qué Opus primero (API 29+):** el encoder nativo `audio/opus` entra en
 * Android 10 (`Build.VERSION_CODES.Q`); antes no existe. A 24 kbps mono VBR con
 * 3 min de voz real en el emulador API 36 se midieron 15.98 MB/h decimales
 * (≈15.2 MiB/h; el payload son ~10.8 MB/h y el framing de las páginas Ogg
 * añade ~40 %), un 20 % por debajo del presupuesto de 20 MB/h decimales de
 * `ChapterConverter`, con licencia libre y sin regalías (`ARQUITECTURA.md` §5).
 *
 * **Por qué 48000 Hz:** Opus admite 8/12/16/24/48000 Hz; el pipeline elige
 * 48000 como formato común (Kokoro entrega 24000 Hz y antes Piper 22050 Hz)
 * y remuestrea con [LinearResampler].
 *
 * **Por qué AAC-LC de reserva:** en API 26–28 (o si el dispositivo no trae
 * encoder Opus) se usa `audio/mp4a-latm` a 40 kbps dentro de M4A, manteniendo
 * la frecuencia del motor cuando es válida para AAC (8000–48000 Hz) y
 * evitando así un remuestreo innecesario.
 */
data class EncoderFormat(
    val mimeType: String,
    val sampleRate: Int,
    val bitrate: Int,
    val container: AudioContainer,
) {

    companion object {
        const val OPUS_MIME = "audio/opus"
        const val AAC_MIME = "audio/mp4a-latm"
        const val OPUS_BITRATE = 24_000
        const val AAC_BITRATE = 40_000
        const val OPUS_SAMPLE_RATE = 48_000
        const val MIN_OPUS_API = Build.VERSION_CODES.Q

        private const val AAC_MIN_SAMPLE_RATE = 8_000
        private const val AAC_MAX_SAMPLE_RATE = 48_000
        private const val AAC_FALLBACK_SAMPLE_RATE = 44_100

        /**
         * Elige Ogg/Opus cuando la API lo permite y hay encoder que acepte los
         * 48000 Hz; en cualquier otro caso, AAC-LC/M4A.
         *
         * @param engineSampleRate frecuencia del PCM del motor (p. ej. 22050).
         */
        fun choose(engineSampleRate: Int): EncoderFormat {
            if (Build.VERSION.SDK_INT >= MIN_OPUS_API &&
                hasEncoderForSampleRate(OPUS_MIME, OPUS_SAMPLE_RATE)
            ) {
                return EncoderFormat(
                    mimeType = OPUS_MIME,
                    sampleRate = OPUS_SAMPLE_RATE,
                    bitrate = OPUS_BITRATE,
                    container = AudioContainer.OGG,
                )
            }
            return EncoderFormat(
                mimeType = AAC_MIME,
                sampleRate = aacSampleRate(engineSampleRate),
                bitrate = AAC_BITRATE,
                container = AudioContainer.M4A,
            )
        }

        /** `true` si el dispositivo trae algún encoder para [mimeType]. */
        fun hasEncoder(mimeType: String): Boolean = encodersFor(mimeType).isNotEmpty()

        /** Encoders del sistema para [mimeType] (diagnóstico del spike). */
        internal fun encodersFor(mimeType: String): List<MediaCodecInfo> =
            MediaCodecList(MediaCodecList.REGULAR_CODECS).codecInfos.filter { info ->
                info.isEncoder &&
                    info.supportedTypes.any { type -> type.equals(mimeType, ignoreCase = true) }
            }

        private fun hasEncoderForSampleRate(mimeType: String, sampleRate: Int): Boolean =
            encodersFor(mimeType).any { encoder ->
                encoder.getCapabilitiesForType(mimeType)
                    .audioCapabilities
                    ?.isSampleRateSupported(sampleRate) == true
            }

        private fun aacSampleRate(engineSampleRate: Int): Int =
            if (engineSampleRate in AAC_MIN_SAMPLE_RATE..AAC_MAX_SAMPLE_RATE) {
                engineSampleRate
            } else {
                AAC_FALLBACK_SAMPLE_RATE
            }
    }
}
