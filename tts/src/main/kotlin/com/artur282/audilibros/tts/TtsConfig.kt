package com.artur282.audilibros.tts

import java.io.File

/**
 * Rutas y parámetros de la voz española `es_ES-davefx-medium` (VITS/Piper).
 *
 * Una voz válida son **3 piezas** dentro de la carpeta de la voz:
 *  - el modelo `es_ES-davefx-medium.onnx`,
 *  - el vocabulario `tokens.txt`,
 *  - el directorio `espeak-ng-data/` con las reglas fonéticas de espeak-ng.
 *
 * Si falta cualquiera de ellas, sherpa-onnx aborta con el críptico
 * "Failed to create offline tts"; [validate] lo detecta antes y dice qué
 * pieza falta y en qué ruta absoluta se la esperaba.
 *
 * Es JVM puro (sin `android.*`) para poder testearlo en el PC.
 */
data class TtsConfig(
    val modelPath: File,
    val tokensPath: File,
    val espeakDataDir: File,
    val numThreads: Int = 2,
) {
    init {
        validate()
    }

    /** Lanza [IllegalStateException] si falta alguna de las 3 piezas. */
    fun validate() {
        val missingPieces = buildList {
            if (!modelPath.isFile) {
                add("el modelo ONNX en ${modelPath.absolutePath}")
            }
            if (!tokensPath.isFile) {
                add("tokens.txt en ${tokensPath.absolutePath}")
            }
            if (!espeakDataDir.isDirectory) {
                add("espeak-ng-data/ en ${espeakDataDir.absolutePath}")
            }
        }
        if (missingPieces.isNotEmpty()) {
            throw IllegalStateException(
                "Voz TTS incompleta: falta ${missingPieces.joinToString("; ")}. " +
                    "La voz necesita 3 piezas (modelo .onnx, tokens.txt y " +
                    "espeak-ng-data/); sin ellas sherpa-onnx falla con " +
                    "'Failed to create offline tts'.",
            )
        }
    }
}
