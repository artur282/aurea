package com.artur282.audilibros.tts

import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import org.junit.Rule
import org.junit.rules.TemporaryFolder

/**
 * Tests JVM de [VoiceFiles]: la resolución de la voz en un directorio de voces
 * determina si la app puede leer y si el botón «Leer» se habilita, así que el
 * orden y las piezas exigidas tienen que ser deterministas y no depender del
 * orden que devuelva el sistema de ficheros.
 */
class VoiceFilesTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun `devuelve null si la raiz no existe`() {
        val missingRoot = File(tempFolder.root, "no-existe")

        assertNull(VoiceFiles.findIn(missingRoot))
    }

    @Test
    fun `devuelve null si la raiz esta vacia`() {
        val emptyRoot = tempFolder.newFolder("voices")

        assertNull(VoiceFiles.findIn(emptyRoot))
    }

    @Test
    fun `devuelve null si el subdirectorio no tiene las tres piezas`() {
        val root = tempFolder.newFolder("voices")
        createVoicePieces(tempFolder.newFolder("voices", "voz-rota"), espeak = false)

        assertNull(VoiceFiles.findIn(root))
    }

    @Test
    fun `devuelve null si la raiz solo contiene ficheros sueltos`() {
        val root = tempFolder.newFolder("voices")
        File(root, MODEL_NAME).writeText("modelo")
        File(root, TOKENS_NAME).writeText("a 1\nb 2\n")
        File(root, ESPEAK_DIR).mkdirs()

        assertNull(VoiceFiles.findIn(root))
    }

    @Test
    fun `encuentra la voz en el subdirectorio con las tres piezas`() {
        val root = tempFolder.newFolder("voices")
        val voiceDir = createVoicePieces(tempFolder.newFolder("voices", "es_ES-davefx-medium"))

        val config = VoiceFiles.findIn(root)

        assertEquals(File(voiceDir, MODEL_NAME), config?.modelPath)
        assertEquals(File(voiceDir, TOKENS_NAME), config?.tokensPath)
        assertEquals(File(voiceDir, ESPEAK_DIR), config?.espeakDataDir)
    }

    @Test
    fun `elige la voz modificada mas recientemente aunque no sea la primera alfabeticamente`() {
        val root = tempFolder.newFolder("voices")
        val old = createVoicePieces(tempFolder.newFolder("voices", "aaa-voz"))
        val recent = createVoicePieces(tempFolder.newFolder("voices", "zzz-voz"))
        assertTrue(old.setLastModified(OLD_MODIFIED_MS))
        assertTrue(recent.setLastModified(RECENT_MODIFIED_MS))

        val config = VoiceFiles.findIn(root)

        assertEquals(File(recent, MODEL_NAME).absolutePath, config?.modelPath?.absolutePath)
    }

    @Test
    fun `ignora los subdirectorios ocultos aunque contengan la voz completa`() {
        val root = tempFolder.newFolder("voices")
        createVoicePieces(tempFolder.newFolder("voices", ".import", "tmp-123"))
        createVoicePieces(tempFolder.newFolder("voices", ".voz-oculta"))

        assertNull(VoiceFiles.findIn(root))
    }

    @Test
    fun `ignora los modelos ocultos al resolver la voz`() {
        val root = tempFolder.newFolder("voices")
        val voiceDir = createVoicePieces(tempFolder.newFolder("voices", "voz"), model = false)
        File(voiceDir, ".oculto.onnx").writeText("modelo oculto")

        assertNull(VoiceFiles.findIn(root))

        File(voiceDir, MODEL_NAME).writeText("modelo visible")

        assertEquals(File(voiceDir, MODEL_NAME), VoiceFiles.findIn(root)?.modelPath)
    }

    @Test
    fun `ignora subdirectorios invalidos hasta encontrar uno valido`() {
        val root = tempFolder.newFolder("voices")
        createVoicePieces(tempFolder.newFolder("voices", "aaa-rota"), tokens = false)
        createVoicePieces(tempFolder.newFolder("voices", "bbb-datos-sueltos"), model = false)
        val voiceDir = createVoicePieces(tempFolder.newFolder("voices", "ccc-voz"))
        File(File(voiceDir, ESPEAK_DIR), "es_dict").writeText("datos")

        val config = VoiceFiles.findIn(root)

        assertEquals("ccc-voz", config?.modelPath?.parentFile?.name)
    }

    @Test
    fun `encuentra el modelo onnx aunque el fichero tenga otro nombre base`() {
        val root = tempFolder.newFolder("voices")
        val voiceDir = createVoicePieces(
            tempFolder.newFolder("voices", "voz-rara"),
            modelName = "modelo.onnx",
        )

        val config = VoiceFiles.findIn(root)

        assertEquals(File(voiceDir, "modelo.onnx"), config?.modelPath)
        assertTrue(config?.modelPath?.isFile == true)
    }

    private fun createVoicePieces(
        voiceDir: File,
        model: Boolean = true,
        tokens: Boolean = true,
        espeak: Boolean = true,
        modelName: String = MODEL_NAME,
    ): File {
        if (model) File(voiceDir, modelName).writeText("modelo")
        if (tokens) File(voiceDir, TOKENS_NAME).writeText("a 1\nb 2\n")
        if (espeak) File(voiceDir, ESPEAK_DIR).mkdirs()
        return voiceDir
    }

    private companion object {
        const val MODEL_NAME = "es_ES-davefx-medium.onnx"
        const val TOKENS_NAME = "tokens.txt"
        const val ESPEAK_DIR = "espeak-ng-data"
        const val OLD_MODIFIED_MS = 1_000_000_000_000L
        const val RECENT_MODIFIED_MS = 1_700_000_000_000L
    }
}
