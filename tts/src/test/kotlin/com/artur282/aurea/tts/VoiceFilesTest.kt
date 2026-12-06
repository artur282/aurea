package com.artur282.aurea.tts

import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import org.junit.Rule
import org.junit.rules.TemporaryFolder

/** Resolución determinista de los paquetes Kokoro y VITS instalados. */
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
    fun `un paquete sin voices bin se detecta como VITS`() {
        val root = tempFolder.newFolder("voices")
        val voiceDir = tempFolder.newFolder("voices", "vits-piper-es_ES-davefx-medium-int8")
        createVoicePieces(voiceDir, voices = false)

        assertEquals(TtsKind.VITS, VoiceFiles.detectKind(voiceDir))
        val config = VoiceFiles.findIn(root)
        assertNotNull(config)
        assertEquals(TtsKind.VITS, config?.kind)
        assertNull(config?.voicesPath)
        assertEquals(TtsConfig.VITS_SPEAKER_ID, config?.speakerId)
        assertEquals(voiceDir.name, config?.modelPath?.parentFile?.name)
    }

    @Test
    fun `un paquete con voices bin se detecta como Kokoro`() {
        val root = tempFolder.newFolder("voices")
        val voiceDir = tempFolder.newFolder("voices", "kokoro")

        createVoicePieces(voiceDir)

        assertEquals(TtsKind.KOKORO, VoiceFiles.detectKind(voiceDir))
        assertEquals(TtsKind.KOKORO, VoiceFiles.findIn(root)?.kind)
    }

    @Test
    fun `configIn es solo Kokoro y no acepta un paquete VITS`() {
        val voiceDir = tempFolder.newFolder("voices", "vits")

        createVoicePieces(voiceDir, voices = false)

        assertNull(VoiceFiles.configIn(voiceDir))
    }

    @Test
    fun `devuelve null si el subdirectorio no tiene las piezas comunes`() {
        val root = tempFolder.newFolder("voices")
        createVoicePieces(tempFolder.newFolder("voices", "voz-rota"), espeak = false)

        assertNull(VoiceFiles.findIn(root))
        assertNull(VoiceFiles.detectKind(File(root, "voz-rota")))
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
    fun `resolveIn valida el hablante segun el layout`() {
        val kokoro = createVoicePieces(tempFolder.newFolder("voices", "kokoro"))
        val vits = createVoicePieces(tempFolder.newFolder("voices", "vits"), voices = false)

        assertEquals(29, VoiceFiles.resolveIn(kokoro, speakerId = 29)?.speakerId)
        assertNull(VoiceFiles.resolveIn(kokoro, speakerId = 0))
        assertEquals(TtsKind.VITS, VoiceFiles.resolveIn(vits, speakerId = 0)?.kind)
        assertNull(VoiceFiles.resolveIn(vits, speakerId = 1))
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
        createVoicePieces(tempFolder.newFolder("voices", ".paquete-oculto"), voices = false)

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
