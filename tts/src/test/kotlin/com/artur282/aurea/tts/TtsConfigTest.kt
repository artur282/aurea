package com.artur282.aurea.tts

import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertContains
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue
import org.junit.Rule
import org.junit.rules.TemporaryFolder

/** validación de las piezas y del hablante del paquete VITS/Piper. */
class TtsConfigTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun `falla si falta el modelo onnx y lo nombra con su ruta`() {
        val voiceDir = createVoicePieces(model = false)

        val error = assertFailsWith<IllegalStateException> { configIn(voiceDir) }

        assertContains(error.message.orEmpty(), "modelo")
        assertContains(error.message.orEmpty(), File(voiceDir, MODEL_NAME).absolutePath)
    }

    @Test
    fun `falla si faltan los tokens y los nombra con su ruta`() {
        val voiceDir = createVoicePieces(tokens = false)

        val error = assertFailsWith<IllegalStateException> { configIn(voiceDir) }

        assertContains(error.message.orEmpty(), "tokens.txt")
        assertContains(error.message.orEmpty(), File(voiceDir, TOKENS_NAME).absolutePath)
    }

    @Test
    fun `falla si falta espeak-ng-data y lo nombra con su ruta`() {
        val voiceDir = createVoicePieces(espeak = false)

        val error = assertFailsWith<IllegalStateException> { configIn(voiceDir) }

        assertContains(error.message.orEmpty(), "espeak-ng-data")
        assertContains(error.message.orEmpty(), File(voiceDir, ESPEAK_DIR).absolutePath)
    }

    @Test
    fun `el mensaje de piezas incompletas nombra al motor VITS`() {
        val voiceDir = createVoicePieces(tokens = false)

        val error = assertFailsWith<IllegalStateException> { configIn(voiceDir) }

        assertContains(error.message.orEmpty(), "VITS/Piper")
    }

    @Test
    fun `acepta el paquete completo y conserva el hablante cero y el ruido`() {
        val voiceDir = createVoicePieces()

        val config = configIn(voiceDir)

        assertTrue(config.modelPath.isFile)
        assertTrue(config.tokensPath.isFile)
        assertTrue(config.espeakDataDir.isDirectory)
        assertEquals(TtsConfig.VITS_SPEAKER_ID, config.speakerId)
        assertEquals(TtsConfig.VITS_NOISE_SCALE, config.noiseScale)
        assertEquals(TtsConfig.VITS_NOISE_SCALE_W, config.noiseScaleW)
    }

    @Test
    fun `rechaza un indice de hablante distinto de cero`() {
        val voiceDir = createVoicePieces()

        assertFailsWith<IllegalArgumentException> { configIn(voiceDir, speakerId = 1) }
    }

    @Test
    fun `rechaza un indice de hablante negativo`() {
        val voiceDir = createVoicePieces()

        assertFailsWith<IllegalArgumentException> { configIn(voiceDir, speakerId = -1) }
    }

    @Test
    fun `el paquete no necesita voices bin porque ya no hay layout Kokoro`() {
        val voiceDir = createVoicePieces()

        val config = configIn(voiceDir)

        assertEquals(File(voiceDir, MODEL_NAME), config.modelPath)
    }

    private fun configIn(
        voiceDir: File,
        speakerId: Int = TtsConfig.VITS_SPEAKER_ID,
    ) = TtsConfig(
        modelPath = File(voiceDir, MODEL_NAME),
        tokensPath = File(voiceDir, TOKENS_NAME),
        espeakDataDir = File(voiceDir, ESPEAK_DIR),
        speakerId = speakerId,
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
        const val MODEL_NAME = "model.onnx"
        const val TOKENS_NAME = "tokens.txt"
        const val ESPEAK_DIR = "espeak-ng-data"
    }
}
