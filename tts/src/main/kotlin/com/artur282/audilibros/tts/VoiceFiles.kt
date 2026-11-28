package com.artur282.audilibros.tts

import java.io.File

/**
 * Busca un paquete Kokoro 82M en un directorio de voces.
 *
 * Layout esperado (el que producen la importacion SAF, el adb push de
 * desarrollo y el desarchivador del catalogo):
 *
 *   <raiz>/<paquete>/model.int8.onnx
 *   <raiz>/<paquete>/voices.bin
 *   <raiz>/<paquete>/tokens.txt
 *   <raiz>/<paquete>/espeak-ng-data/
 *
 * findIn recorre solo los subdirectorios directos, ignora las entradas
 * ocultas y devuelve el paquete valido modificado mas recientemente; con
 * fechas identicas desempata el nombre. Es JVM puro (sin android.*).
 */
object VoiceFiles {

    private const val MODEL_EXTENSION = ".onnx"
    private const val VOICES_FILE_NAME = "voices.bin"
    private const val TOKENS_FILE_NAME = "tokens.txt"
    private const val ESPEAK_DIR_NAME = "espeak-ng-data"

    /** Configuracion del paquete valido mas reciente, o null si no hay ninguno. */
    fun findIn(root: File): TtsConfig? {
        val voiceDirectories = root.listFiles { file ->
            file.isDirectory && !file.isHiddenEntry()
        } ?: return null
        return voiceDirectories
            .sortedWith(compareByDescending<File> { it.lastModified() }.thenBy { it.name })
            .firstNotNullOfOrNull { configIn(it) }
    }

    /**
     * Configuracion de voiceDir con el hablante speakerId, o null si le falta
     * alguna pieza o el hablante no es valido. Validacion canonica compartida
     * por findIn, la importacion SAF y el catalogo de voces.
     */
    fun configIn(
        voiceDir: File,
        speakerId: Int = KokoroSpanishVoices.DEFAULT.speakerId,
    ): TtsConfig? {
        val model = voiceDir.listFiles { file ->
            file.isFile && !file.isHiddenEntry() &&
                file.name.endsWith(MODEL_EXTENSION, ignoreCase = true)
        }?.minByOrNull { it.name } ?: return null
        val voices = File(voiceDir, VOICES_FILE_NAME).takeIf { it.isFile } ?: return null
        val tokens = File(voiceDir, TOKENS_FILE_NAME).takeIf { it.isFile } ?: return null
        val espeak = File(voiceDir, ESPEAK_DIR_NAME).takeIf { it.isDirectory } ?: return null
        return runCatching {
            TtsConfig(
                modelPath = model,
                voicesPath = voices,
                tokensPath = tokens,
                espeakDataDir = espeak,
                speakerId = speakerId,
            )
        }.getOrNull()
    }

    private fun File.isHiddenEntry(): Boolean = name.startsWith(".")
}
