package com.artur282.aurea.tts

import java.io.File

/** Familia del paquete TTS instalado: Kokoro 82M o VITS/Piper. */
enum class TtsKind { KOKORO, VITS }

/**
 * Rutas y parametros de un paquete TTS instalado (Kokoro 82M o VITS/Piper).
 *
 * **KOKORO:** 4 piezas dentro de la carpeta de la voz: el modelo
 * model.int8.onnx, los estilos voices.bin, el vocabulario tokens.txt y el
 * directorio espeak-ng-data/. El hablante se elige con speakerId (indice en
 * voices.bin), asi que las 3 voces espanolas comparten el mismo modelo.
 * Para Kokoro >= v1.0 sherpa-onnx necesita lang (o un lexicon); el paquete
 * oficial no trae lexicon espanol, asi que se usa es y el fallback de
 * espeak-ng incluido en el propio paquete.
 *
 * **VITS/Piper:** modelo .onnx, tokens.txt y espeak-ng-data/ (sin
 * voices.bin). Los modelos Piper espanoles del release son monohablantes:
 * [speakerId] debe ser 0 y [lang] se ignora porque el idioma lo fija
 * espeak-ng-data. [noiseScale] y [noiseScaleW] solo se usan en VITS.
 *
 * Es JVM puro (sin android.*) para poder testearlo en el PC.
 */
data class TtsConfig(
    val modelPath: File,
    val voicesPath: File?,
    val tokensPath: File,
    val espeakDataDir: File,
    val speakerId: Int = KokoroSpanishVoices.DEFAULT.speakerId,
    val lang: String = DEFAULT_LANG,
    val lexicon: String = "",
    val numThreads: Int = 2,
    val lengthScale: Float = 1.0f,
    val kind: TtsKind = TtsKind.KOKORO,
    val noiseScale: Float = VITS_NOISE_SCALE,
    val noiseScaleW: Float = VITS_NOISE_SCALE_W,
) {
    init {
        validate()
    }

    /** Lanza si falta alguna pieza o si el hablante, idioma o kind no cuadran. */
    fun validate() {
        val missingPieces = buildList {
            if (!modelPath.isFile) add("el modelo ONNX en ${modelPath.absolutePath}")
            if (kind == TtsKind.KOKORO && voicesPath?.isFile != true) {
                add("voices.bin en ${voicesPath?.absolutePath ?: "(sin ruta)"}")
            }
            if (!tokensPath.isFile) add("tokens.txt en ${tokensPath.absolutePath}")
            if (!espeakDataDir.isDirectory) {
                add("espeak-ng-data/ en ${espeakDataDir.absolutePath}")
            }
        }
        if (missingPieces.isNotEmpty()) {
            throw IllegalStateException(incompleteMessage(missingPieces))
        }
        when (kind) {
            TtsKind.KOKORO -> {
                require(speakerId >= 0) {
                    "El hablante de Kokoro no puede ser negativo: $speakerId"
                }
                require(lang.isNotBlank()) { "El idioma de Kokoro no puede estar vacio" }
            }
            TtsKind.VITS -> require(speakerId == VITS_SPEAKER_ID) {
                "El paquete VITS/Piper es de un solo hablante: " +
                    "speakerId debe ser $VITS_SPEAKER_ID, era $speakerId"
            }
        }
    }

    private fun incompleteMessage(missingPieces: List<String>): String =
        when (kind) {
            TtsKind.KOKORO ->
                "Voz TTS incompleta: falta ${missingPieces.joinToString("; ")}. " +
                    "El paquete Kokoro necesita 4 piezas (modelo .onnx, voices.bin, " +
                    "tokens.txt y espeak-ng-data/); sin ellas sherpa-onnx falla con " +
                    "'Failed to create offline tts'."
            TtsKind.VITS ->
                "Voz TTS incompleta: falta ${missingPieces.joinToString("; ")}. " +
                    "El paquete VITS/Piper necesita el modelo .onnx, tokens.txt y " +
                    "espeak-ng-data/; sin ellos sherpa-onnx falla con " +
                    "'Failed to create offline tts'."
        }

    companion object {
        const val DEFAULT_LANG = "es"

        /** Hablante unico de un paquete VITS/Piper: son modelos monohablante. */
        const val VITS_SPEAKER_ID = 0

        /** Ruido por defecto del sampler de VITS; el mismo que usa sherpa-onnx. */
        const val VITS_NOISE_SCALE = 0.667f
        const val VITS_NOISE_SCALE_W = 0.8f
    }
}
