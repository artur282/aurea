package com.artur282.aurea.tts

import java.io.File

/**
 * Rutas y parametros de un paquete VITS/Piper instalado.
 *
 * **VITS/Piper:** modelo .onnx, tokens.txt y espeak-ng-data/ dentro de la
 * carpeta de la voz. Los modelos Piper espanoles del release son monohablantes:
 * [speakerId] debe ser [VITS_SPEAKER_ID] (0) y el ruido del sampler se ajusta
 * con [noiseScale] y [noiseScaleW].
 *
 * Es JVM puro (sin android.*) para poder testearlo en el PC.
 */
data class TtsConfig(
    val modelPath: File,
    val tokensPath: File,
    val espeakDataDir: File,
    val speakerId: Int = VITS_SPEAKER_ID,
    val numThreads: Int = 2,
    val lengthScale: Float = 1.0f,
    val noiseScale: Float = VITS_NOISE_SCALE,
    val noiseScaleW: Float = VITS_NOISE_SCALE_W,
) {
    init {
        validate()
    }

    /** Lanza si falta alguna pieza o si el hablante no es el unico valido. */
    fun validate() {
        val missingPieces = buildList {
            if (!modelPath.isFile) add("el modelo ONNX en ${modelPath.absolutePath}")
            if (!tokensPath.isFile) add("tokens.txt en ${tokensPath.absolutePath}")
            if (!espeakDataDir.isDirectory) {
                add("espeak-ng-data/ en ${espeakDataDir.absolutePath}")
            }
        }
        if (missingPieces.isNotEmpty()) {
            throw IllegalStateException(
                "Voz TTS incompleta: falta ${missingPieces.joinToString("; ")}. " +
                    "El paquete VITS/Piper necesita el modelo .onnx, tokens.txt y " +
                    "espeak-ng-data/; sin ellos sherpa-onnx falla con " +
                    "'Failed to create offline tts'.",
            )
        }
        require(speakerId == VITS_SPEAKER_ID) {
            "El paquete VITS/Piper es de un solo hablante: " +
                "speakerId debe ser $VITS_SPEAKER_ID, era $speakerId"
        }
    }

    companion object {
        /** Hablante unico de un paquete VITS/Piper: son modelos monohablante. */
        const val VITS_SPEAKER_ID = 0

        /** Ruido por defecto del sampler de VITS; el mismo que usa sherpa-onnx. */
        const val VITS_NOISE_SCALE = 0.667f
        const val VITS_NOISE_SCALE_W = 0.8f
    }
}
