package com.artur282.audilibros.tts

import android.app.UiAutomation
import android.content.Context
import android.util.Log
import androidx.test.platform.app.InstrumentationRegistry
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.IOException

/** Carpeta y piezas de la voz de pruebas (`es_ES-davefx-medium`, VITS/Piper). */
internal const val VOICES_DIR = "voices"
internal const val VOICE_NAME = "es_ES-davefx-medium"
internal const val TARBALL_VOICE_NAME = "vits-piper-es_ES-davefx-medium"
internal const val MODEL_NAME = "es_ES-davefx-medium.onnx"
internal const val TOKENS_NAME = "tokens.txt"
internal const val ESPEAK_DIR = "espeak-ng-data"

/**
 * Resuelve la carpeta de la voz real para los tests instrumentados.
 *
 * Orden de búsqueda: `filesDir/voices/...`, la primera `getExternalMediaDirs()`,
 * y por último `/data/local/tmp/voce/` copiándola a `filesDir` con
 * [UiAutomation] (un `adb push` a almacenamiento interno queda con dueño `shell`
 * y la app recibe `EACCES`).
 *
 * Vive fuera de los tests para que [TtsEngineTest] y [SpeechPipelineTest] usen
 * exactamente la misma provisión.
 */
internal class VoiceProvisioning {

    private val context: Context = InstrumentationRegistry.getInstrumentation().targetContext
    private val uiAutomation: UiAutomation =
        InstrumentationRegistry.getInstrumentation().uiAutomation

    /** Carpeta con las 3 piezas legibles, o `null` si no hay voz provisionada. */
    fun resolve(): File? {
        voiceDirCandidates().firstOrNull { canReadVoice(it) }?.let { return it }
        copyTempVoiceToFilesDir()?.let { return it }
        return null
    }

    /** Resuelve la voz o salta el test con las instrucciones exactas de push. */
    fun resolveOrSkip(): File = resolve() ?: skipForMissingVoice()

    private fun voiceDirCandidates(): List<File> = buildList {
        add(File(context.filesDir, "$VOICES_DIR/$VOICE_NAME"))
        add(File(context.filesDir, "$VOICES_DIR/$TARBALL_VOICE_NAME"))
        context.getExternalMediaDirs().firstOrNull()?.let { mediaDir ->
            add(File(mediaDir, "$VOICES_DIR/$VOICE_NAME"))
            add(File(mediaDir, "$VOICES_DIR/$TARBALL_VOICE_NAME"))
        }
    }

    private fun hasVoicePieces(dir: File): Boolean =
        File(dir, MODEL_NAME).isFile &&
            File(dir, TOKENS_NAME).isFile &&
            File(dir, ESPEAK_DIR).isDirectory

    private fun canReadVoice(dir: File): Boolean {
        if (!hasVoicePieces(dir)) return false
        return try {
            File(dir, TOKENS_NAME).inputStream().use { it.read() }
            File(dir, MODEL_NAME).inputStream().use { it.read() }
            true
        } catch (error: IOException) {
            Log.w(TAG, "Voz ilegible en ${dir.absolutePath}: ${error.message}")
            false
        } catch (error: SecurityException) {
            Log.w(TAG, "Voz sin permiso en ${dir.absolutePath}: ${error.message}")
            false
        }
    }

    /** Copia `/data/local/tmp/voce/...` a `filesDir` pieza a pieza vía shell. */
    private fun copyTempVoiceToFilesDir(): File? {
        val sourceDir = TEMP_VOICE_DIRS.firstOrNull { hasShellVoicePieces(it) } ?: return null
        val paths = shellText("find '$sourceDir' -type f")
            .lineSequence()
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .toList()
        if (paths.isEmpty()) return null
        Log.i(TAG, "Copiando ${paths.size} ficheros de $sourceDir a filesDir…")
        val destDir = File(context.filesDir, "$VOICES_DIR/$VOICE_NAME")
        paths.forEach { sourcePath ->
            val relative = sourcePath.removePrefix("$sourceDir/")
            val destFile = File(destDir, relative)
            destFile.parentFile?.mkdirs()
            copyShellFileTo(sourcePath, destFile)
        }
        return destDir.takeIf { canReadVoice(it) }
    }

    private fun hasShellVoicePieces(dir: String): Boolean {
        val command = "if [ -f '$dir/$MODEL_NAME' ] && [ -f '$dir/$TOKENS_NAME' ] && " +
            "[ -d '$dir/$ESPEAK_DIR' ]; then echo ok; fi"
        return shellText(command).contains("ok")
    }

    private fun copyShellFileTo(sourcePath: String, destFile: File) {
        val pipes = uiAutomation.executeShellCommandRw(SHELL)
        pipes[1].use { stdin ->
            FileOutputStream(stdin.fileDescriptor).use {
                it.write("cat '$sourcePath'\n".toByteArray())
            }
        }
        pipes[0].use { stdout ->
            FileInputStream(stdout.fileDescriptor).use { input ->
                destFile.outputStream().use { output -> input.copyTo(output) }
            }
        }
    }

    private fun shellText(command: String): String {
        val pipes = uiAutomation.executeShellCommandRw(SHELL)
        pipes[1].use { stdin ->
            FileOutputStream(stdin.fileDescriptor).use {
                it.write(command.toByteArray())
            }
        }
        return pipes[0].use { stdout ->
            FileInputStream(stdout.fileDescriptor).use { it.readBytes() }
        }.toString(Charsets.UTF_8)
    }

    private fun skipForMissingVoice(): Nothing {
        val mediaVoices = "/sdcard/Android/media/${context.packageName}/$VOICES_DIR"
        org.junit.Assume.assumeTrue(
            "No hay voz legible con las 3 piezas en filesDir/$VOICES_DIR/$VOICE_NAME " +
                "ni en getExternalMediaDirs(). Provisiona desde el PC:\n" +
                "  descomprime la voz en una carpeta local (p. ej. vits-piper-es_ES-davefx-medium/)\n" +
                "  export MSYS_NO_PATHCONV=1\n" +
                "  adb shell mkdir -p $mediaVoices\n" +
                "  adb push vits-piper-es_ES-davefx-medium $mediaVoices/\n" +
                "(alternativa si hay EACCES: adb push vits-piper-es_ES-davefx-medium " +
                "/data/local/tmp/voce/ y el test la copia con UiAutomation)",
            false,
        )
        throw AssertionError("assumeTrue no lanzó")
    }

    private companion object {
        const val TAG = "VoiceProvisioning"
        const val SHELL = "sh"

        val TEMP_VOICE_DIRS = listOf(
            "/data/local/tmp/voce/$VOICE_NAME",
            "/data/local/tmp/voce/$TARBALL_VOICE_NAME",
            "/data/local/tmp/voce",
        )
    }
}
