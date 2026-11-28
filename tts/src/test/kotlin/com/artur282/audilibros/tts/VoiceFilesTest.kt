package com.artur282.audilibros.tts

import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import org.junit.Rule
import org.junit.rules.TemporaryFolder

/** Resolución determinista del paquete Kokoro instalado y de su hablante. */
class VoiceFilesTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun `devuelve null si la raiz no existe`() {
        assertNull(VoiceFiles.findIn(File(tempFolder.root, "no-existe")))
    }

    @Test
    fun `devuelve null si la raiz esta vacia`() {
        assertNull(VoiceFiles.findIn(tempFolder.newFolder("voices")))
    }

    @Test
    fun `devuelve null si faltan los voices`() {
        val root = tempFolder.newFolder("voices")
        createVoicePieces(tempFolder.newFolder("voices", "voz-rota"), voices = false)

        assertNull(VoiceFiles.findIn(root))
    }

    @Test
    fun `devuelve null si el subdirectorio no tiene las cuatro piezas`() {
        val root = tempFolder.newFolder("voices")
        createVoicePieces(tempFolder.newFolder("voices", "voz-rota"), espeak = false)

        assertNull(VoiceFiles.findIn(root))
    }

    @Test
    fun `devuelve null si la raiz solo contiene ficheros sueltos`() {
        val root = tempFolder.newFolder("voices")
        createVoicePieces(root)

        assertNull(VoiceFiles.findIn(root))
    }

    @Test
    fun `encuentra el paquete en el subdirectorio y usa el hablante por defecto`() {
        val root = tempFolder.newFolder("voices")
        val voiceDir = createVoicePieces(tempFolder.newFolder("voices", "kokoro-int8-multi-lang-v1_0"))

        val config = VoiceFiles.findIn(root)

        assertEquals(File(voiceDir, MODEL_NAME), config?.modelPath)
        assertEquals(File(voiceDir, VOICES_NAME), config?.voicesPath)
        assertEquals(File(voiceDir, TOKENS_NAME), config?.tokensPath)
        assertEquals(File(voiceDir, ESPEAK_DIR), config?.espeakDataDir)
        assertEquals(KokoroSpanishVoices.DEFAULT.speakerId, config?.speakerId)
        assertEquals("es", config?.lang)
    }

    @Test
    fun `configIn respeta el hablante solicitado`() {
        val voiceDir = createVoicePieces(tempFolder.newFolder("voices", "kokoro"))

        assertEquals(53, VoiceFiles.configIn(voiceDir, speakerId = 53)?.speakerId)
        assertNull(VoiceFiles.configIn(voiceDir, speakerId = -1))
    }

    @Test
    fun `elige el paquete modificado mas recientemente aunque no sea el primero alfabetico`() {
        val root = tempFolder.newFolder("voices")
        val old = createVoicePieces(tempFolder.newFolder("voices", "aaa-paquete"))
        val recent = createVoicePieces(tempFolder.newFolder("voices", "zzz-paquete"))
        assertTrue(old.setLastModified(OLD_MODIFIED_MS))
        assertTrue(recent.setLastModified(RECENT_MODIFIED_MS))

        assertEquals(File(recent, MODEL_NAME).absolutePath, VoiceFiles.findIn(root)?.modelPath?.absolutePath)
    }

    @Test
    fun `ignora entradas ocultas`() {
        val root = tempFolder.newFolder("voices")
        createVoicePieces(tempFolder.newFolder("voices", ".import", "tmp-123"))
        createVoicePieces(tempFolder.newFolder("voices", ".paquete-oculto"))

        assertNull(VoiceFiles.findIn(root))
    }

    @Test
    fun `ignora modelos ocultos al resolver el paquete`() {
        val root = tempFolder.newFolder("voices")
        val voiceDir = createVoicePieces(tempFolder.newFolder("voices", "voz"), model = false)
        File(voiceDir, ".oculto.onnx").writeText("modelo oculto")

        assertNull(VoiceFiles.findIn(root))

        File(voiceDir, MODEL_NAME).writeText("modelo visible")
        assertEquals(File(voiceDir, MODEL_NAME), VoiceFiles.findIn(root)?.modelPath)
    }

    private fun createVoicePieces(
        voiceDir: File,
        model: Boolean = true,
        voices: Boolean = true,
        tokens: Boolean = true,
        espeak: Boolean = true,
    ): File {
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
        const val OLD_MODIFIED_MS = 1_000_000_000_000L
        const val RECENT_MODIFIED_MS = 1_700_000_000_000L
    }
}
