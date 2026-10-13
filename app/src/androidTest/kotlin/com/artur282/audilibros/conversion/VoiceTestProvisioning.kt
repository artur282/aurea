package com.artur282.audilibros.conversion

import android.app.UiAutomation
import android.content.Context
import androidx.test.platform.app.InstrumentationRegistry
import com.artur282.audilibros.voz.VoiceResolver
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream

/**
 * Provisión de la voz real para los tests instrumentados cuando no está en las
 * raíces de la app.
 *
 * `connectedDebugAndroidTest` desinstala la app al terminar, y con ella su
 * `Android/media/<paquete>/voices`; la copia de `/data/local/tmp/voce/` que hace
 * este helper (vía `UiAutomation`, porque `adb push` a almacenamiento interno
 * deja los ficheros con dueño `shell`) deja la voz en `filesDir/voices`, legible
 * por la app sin permisos.
 *
 * Es el mismo procedimiento que usan los tests de `:tts`; vive aquí porque los
 * `androidTest` de un módulo no son visibles desde otro.
 */
internal class VoiceTestProvisioning(private val context: Context) {

    private val uiAutomation: UiAutomation =
        InstrumentationRegistry.getInstrumentation().uiAutomation

    /** Copia la voz de `/data/local/tmp/voce` si hace falta; `true` si queda resoluble. */
    fun ensure(): Boolean {
        if (VoiceResolver.resolve(context) != null) return true
        return copyFromShell()
    }

    private fun copyFromShell(): Boolean {
        val sourceDir = SHELL_VOICE_DIRS.firstOrNull { hasPieces(it) } ?: return false
        val paths = shellText("find '$sourceDir' -type f")
            .lineSequence()
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .toList()
        if (paths.isEmpty()) return false
        val destDir = File(context.filesDir, "${VoiceResolver.VOICES_DIR}/$VOICE_NAME")
        paths.forEach { sourcePath ->
            val relative = sourcePath.removePrefix("$sourceDir/")
            val destFile = File(destDir, relative)
            destFile.parentFile?.mkdirs()
            copyShellFileTo(sourcePath, destFile)
        }
        return VoiceResolver.resolve(context) != null
    }

    private fun hasPieces(dir: String): Boolean {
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

    private companion object {
        const val SHELL = "sh"
        const val VOICE_NAME = "es_ES-davefx-medium"
        const val TARBALL_VOICE_NAME = "vits-piper-es_ES-davefx-medium"
        const val MODEL_NAME = "es_ES-davefx-medium.onnx"
        const val TOKENS_NAME = "tokens.txt"
        const val ESPEAK_DIR = "espeak-ng-data"

        val SHELL_VOICE_DIRS = listOf(
            "/data/local/tmp/voce/$VOICE_NAME",
            "/data/local/tmp/voce/$TARBALL_VOICE_NAME",
            "/data/local/tmp/voce",
        )
    }
}
