package com.artur282.audilibros.tts

import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertContains
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue
import org.junit.Rule
import org.junit.rules.TemporaryFolder

/** validación de las 4 piezas del paquete Kokoro y del hablante elegido. */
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
    fun `falla si faltan los voices y los nombra con su ruta`() {
        val voiceDir = createVoicePieces(voices = false)

        val error = assertFailsWith<IllegalStateException> { configIn(voiceDir) }

        assertContains(error.message.orEmpty(), "voices.bin")
        assertContains(error.message.orEmpty(), File(voiceDir, VOICES_NAME).absolutePath)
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
    fun `acepta el paquete completo y conserva hablante e idioma`() {
        val voiceDir = createVoicePieces()

        val config = configIn(voiceDir, speakerId = 29)

        assertTrue(config.modelPath.isFile)
        assertTrue(config.voicesPath.isFile)
        assertTrue(config.tokensPath.isFile)
        assertTrue(config.espeakDataDir.isDirectory)
        assertEquals(29, config.speakerId)
        assertEquals("es", config.lang)
    }

    @Test
    fun `rechaza un indice de hablante negativo`() {
        val voiceDir = createVoicePieces()

        assertFailsWith<IllegalArgumentException> { configIn(voiceDir, speakerId = -1) }
    }

    private fun configIn(voiceDir: File, speakerId: Int = 28) = TtsConfig(
        modelPath = File(voiceDir, MODEL_NAME),
        voicesPath = File(voiceDir, VOICES_NAME),
        tokensPath = File(voiceDir, TOKENS_NAME),
        espeakDataDir = File(voiceDir, ESPEAK_DIR),
        speakerId = speakerId,
    )

    private fun createVoicePieces(
        model: Boolean = true,
        voices: Boolean = true,
        tokens: Boolean = true,
        espeak: Boolean = true,
    ): File {
        val voiceDir = tempFolder.newFolder("voz")
        if (model) File(voiceDir, MODEL_NAME).writeText("modelo")
        if (voices) File(voiceDir, VOICES_NAME).writeBytes(byteArrayOf(1, 2, 3))
        if (tokens) File(voiceDir, TOKENS_NAME).writeText("a 1\nb 2\n")
        if (espeak) File(voiceDir, ESPEAK_DIR).mkdirs()
        return voiceDir
    }

    private companion object {
        const val MODEL_NAME = "model.int8.onnx"
        const val VOICES_NAME = "voices.bin"
        const val TOKENS_NAME = "tokens.txt"
        const val ESPEAK_DIR = "espeak-ng-data"
    }
}
