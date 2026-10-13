package com.artur282.audilibros.tts

import java.io.File

/**
 * Busca una voz VITS/Piper en un directorio de voces.
 *
 * Layout esperado (el que produce tanto la importación SAF como el `adb push`
 * de desarrollo):
 * ```
 * <raiz>/<nombre-de-la-voz>/es_ES-davefx-medium.onnx
 * <raiz>/<nombre-de-la-voz>/tokens.txt
 * <raiz>/<nombre-de-la-voz>/espeak-ng-data/
 * ```
 *
 * [findIn] recorre **sólo los subdirectorios directos** de la raíz, ignora las
 * entradas ocultas (`.import` y demás dotfiles) y devuelve la voz válida
 * modificada más recientemente: así una importación recién hecha gana a una
 * voz antigua aunque su nombre sea alfabéticamente anterior. Con fechas
 * idénticas desempata el nombre, para que la resolución sea determinista.
 *
 * Es JVM puro (sin `android.*`): por eso sus tests corren en el PC.
 */
object VoiceFiles {

    private const val MODEL_EXTENSION = ".onnx"
    private const val TOKENS_FILE_NAME = "tokens.txt"
    private const val ESPEAK_DIR_NAME = "espeak-ng-data"

    /**
     * Devuelve la configuración de la voz válida más reciente dentro de [root],
     * o `null` si [root] no existe, no es un directorio o ningún subdirectorio
     * contiene las 3 piezas.
     */
    fun findIn(root: File): TtsConfig? {
        val voiceDirectories = root.listFiles { file ->
            file.isDirectory && !file.isHiddenEntry()
        } ?: return null
        return voiceDirectories
            .sortedWith(compareByDescending<File> { it.lastModified() }.thenBy { it.name })
            .firstNotNullOfOrNull { configIn(it) }
    }

    /**
     * Configuración de [voiceDir] si contiene las 3 piezas, o `null` si le
     * falta alguna. Es la validación canónica que comparten [findIn], la
     * importación SAF y el catálogo de voces.
     */
    fun configIn(voiceDir: File): TtsConfig? {
        val model = voiceDir.listFiles { file ->
            file.isFile && !file.isHiddenEntry() &&
                file.name.endsWith(MODEL_EXTENSION, ignoreCase = true)
        }?.minByOrNull { it.name } ?: return null
        val tokens = File(voiceDir, TOKENS_FILE_NAME).takeIf { it.isFile } ?: return null
        val espeak = File(voiceDir, ESPEAK_DIR_NAME).takeIf { it.isDirectory } ?: return null
        return TtsConfig(modelPath = model, tokensPath = tokens, espeakDataDir = espeak)
    }

    private fun File.isHiddenEntry(): Boolean = name.startsWith(".")
}
