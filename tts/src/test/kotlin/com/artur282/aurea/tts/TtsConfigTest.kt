package com.artur282.aurea.tts

import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertContains
import kotlin.test.assertFailsWith
import kotlin.test.assertNull
import kotlin.test.assertTrue
import org.junit.Rule
import org.junit.rules.TemporaryFolder

/** validación de las piezas, del hablante y del kind del paquete TTS. */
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
        assertTrue(config.voicesPath?.isFile == true)
        assertTrue(config.tokensPath.isFile)
        assertTrue(config.espeakDataDir.isDirectory)
        assertEquals(29, config.speakerId)
        assertEquals("es", config.lang)
        assertEquals(TtsKind.KOKORO, config.kind)
    }

    @Test
    fun `rechaza un indice de hablante negativo`() {
        val voiceDir = createVoicePieces()

        assertFailsWith<IllegalArgumentException> { configIn(voiceDir, speakerId = -1) }
    }

    @Test
    fun `un VITS valido no necesita voices bin y usa el hablante cero`() {
        val voiceDir = createVoicePieces(voices = false)

        val config = vitsConfigIn(voiceDir)

        assertEquals(TtsKind.VITS, config.kind)
        assertNull(config.voicesPath)
        assertEquals(TtsConfig.VITS_SPEAKER_ID, config.speakerId)
        assertEquals(TtsConfig.VITS_NOISE_SCALE, config.noiseScale)
        assertEquals(TtsConfig.VITS_NOISE_SCALE_W, config.noiseScaleW)
    }

    @Test
    fun `un VITS falla si falta una pieza comun y la nombra`() {
        val voiceDir = createVoicePieces(voices = false, tokens = false)

        val error = assertFailsWith<IllegalStateException> { vitsConfigIn(voiceDir) }

        assertContains(error.message.orEmpty(), "VITS/Piper")
        assertContains(error.message.orEmpty(), "tokens.txt")
        assertContains(error.message.orEmpty(), File(voiceDir, TOKENS_NAME).absolutePath)
    }

    @Test
    fun `un VITS exige el unico hablante cero`() {
        val voiceDir = createVoicePieces(voices = false)

        assertFailsWith<IllegalArgumentException> { vitsConfigIn(voiceDir, speakerId = 1) }
    }

    @Test
    fun `un VITS no exige idioma porque lo fija espeak-ng-data`() {
        val voiceDir = createVoicePieces(voices = false)

        val config = vitsConfigIn(voiceDir).copy(lang = "")

        assertEquals("", config.lang)
    }

    private fun configIn(voiceDir: File, speakerId: Int = 28) = TtsConfig(
        modelPath = File(voiceDir, MODEL_NAME),
        voicesPath = File(voiceDir, VOICES_NAME),
        tokensPath = File(voiceDir, TOKENS_NAME),
        espeakDataDir = File(voiceDir, ESPEAK_DIR),
        speakerId = speakerId,
    )

    private fun vitsConfigIn(voiceDir: File, speakerId: Int = TtsConfig.VITS_SPEAKER_ID) = TtsConfig(
        modelPath = File(voiceDir, MODEL_NAME),
        voicesPath = null,
        tokensPath = File(voiceDir, TOKENS_NAME),
        espeakDataDir = File(voiceDir, ESPEAK_DIR),
        speakerId = speakerId,
        kind = TtsKind.VITS,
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
