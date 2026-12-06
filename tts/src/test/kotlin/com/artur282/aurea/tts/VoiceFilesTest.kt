package com.artur282.aurea.tts

import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import org.junit.Rule
import org.junit.rules.TemporaryFolder

/** Resolución determinista de los paquetes VITS/Piper instalados. */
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
    fun `resuelve un paquete Piper completo con el hablante cero`() {
        val root = tempFolder.newFolder("voices")
        val voiceDir = tempFolder.newFolder("voices", "vits-piper-es_ES-davefx-medium-int8")
        createVoicePieces(voiceDir)

        val config = VoiceFiles.findIn(root)

        assertNotNull(config)
        assertEquals(TtsConfig.VITS_SPEAKER_ID, config.speakerId)
        assertEquals(File(voiceDir, MODEL_NAME), config.modelPath)
        assertEquals(File(voiceDir, TOKENS_NAME), config.tokensPath)
        assertEquals(File(voiceDir, ESPEAK_DIR), config.espeakDataDir)
    }

    @Test
    fun `rechaza un paquete Kokoro obsoleto por su voices bin`() {
        val root = tempFolder.newFolder("voices")
        val voiceDir = tempFolder.newFolder("voices", "kokoro-int8-multi-lang-v1_0")
        createVoicePieces(voiceDir, kokoroMarker = true)

        assertEquals(null, VoiceFiles.resolveIn(voiceDir))
        assertNull(VoiceFiles.findIn(root))
    }

    @Test
    fun `devuelve null si el subdirectorio no tiene las piezas comunes`() {
        val root = tempFolder.newFolder("voices")
        val rota = createVoicePieces(tempFolder.newFolder("voices", "voz-rota"), espeak = false)

        assertNull(VoiceFiles.findIn(root))
        assertNull(VoiceFiles.resolveIn(rota))
    }

    @Test
    fun `devuelve null si la raiz solo contiene ficheros sueltos`() {
        val root = tempFolder.newFolder("voices")
        createVoicePieces(root)

        assertNull(VoiceFiles.findIn(root))
    }

    @Test
    fun `resolveIn solo acepta el hablante cero`() {
        val voiceDir = createVoicePieces(tempFolder.newFolder("voices", "vits"))

        assertEquals(TtsConfig.VITS_SPEAKER_ID, VoiceFiles.resolveIn(voiceDir, 0)?.speakerId)
        assertNull(VoiceFiles.resolveIn(voiceDir, 1))
        assertNull(VoiceFiles.resolveIn(voiceDir, -1))
    }

    @Test
    fun `elige el paquete modificado mas recientemente aunque no sea el primero alfabetico`() {
        val root = tempFolder.newFolder("voices")
        val old = createVoicePieces(tempFolder.newFolder("voices", "aaa-paquete"))
        val recent = createVoicePieces(tempFolder.newFolder("voices", "zzz-paquete"))
        assertTrue(old.setLastModified(OLD_MODIFIED_MS))
        assertTrue(recent.setLastModified(RECENT_MODIFIED_MS))

        assertEquals(
            File(recent, MODEL_NAME).absolutePath,
            VoiceFiles.findIn(root)?.modelPath?.absolutePath,
        )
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
        espeak: Boolean = true,
        kokoroMarker: Boolean = false,
    ): File {
        if (model) File(voiceDir, MODEL_NAME).writeText("modelo")
        File(voiceDir, TOKENS_NAME).writeText("a 1\nb 2\n")
        if (espeak) File(voiceDir, ESPEAK_DIR).mkdirs()
        if (kokoroMarker) File(voiceDir, KOKORO_MARKER).writeBytes(byteArrayOf(1, 2, 3))
        return voiceDir
    }

    private companion object {
        const val MODEL_NAME = "model.onnx"
        const val TOKENS_NAME = "tokens.txt"
        const val ESPEAK_DIR = "espeak-ng-data"
        const val KOKORO_MARKER = "voices.bin"
        const val OLD_MODIFIED_MS = 1_000_000_000_000L
        const val RECENT_MODIFIED_MS = 1_700_000_000_000L
    }
}
