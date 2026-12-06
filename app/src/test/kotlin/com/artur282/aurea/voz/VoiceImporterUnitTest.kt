package com.artur282.aurea.voz

import java.io.File
import java.io.IOException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

/**
 * Pruebas JVM de la parte pura de [VoiceImporter]: saneado de rutas SAF,
 * validación del layout VITS/Piper e intercambio no destructivo
 * de la carpeta de destino.
 */
class VoiceImporterUnitTest {

    @get:Rule
    val temporaryFolder = TemporaryFolder()

    @Test
    fun `rechaza segmentos vacios, con puntos o con separadores`() {
        assertFalse(isSafePathSegment(""))
        assertFalse(isSafePathSegment("."))
        assertFalse(isSafePathSegment(".."))
        assertFalse(isSafePathSegment("a/b"))
        assertFalse(isSafePathSegment("a\\b"))
        assertFalse(isSafePathSegment("a\u0000b"))
        assertTrue(isSafePathSegment("es_ES-davefx-medium.onnx"))
        assertTrue(isSafePathSegment("espeak-ng-data"))
    }

    @Test
    fun `un nombre de carpeta oculto o vacio cae al nombre por defecto`() {
        assertEquals(DEFAULT_VOICE_NAME, safeDirectoryName(null))
        assertEquals(DEFAULT_VOICE_NAME, safeDirectoryName("."))
        assertEquals(DEFAULT_VOICE_NAME, safeDirectoryName(".."))
        assertEquals(DEFAULT_VOICE_NAME, safeDirectoryName(".import"))
        assertEquals(DEFAULT_VOICE_NAME, safeDirectoryName("   "))
        assertEquals("mi_voz", safeDirectoryName("mi:voz"))
        assertEquals(
            "vits-piper-es_ES-davefx-medium",
            safeDirectoryName("vits-piper-es_ES-davefx-medium"),
        )
    }

    @Test
    fun `el reemplazo deja la voz nueva y no conserva la anterior`() {
        val voicesRoot = temporaryFolder.newFolder("voices")
        val destination = File(voicesRoot, "mi-voz").apply { mkdirs() }
        File(destination, "viejo.txt").writeText("viejo")
        val staging = File(File(voicesRoot, ".import"), "tmp-123").apply { mkdirs() }
        File(staging, "nuevo.txt").writeText("nuevo")

        replaceDirectory(staging, destination)

        assertEquals("nuevo", File(destination, "nuevo.txt").readText())
        assertFalse(File(destination, "viejo.txt").exists())
        assertFalse(staging.exists())
        assertTrue(File(voicesRoot, ".import").listFiles().orEmpty().none { it.name.startsWith("old-") })
    }

    @Test
    fun `sin voz previa el temporal pasa a ser el destino`() {
        val voicesRoot = temporaryFolder.newFolder("voices")
        val destination = File(voicesRoot, "nueva")
        val staging = File(File(voicesRoot, ".import"), "tmp-456").apply { mkdirs() }
        File(staging, "voz.txt").writeText("voz")

        replaceDirectory(staging, destination)

        assertEquals("voz", File(destination, "voz.txt").readText())
        assertFalse(staging.exists())
    }

    @Test
    fun `si el temporal no se puede mover la voz anterior queda intacta`() {
        val voicesRoot = temporaryFolder.newFolder("voices")
        val destination = File(voicesRoot, "mi-voz").apply { mkdirs() }
        File(destination, "voz.txt").writeText("voz")
        val imports = File(voicesRoot, ".import").apply { mkdirs() }
        val missingStaging = File(imports, "tmp-inexistente")

        try {
            replaceDirectory(missingStaging, destination)
            fail("Se esperaba IOException al mover un temporal inexistente")
        } catch (expected: IOException) {
            // El fallo de la importación es el comportamiento esperado.
        }

        assertEquals("voz", File(destination, "voz.txt").readText())
        assertTrue(imports.listFiles().orEmpty().none { it.name.startsWith("old-") })
    }

    @Test
    fun `limpia temporales y restaura la copia de seguridad huerfana`() {
        val voicesRoot = temporaryFolder.newFolder("voices")
        val imports = File(voicesRoot, ".import").apply { mkdirs() }
        val stale = File(imports, "tmp-viejo").apply { mkdirs() }
        File(stale, "basura.bin").writeText("x")
        val backup = File(imports, "old-mi-voz").apply { mkdirs() }
        File(backup, "voz.txt").writeText("voz")

        cleanStaleImportDirectories(voicesRoot)

        assertFalse(stale.exists())
        assertFalse(backup.exists())
        assertEquals("voz", File(voicesRoot, "mi-voz/voz.txt").readText())
    }

    @Test
    fun `si el destino existe la copia de seguridad huerfana se descarta`() {
        val voicesRoot = temporaryFolder.newFolder("voices")
        File(voicesRoot, "mi-voz").apply { mkdirs() }
        val backup = File(File(voicesRoot, ".import"), "old-mi-voz").apply { mkdirs() }
        File(backup, "voz.txt").writeText("vieja")

        cleanStaleImportDirectories(voicesRoot)

        assertFalse(backup.exists())
        assertTrue(File(voicesRoot, "mi-voz").isDirectory)
    }

    @Test
    fun `la validacion rechaza un paquete Kokoro obsoleto`() {
        val pieces = listOf(model(), voices(), tokens(), espeak())

        assertEquals(emptyList<String>(), missingVoicePieces(pieces))
        assertTrue(hasKokoroMarker(pieces))
        assertFalse(isVoicePackage(pieces))
    }

    @Test
    fun `la validacion acepta un paquete Piper completo`() {
        val pieces = listOf(model(), tokens(), espeak())

        assertEquals(emptyList<String>(), missingVoicePieces(pieces))
        assertFalse(hasKokoroMarker(pieces))
        assertTrue(isVoicePackage(pieces))
    }

    @Test
    fun `la validacion nombra la pieza comun que falta`() {
        assertEquals(listOf("el modelo .onnx", "tokens.txt"), missingVoicePieces(listOf(espeak())))
        assertEquals(listOf("tokens.txt"), missingVoicePieces(listOf(model(), espeak())))
        assertEquals(listOf("espeak-ng-data/"), missingVoicePieces(listOf(model(), tokens())))
        assertEquals(
            listOf("el modelo .onnx", "tokens.txt", "espeak-ng-data/"),
            missingVoicePieces(emptyList()),
        )
        assertFalse(isVoicePackage(listOf(model(), tokens())))
    }

    @Test
    fun `la validacion distingue fichero de directorio y descarta entradas ocultas`() {
        assertEquals(
            listOf("tokens.txt", "espeak-ng-data/"),
            missingVoicePieces(
                listOf(
                    VoiceEntry("modelo.onnx", isDirectory = true),
                    VoiceEntry("visible.onnx", isDirectory = false),
                    VoiceEntry(".oculto.onnx", isDirectory = false),
                    VoiceEntry("voices.bin", isDirectory = false),
                    VoiceEntry("tokens.txt", isDirectory = true),
                    VoiceEntry("espeak-ng-data", isDirectory = false),
                ),
            ),
        )
    }

    private fun model() = VoiceEntry("model.int8.onnx", isDirectory = false)
    private fun voices() = VoiceEntry("voices.bin", isDirectory = false)
    private fun tokens() = VoiceEntry("tokens.txt", isDirectory = false)
    private fun espeak() = VoiceEntry("espeak-ng-data", isDirectory = true)
}
