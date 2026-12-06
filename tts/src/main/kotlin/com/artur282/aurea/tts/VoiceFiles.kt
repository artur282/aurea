package com.artur282.aurea.tts

import java.io.File

/**
 * Busca un paquete TTS (Kokoro 82M o VITS/Piper) en un directorio de voces.
 *
 * Layouts aceptados (los que producen la importacion SAF, el adb push de
 * desarrollo y el desarchivador del catalogo):
 *
 *   Kokoro: <raiz>/<paquete>/model.int8.onnx + voices.bin + tokens.txt + espeak-ng-data/
 *   VITS:   <raiz>/<paquete>/model.onnx + tokens.txt + espeak-ng-data/
 *
 * voices.bin es el marcador de Kokoro: un paquete con modelo, tokens.txt y
 * espeak-ng-data/ pero sin voices.bin se trata como VITS/Piper. findIn
 * recorre solo los subdirectorios directos, ignora las entradas ocultas y
 * devuelve el paquete valido modificado mas recientemente; con fechas
 * identicas desempata el nombre. Es JVM puro (sin android.*).
 */
object VoiceFiles {

    private const val MODEL_EXTENSION = ".onnx"
    private const val VOICES_FILE_NAME = "voices.bin"
    private const val TOKENS_FILE_NAME = "tokens.txt"
    private const val ESPEAK_DIR_NAME = "espeak-ng-data"

    /** Familia del paquete de voiceDir, o null si le falta alguna pieza. */
    fun detectKind(voiceDir: File): TtsKind? {
        if (modelIn(voiceDir) == null) return null
        if (!File(voiceDir, TOKENS_FILE_NAME).isFile) return null
        if (!File(voiceDir, ESPEAK_DIR_NAME).isDirectory) return null
        val hasStyles = File(voiceDir, VOICES_FILE_NAME).isFile
        return if (hasStyles) TtsKind.KOKORO else TtsKind.VITS
    }

    /** Configuracion del paquete valido mas reciente, o null si no hay ninguno. */
    fun findIn(root: File): TtsConfig? {
        val voiceDirectories = root.listFiles { file ->
            file.isDirectory && !file.isHiddenEntry()
        } ?: return null
        return voiceDirectories
            .sortedWith(compareByDescending<File> { it.lastModified() }.thenBy { it.name })
            .firstNotNullOfOrNull { resolveIn(it) }
    }

    /**
     * Configuracion del paquete de voiceDir con su hablante por defecto:
     * Kokoro usa el hablante por defecto del paquete y VITS/Piper el 0.
     */
    fun resolveIn(voiceDir: File): TtsConfig? = when (detectKind(voiceDir)) {
        TtsKind.KOKORO -> configIn(voiceDir)
        TtsKind.VITS -> vitsConfigIn(voiceDir)
        null -> null
    }

    /**
     * Configuracion del paquete de voiceDir con el hablante speakerId, o null
     * si el layout no cuadra con ese hablante: Kokoro solo acepta sus 3
     * hablantes espanoles conocidos y VITS/Piper solo el unico hablante 0.
     */
    fun resolveIn(voiceDir: File, speakerId: Int): TtsConfig? = when (detectKind(voiceDir)) {
        TtsKind.KOKORO ->
            if (KokoroSpanishVoices.bySpeakerId(speakerId) == null) null
            else configIn(voiceDir, speakerId)
        TtsKind.VITS ->
            if (speakerId == TtsConfig.VITS_SPEAKER_ID) vitsConfigIn(voiceDir) else null
        null -> null
    }

    /**
     * Configuracion de un paquete Kokoro con el hablante speakerId, o null si
     * le falta alguna de sus 4 piezas o el hablante no es valido. Para VITS
     * usar [resolveIn]: un paquete sin voices.bin no es Kokoro.
     */
    fun configIn(
        voiceDir: File,
        speakerId: Int = KokoroSpanishVoices.DEFAULT.speakerId,
    ): TtsConfig? {
        val model = modelIn(voiceDir) ?: return null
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

    private fun vitsConfigIn(voiceDir: File): TtsConfig? {
        val model = modelIn(voiceDir) ?: return null
        val tokens = File(voiceDir, TOKENS_FILE_NAME).takeIf { it.isFile } ?: return null
        val espeak = File(voiceDir, ESPEAK_DIR_NAME).takeIf { it.isDirectory } ?: return null
        return runCatching {
            TtsConfig(
                modelPath = model,
                voicesPath = null,
                tokensPath = tokens,
                espeakDataDir = espeak,
                speakerId = TtsConfig.VITS_SPEAKER_ID,
                kind = TtsKind.VITS,
            )
        }.getOrNull()
    }

    private fun modelIn(voiceDir: File): File? = voiceDir.listFiles { file ->
        file.isFile && !file.isHiddenEntry() &&
            file.name.endsWith(MODEL_EXTENSION, ignoreCase = true)
    }?.minByOrNull { it.name }

    private fun File.isHiddenEntry(): Boolean = name.startsWith(".")
}
