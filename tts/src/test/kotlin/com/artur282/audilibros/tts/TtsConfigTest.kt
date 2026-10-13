package com.artur282.audilibros.tts

import java.io.File
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue
import org.junit.Rule
import org.junit.rules.TemporaryFolder

/**
 * Tests JVM de [TtsConfig]: la validación de las 3 piezas de la voz falla con
 * un mensaje que dice qué falta y dónde, en vez de dejar que sherpa-onnx
 * reviente más tarde con el críptico "Failed to create offline tts".
 */
class TtsConfigTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun `falla si falta el modelo onnx y lo nombra con su ruta`() {
        val voiceDir = createVoicePieces(model = false)

        val error = assertFailsWith<IllegalStateException> { configIn(voiceDir) }

        val modelPath = File(voiceDir, MODEL_NAME).absolutePath
        assertContains(error.message.orEmpty(), "modelo")
        assertContains(error.message.orEmpty(), modelPath)
    }

    @Test
    fun `falla si faltan los tokens y los nombra con su ruta`() {
        val voiceDir = createVoicePieces(tokens = false)

        val error = assertFailsWith<IllegalStateException> { configIn(voiceDir) }

        val tokensPath = File(voiceDir, TOKENS_NAME).absolutePath
        assertContains(error.message.orEmpty(), "tokens.txt")
        assertContains(error.message.orEmpty(), tokensPath)
    }

    @Test
    fun `falla si falta el directorio espeak-ng-data y lo nombra con su ruta`() {
        val voiceDir = createVoicePieces(espeak = false)

        val error = assertFailsWith<IllegalStateException> { configIn(voiceDir) }

        val espeakPath = File(voiceDir, ESPEAK_DIR).absolutePath
        assertContains(error.message.orEmpty(), "espeak-ng-data")
        assertContains(error.message.orEmpty(), espeakPath)
    }

    @Test
    fun `acepta la voz cuando estan las tres piezas`() {
        val voiceDir = createVoicePieces()

        val config = configIn(voiceDir)

        assertTrue(config.modelPath.isFile)
        assertTrue(config.tokensPath.isFile)
        assertTrue(config.espeakDataDir.isDirectory)
    }

    private fun configIn(voiceDir: File) = TtsConfig(
        modelPath = File(voiceDir, MODEL_NAME),
        tokensPath = File(voiceDir, TOKENS_NAME),
        espeakDataDir = File(voiceDir, ESPEAK_DIR),
    )

    private fun createVoicePieces(
        model: Boolean = true,
        tokens: Boolean = true,
        espeak: Boolean = true,
    ): File {
        val voiceDir = tempFolder.newFolder("voz")
        if (model) File(voiceDir, MODEL_NAME).writeText("modelo")
        if (tokens) File(voiceDir, TOKENS_NAME).writeText("a 1\nb 2\n")
        if (espeak) File(voiceDir, ESPEAK_DIR).mkdirs()
        return voiceDir
    }

    private companion object {
        const val MODEL_NAME = "es_ES-davefx-medium.onnx"
        const val TOKENS_NAME = "tokens.txt"
        const val ESPEAK_DIR = "espeak-ng-data"
    }
}
