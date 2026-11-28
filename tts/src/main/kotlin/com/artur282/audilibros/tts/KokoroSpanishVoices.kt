package com.artur282.audilibros.tts

/**
 * Las tres voces espanolas del paquete Kokoro 82M v1.0 multi-lang de
 * sherpa-onnx. Comparten un unico modelo y un unico voices.bin: el hablante se
 * elige con el sid de TtsConfig, no con otra carpeta.
 *
 * Los indices salen de la metadata speaker_names del ONNX oficial
 * (kokoro-int8-multi-lang-v1_0). El paquete v1.1 multi-lang no publica voces
 * espanolas, por eso este proyecto se queda en v1.0.
 */
data class KokoroSpanishVoice(
    val name: String,
    val speakerId: Int,
    val gender: String,
)

object KokoroSpanishVoices {

    const val PACKAGE_ID = "kokoro-int8-multi-lang-v1_0"
    const val PACKAGE_NAME = "Kokoro 82M - multicidioma (int8)"

    val ALL: List<KokoroSpanishVoice> = listOf(
        KokoroSpanishVoice("ef_dora", 28, "F"),
        KokoroSpanishVoice("em_alex", 29, "M"),
        KokoroSpanishVoice("em_santa", 53, "M"),
    )

    val DEFAULT: KokoroSpanishVoice = ALL.first()

    /** Identificador persistido en Room y en el libro: paquete:sid. */
    fun idFor(packageId: String, speakerId: Int): String = packageId + ":" + speakerId

    /** Parte del paquete y hablante de un id persistido, o null si no es conocido. */
    fun parse(id: String): Pair<String, Int>? {
        val separator = id.indexOf(':')
        if (separator <= 0 || separator == id.lastIndex) return null
        val packageId = id.substring(0, separator)
        if (packageId.trim() != packageId || packageId.contains('/')) return null
        val speakerId = id.substring(separator + 1).toIntOrNull() ?: return null
        if (ALL.none { it.speakerId == speakerId }) return null
        return packageId to speakerId
    }

    fun bySpeakerId(speakerId: Int): KokoroSpanishVoice? =
        ALL.firstOrNull { it.speakerId == speakerId }
}
