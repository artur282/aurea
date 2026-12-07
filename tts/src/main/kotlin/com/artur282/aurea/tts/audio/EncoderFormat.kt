package com.artur282.aurea.tts.audio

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
 * **Por qué la frecuencia del motor (o la siguiente de Opus):** Opus admite
 * 8/12/16/24/48000 Hz. Elegir la más chica que cubra al motor evita remuestrear
 * las voces de 16 kHz y reduce a la mitad el PCM de las de 22050 Hz (24000 Hz);
 * sólo se remuestrea a 48000 cuando la voz ya lo pide o el encoder del
 * dispositivo no soporta la frecuencia elegida.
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

        /** Frecuencia de respaldo de Opus si el encoder no soporta otra. */
        const val OPUS_FALLBACK_SAMPLE_RATE = 48_000
        const val MIN_OPUS_API = Build.VERSION_CODES.Q

        private const val AAC_MIN_SAMPLE_RATE = 8_000
        private const val AAC_MAX_SAMPLE_RATE = 48_000
        private const val AAC_FALLBACK_SAMPLE_RATE = 44_100

        /**
         * Elige Ogg/Opus a la frecuencia más chica que cubra la del motor
         * ([OpusRates.preferredFor]); si el dispositivo no la soporta, prueba
         * 48000 Hz, y en cualquier otro caso cae a AAC-LC/M4A.
         *
         * @param engineSampleRate frecuencia del PCM del motor (p. ej. 22050).
         */
        fun choose(engineSampleRate: Int): EncoderFormat {
            if (Build.VERSION.SDK_INT >= MIN_OPUS_API) {
                val preferred = OpusRates.preferredFor(engineSampleRate)
                if (hasEncoderForSampleRate(OPUS_MIME, preferred)) {
                    return EncoderFormat(
                        mimeType = OPUS_MIME,
                        sampleRate = preferred,
                        bitrate = OPUS_BITRATE,
                        container = AudioContainer.OGG,
                    )
                }
                if (preferred != OPUS_FALLBACK_SAMPLE_RATE &&
                    hasEncoderForSampleRate(OPUS_MIME, OPUS_FALLBACK_SAMPLE_RATE)
                ) {
                    return EncoderFormat(
                        mimeType = OPUS_MIME,
                        sampleRate = OPUS_FALLBACK_SAMPLE_RATE,
                        bitrate = OPUS_BITRATE,
                        container = AudioContainer.OGG,
                    )
                }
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

        internal fun hasEncoderForSampleRate(mimeType: String, sampleRate: Int): Boolean =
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
