package com.artur282.aurea.voz

import com.artur282.aurea.tts.TtsConfig
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import kotlinx.coroutines.runBlocking

/** Precedencia de la voz: libro > predeterminada > primera instalada. */
class VoiceResolverTest {

    @get:Rule
    val temporaryFolder = TemporaryFolder()

    @Test
    fun `la voz del libro gana a la de por defecto y a la primera instalada`() {
        val roots = listOf(root("files"), root("media"))
        paqueteEn(roots[0], "libro")
        paqueteEn(roots[0], "defecto")
        paqueteEn(roots[1], "primera")

        assertEquals(VOZ_LIBRO, nombreDe(VoiceResolver.select(roots, VOZ_LIBRO, VOZ_DEFECTO)))
    }

    @Test
    fun `una voz de libro desinstalada cae a la voz por defecto`() {
        val roots = listOf(root("files"))
        paqueteEn(roots[0], "defecto")
        paqueteEn(roots[0], "primera")

        assertEquals(VOZ_DEFECTO, nombreDe(VoiceResolver.select(roots, "borrada", VOZ_DEFECTO)))
    }

    @Test
    fun `sin voz de libro ni por defecto se usa la primera instalada`() {
        val roots = listOf(root("files"), root("media"))
        paqueteEn(roots[0], "primera")
        paqueteEn(roots[1], "segunda")

        assertEquals(VOZ_PRIMERA, nombreDe(VoiceResolver.select(roots, null, null)))
    }

    @Test
    fun `una voz por defecto desinstalada tambien cae a la primera instalada`() {
        val roots = listOf(root("files"))
        paqueteEn(roots[0], "primera")

        assertEquals(VOZ_PRIMERA, nombreDe(VoiceResolver.select(roots, null, "borrada")))
    }

    @Test
    fun `un paquete incompleto se ignora aunque sea el del libro`() {
        val roots = listOf(root("files"))
        File(roots[0], "libro").mkdirs()
        paqueteEn(roots[0], "defecto")

        assertEquals(VOZ_DEFECTO, nombreDe(VoiceResolver.select(roots, VOZ_LIBRO, VOZ_DEFECTO)))
    }

    @Test
    fun `un id con separadores de ruta no sale de las raices`() {
        val roots = listOf(root("files"))
        paqueteEn(roots[0], "primera")

        assertEquals(VOZ_PRIMERA, nombreDe(VoiceResolver.select(roots, "../fuera", null)))
    }

    @Test
    fun `sin ningun paquete valido la resolucion es nula`() {
        assertNull(VoiceResolver.select(listOf(root("files")), VOZ_LIBRO, VOZ_DEFECTO))
    }

    @Test
    fun `un paquete Kokoro obsoleto no resuelve`() {
        val roots = listOf(root("files"))
        paqueteKokoroEn(roots[0], "kokoro-int8-multi-lang-v1_0")

        assertNull(VoiceResolver.findInstalled(roots, "kokoro-int8-multi-lang-v1_0:28"))
        assertNull(VoiceResolver.findInstalled(roots, "kokoro-int8-multi-lang-v1_0"))
        assertNull(VoiceResolver.select(roots, null, null))
    }

    @Test
    fun `un id VITS sin sufijo resuelve el paquete con hablante cero`() {
        val roots = listOf(root("files"))
        paqueteEn(roots[0], VITS_ID)

        val config = VoiceResolver.findInstalled(roots, VITS_ID)

        assertEquals(TtsConfig.VITS_SPEAKER_ID, config?.speakerId)
        assertEquals(VITS_ID, config?.modelPath?.parentFile?.name)
    }

    @Test
    fun `un id VITS con sufijo cero tambien resuelve`() {
        val roots = listOf(root("files"))
        paqueteEn(roots[0], VITS_ID)

        assertEquals(VITS_ID, VoiceResolver.findInstalled(roots, "$VITS_ID:0")?.modelPath?.parentFile?.name)
    }

    @Test
    fun `un id VITS con otro sufijo no resuelve`() {
        val roots = listOf(root("files"))
        paqueteEn(roots[0], VITS_ID)

        assertNull(VoiceResolver.findInstalled(roots, "$VITS_ID:3"))
        assertNull(VoiceResolver.findInstalled(roots, "$VITS_ID:28"))
    }

    @Test
    fun `la primera instalada puede ser una voz VITS`() {
        val roots = listOf(root("files"))
        paqueteEn(roots[0], VITS_ID)

        assertEquals(VITS_ID, VoiceResolver.select(roots, null, null)?.modelPath?.parentFile?.name)
    }

    @Test
    fun `la seleccion consulta la voz del libro y cae a la predeterminada si falla`() = runBlocking {
        val roots = listOf(root("files"))
        paqueteEn(roots[0], "defecto")
        val consultados = mutableListOf<String>()

        val elegida = VoiceSelection(
            roots = roots,
            voiceIdForBook = { id -> consultados += id; "borrada" },
            defaultVoiceId = { VOZ_DEFECTO },
        ).select("libro-1")

        assertEquals(listOf("libro-1"), consultados)
        assertEquals(VOZ_DEFECTO, nombreDe(elegida))
    }

    @Test
    fun `la seleccion sin libro consulta solo la voz por defecto`() = runBlocking {
        val roots = listOf(root("files"))
        paqueteEn(roots[0], "primera")
        paqueteEn(roots[0], "defecto")
        var libroConsultado = false

        val elegida = VoiceSelection(
            roots = roots,
            voiceIdForBook = { libroConsultado = true; null },
            defaultVoiceId = { VOZ_DEFECTO },
        ).select(null)

        assertFalse(libroConsultado)
        assertEquals(VOZ_DEFECTO, nombreDe(elegida))
    }

    @Test
    fun `la seleccion resuelve una voz por defecto`() = runBlocking {
        val roots = listOf(root("files"))
        paqueteEn(roots[0], VITS_ID)

        val elegida = VoiceSelection(
            roots = roots,
            voiceIdForBook = { null },
            defaultVoiceId = { VITS_ID },
        ).select(null)

        assertEquals(VITS_ID, elegida?.modelPath?.parentFile?.name)
    }

    private fun root(name: String): File = temporaryFolder.newFolder(name)

    private fun paqueteEn(root: File, nombre: String) {
        val paquete = File(root, nombre).apply { mkdirs() }
        File(paquete, "model.onnx").writeText("modelo")
        File(paquete, "tokens.txt").writeText("tokens")
        File(paquete, "espeak-ng-data").mkdirs()
    }

    private fun paqueteKokoroEn(root: File, nombre: String) {
        val paquete = File(root, nombre).apply { mkdirs() }
        File(paquete, "model.int8.onnx").writeText("modelo")
        File(paquete, "voices.bin").writeBytes(byteArrayOf(1, 2, 3))
        File(paquete, "tokens.txt").writeText("tokens")
        File(paquete, "espeak-ng-data").mkdirs()
    }

    private fun nombreDe(config: TtsConfig?): String? = config?.modelPath?.parentFile?.name

    private companion object {
        const val VOZ_LIBRO = "libro"
        const val VOZ_DEFECTO = "defecto"
        const val VOZ_PRIMERA = "primera"
        const val VITS_ID = "vits-piper-es_ES-davefx-medium-int8"
    }
}
