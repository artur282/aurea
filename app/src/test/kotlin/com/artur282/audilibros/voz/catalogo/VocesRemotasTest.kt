package com.artur282.audilibros.voz.catalogo

import com.artur282.audilibros.tts.KokoroSpanishVoices
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Catálogo Kokoro verificado contra el release de sherpa-onnx. */
class VocesRemotasTest {

    @Test
    fun `ofrece las tres voces espanolas del paquete v1_0`() {
        assertEquals(
            KokoroSpanishVoices.ALL.map {
                KokoroSpanishVoices.idFor(KokoroSpanishVoices.PACKAGE_ID, it.speakerId)
            },
            VocesRemotas.TODAS.map { it.id },
        )
        assertTrue(VocesRemotas.TODAS.all { it.idioma == "es" })
        assertEquals(
            KokoroSpanishVoices.ALL.map { it.speakerId },
            VocesRemotas.TODAS.map { it.speakerId },
        )
    }

    @Test
    fun `las tres comparten el mismo tarball verificado`() {
        val fuentes = VocesRemotas.TODAS.map { it.fuentes.single() }

        assertTrue(fuentes.all { it.origen == OrigenDeVoz.GITHUB_TARBZ2 })
        assertTrue(fuentes.all { it.sha256 == SHA256 })
        assertTrue(fuentes.all { it.sizeBytes == SIZE_BYTES })
        assertTrue(fuentes.all { it.url.endsWith(ASSET) })
        assertEquals(
            setOf(KokoroSpanishVoices.PACKAGE_ID),
            VocesRemotas.TODAS.map { it.packageId }.toSet(),
        )
        assertTrue(VocesRemotas.TODAS.all { it.fuentes.size == 1 })
    }

    @Test
    fun `no se inventa una muestra en espanol`() {
        assertTrue(VocesRemotas.TODAS.all { it.muestras.isEmpty() })
    }

    @Test
    fun `el genero y el nombre vienen de la voz oficial`() {
        val dora = VocesRemotas.porId(KokoroSpanishVoices.idFor(KokoroSpanishVoices.PACKAGE_ID, 28))!!
        assertEquals("Kokoro · ef_dora", dora.nombre)
        assertEquals(GeneroDeVoz.MUJER, dora.genero)
        assertEquals("es-ES", dora.pais)
        val alex = VocesRemotas.porId(KokoroSpanishVoices.idFor(KokoroSpanishVoices.PACKAGE_ID, 29))!!
        assertEquals(GeneroDeVoz.HOMBRE, alex.genero)
    }

    @Test
    fun `un id desconocido no esta en el catalogo`() {
        assertNull(VocesRemotas.porId("es_ES-davefx-medium"))
    }

    private companion object {
        const val ASSET = "kokoro-int8-multi-lang-v1_0.tar.bz2"
        const val SHA256 = "72c347230107ef8a31098ec4d468a605244beef5f1ed00db97efa13518800653"
        const val SIZE_BYTES = 132_353_410L
    }
}
