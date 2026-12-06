package com.artur282.aurea.tts

import java.io.File

/**
 * Busca un paquete VITS/Piper en un directorio de voces.
 *
 * Layout aceptado (el que producen la importacion SAF, el adb push de
 * desarrollo y el desarchivador del catalogo):
 *
 *   <raiz>/<paquete>/model.onnx + tokens.txt + espeak-ng-data/
 *
 * **Paquetes Kokoro obsoletos:** `voices.bin` es el marcador del paquete
 * Kokoro 82M, que ya no se soporta. Un directorio con esa pieza se rechaza
 * aunque tenga modelo, tokens y espeak-ng-data: tratarlo como Piper crearia un
 * motor VITS con pesos de Kokoro, que falla al sintetizar con un error ajeno al
 * usuario. El usuario puede borrar la carpeta desde la pantalla de Voces.
 *
 * findIn recorre solo los subdirectorios directos, ignora las entradas ocultas
 * y devuelve el paquete valido modificado mas recientemente; con fechas
 * identicas desempata el nombre. Es JVM puro (sin android.*).
 */
object VoiceFiles {

    private const val MODEL_EXTENSION = ".onnx"
    private const val TOKENS_FILE_NAME = "tokens.txt"
    private const val ESPEAK_DIR_NAME = "espeak-ng-data"

    /** Marcador del layout Kokoro 82M, que ya no se soporta. */
    private const val KOKORO_MARKER = "voices.bin"

    /** Configuracion del paquete valido mas reciente, o null si no hay ninguno. */
    fun findIn(root: File): TtsConfig? {
        val voiceDirectories = root.listFiles { file ->
            file.isDirectory && !file.isHiddenEntry()
        } ?: return null
        return voiceDirectories
            .sortedWith(compareByDescending<File> { it.lastModified() }.thenBy { it.name })
            .firstNotNullOfOrNull { resolveIn(it) }
    }

    /** Configuracion del paquete de voiceDir, o null si el layout no cuadra. */
    fun resolveIn(voiceDir: File): TtsConfig? =
        resolveIn(voiceDir, TtsConfig.VITS_SPEAKER_ID)

    /**
     * Configuracion del paquete de voiceDir con el hablante speakerId, o null
     * si el layout no cuadra con ese hablante (VITS/Piper solo admite el 0) o
     * si el directorio trae el marcador de un paquete Kokoro obsoleto.
     */
    fun resolveIn(voiceDir: File, speakerId: Int): TtsConfig? {
        if (speakerId != TtsConfig.VITS_SPEAKER_ID) return null
        if (File(voiceDir, KOKORO_MARKER).isFile) return null
        val model = modelIn(voiceDir) ?: return null
        val tokens = File(voiceDir, TOKENS_FILE_NAME).takeIf { it.isFile } ?: return null
        val espeak = File(voiceDir, ESPEAK_DIR_NAME).takeIf { it.isDirectory } ?: return null
        return runCatching {
            TtsConfig(
                modelPath = model,
                tokensPath = tokens,
                espeakDataDir = espeak,
                speakerId = speakerId,
            )
        }.getOrNull()
    }

    private fun modelIn(voiceDir: File): File? = voiceDir.listFiles { file ->
        file.isFile && !file.isHiddenEntry() &&
            file.name.endsWith(MODEL_EXTENSION, ignoreCase = true)
    }?.minByOrNull { it.name }

    private fun File.isHiddenEntry(): Boolean = name.startsWith(".")
}
