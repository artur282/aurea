package com.artur282.audilibros.tts

import java.io.File

/**
 * Rutas y parametros del paquete Kokoro 82M instalado.
 *
 * Un paquete valido son 4 piezas dentro de la carpeta de la voz: el modelo
 * model.int8.onnx, los estilos voices.bin, el vocabulario tokens.txt y el
 * directorio espeak-ng-data/. El hablante se elige con speakerId (indice en
 * voices.bin), asi que las 3 voces espanolas comparten el mismo modelo.
 *
 * Para Kokoro >= v1.0 sherpa-onnx necesita lang (o un lexicon); el paquete
 * oficial no trae lexicon espanol, asi que se usa es y el fallback de
 * espeak-ng incluido en el propio paquete.
 *
 * Es JVM puro (sin android.*) para poder testearlo en el PC.
 */
data class TtsConfig(
    val modelPath: File,
    val voicesPath: File,
    val tokensPath: File,
    val espeakDataDir: File,
    val speakerId: Int = KokoroSpanishVoices.DEFAULT.speakerId,
    val lang: String = DEFAULT_LANG,
    val lexicon: String = "",
    val numThreads: Int = 2,
    val lengthScale: Float = 1.0f,
) {
    init {
        validate()
    }

    /** Lanza si falta alguna pieza o si el hablante o idioma no son validos. */
    fun validate() {
        val missingPieces = buildList {
            if (!modelPath.isFile) add("el modelo ONNX en ${modelPath.absolutePath}")
            if (!voicesPath.isFile) add("voices.bin en ${voicesPath.absolutePath}")
            if (!tokensPath.isFile) add("tokens.txt en ${tokensPath.absolutePath}")
            if (!espeakDataDir.isDirectory) {
                add("espeak-ng-data/ en ${espeakDataDir.absolutePath}")
            }
        }
        if (missingPieces.isNotEmpty()) {
            throw IllegalStateException(
                "Voz TTS incompleta: falta ${missingPieces.joinToString("; ")}. " +
                    "El paquete Kokoro necesita 4 piezas (modelo .onnx, voices.bin, " +
                    "tokens.txt y espeak-ng-data/); sin ellas sherpa-onnx falla con " +
                    "'Failed to create offline tts'.",
            )
        }
        require(speakerId >= 0) { "El hablante de Kokoro no puede ser negativo: $speakerId" }
        require(lang.isNotBlank()) { "El idioma de Kokoro no puede estar vacio" }
    }

    companion object {
        const val DEFAULT_LANG = "es"
    }
}
