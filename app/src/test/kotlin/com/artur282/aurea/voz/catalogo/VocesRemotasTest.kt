package com.artur282.aurea.voz.catalogo

import com.artur282.aurea.tts.KokoroSpanishVoices
import com.artur282.aurea.tts.TtsConfig
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Catálogo verificado contra el release `tts-models` de sherpa-onnx. */
class VocesRemotasTest {

    @Test
    fun `ofrece tres Kokoro y siete Piper con sus ids canonicos`() {
        assertEquals(TOTAL_VOCES, VocesRemotas.TODAS.size)
        assertEquals(
            KokoroSpanishVoices.ALL.map {
                KokoroSpanishVoices.idFor(KokoroSpanishVoices.PACKAGE_ID, it.speakerId)
            },
            VocesRemotas.TODAS.take(3).map { it.id },
        )
        assertEquals(
            PiperAsset.ALL.map { it.id },
            VocesRemotas.TODAS.drop(3).map { it.id },
        )
        assertEquals(TOTAL_VOCES, VocesRemotas.TODAS.map { it.id }.distinct().size)
    }

    @Test
    fun `la familia distingue Kokoro de Piper`() {
        val kokoro = VocesRemotas.TODAS.take(3)
        val piper = VocesRemotas.TODAS.drop(3)

        assertTrue(kokoro.all { it.familia == FAMILIA_KOKORO })
        assertTrue(piper.all { it.familia == FAMILIA_PIPER })
        assertEquals(kokoro.size + piper.size, VocesRemotas.TODAS.size)
    }

    @Test
    fun `las tres Kokoro siguen compartiendo el mismo tarball verificado`() {
        val kokoro = VocesRemotas.TODAS.take(3)

        assertTrue(kokoro.all { it.idioma == "es" })
        assertEquals(KokoroSpanishVoices.ALL.map { it.speakerId }, kokoro.map { it.speakerId })
        assertEquals(
            setOf(KokoroSpanishVoices.PACKAGE_ID),
            kokoro.map { it.packageId }.toSet(),
        )
        kokoro.forEach { voz ->
            val fuente = voz.fuentes.single()
            assertEquals(OrigenDeVoz.GITHUB_TARBZ2, fuente.origen)
            assertEquals("$TARBALLS/kokoro-int8-multi-lang-v1_0.tar.bz2", fuente.url)
            assertEquals(KOKORO_SHA256, fuente.sha256)
            assertEquals(KOKORO_SIZE_BYTES, fuente.sizeBytes)
            assertEquals(KOKORO_SIZE_BYTES, voz.sizeBytes)
        }
    }

    @Test
    fun `cada voz Piper tiene su tarball con sha y tamano publicados`() {
        val piper = VocesRemotas.TODAS.drop(3)

        assertEquals(PiperAsset.ALL.size, piper.size)
        piper.zip(PiperAsset.ALL).forEach { (voz, asset) ->
            val fuente = voz.fuentes.single()
            assertEquals(asset.id, voz.id)
            assertEquals(asset.id, voz.packageId)
            assertEquals("$TARBALLS/${asset.id}.tar.bz2", fuente.url)
            assertEquals(OrigenDeVoz.GITHUB_TARBZ2, fuente.origen)
            assertEquals(asset.sha256, fuente.sha256)
            assertEquals(asset.sizeBytes, fuente.sizeBytes)
            assertEquals(asset.sizeBytes, voz.sizeBytes)
            assertEquals(TtsConfig.VITS_SPEAKER_ID, voz.speakerId)
        }
    }

    @Test
    fun `los paises y generos salen del id verificado`() {
        fun piper(id: String): VozRemota = VocesRemotas.porId(id)!!

        assertEquals("es-ES", piper("vits-piper-es_ES-sharvard-medium-int8").pais)
        assertEquals("es-ES", piper("vits-piper-es_ES-carlfm-x_low-int8").pais)
        assertEquals("es-MX", piper("vits-piper-es_MX-claude-high-int8").pais)
        assertEquals("es-MX", piper("vits-piper-es_MX-ald-medium-int8").pais)
        assertEquals(GeneroDeVoz.HOMBRE, piper("vits-piper-es_ES-davefx-medium-int8").genero)
        assertEquals(GeneroDeVoz.HOMBRE, piper("vits-piper-es_ES-carlfm-x_low-int8").genero)
        assertEquals(GeneroDeVoz.SIN_DATO, piper("vits-piper-es_ES-sharvard-medium-int8").genero)
        assertEquals(GeneroDeVoz.SIN_DATO, piper("vits-piper-es_ES-miro-high-int8").genero)
        assertEquals(GeneroDeVoz.SIN_DATO, piper("vits-piper-es_MX-claude-high-int8").genero)
    }

    @Test
    fun `no se inventan muestras remotas`() {
        assertTrue(VocesRemotas.TODAS.all { it.muestras.isEmpty() })
    }

    @Test
    fun `el genero y el nombre Kokoro vienen de la voz oficial`() {
        val dora = VocesRemotas.porId(KokoroSpanishVoices.idFor(KokoroSpanishVoices.PACKAGE_ID, 28))!!
        assertEquals("Kokoro · ef_dora", dora.nombre)
        assertEquals(GeneroDeVoz.MUJER, dora.genero)
        assertEquals("es-ES", dora.pais)
        val alex = VocesRemotas.porId(KokoroSpanishVoices.idFor(KokoroSpanishVoices.PACKAGE_ID, 29))!!
        assertEquals(GeneroDeVoz.HOMBRE, alex.genero)
    }

    @Test
    fun `el nombre Piper sale del nombre del modelo`() {
        assertEquals(
            "Piper · sharvard",
            VocesRemotas.porId("vits-piper-es_ES-sharvard-medium-int8")?.nombre,
        )
        assertEquals(
            "Piper · ald",
            VocesRemotas.porId("vits-piper-es_MX-ald-medium-int8")?.nombre,
        )
    }

    @Test
    fun `un id desconocido no esta en el catalogo`() {
        assertNull(VocesRemotas.porId("es_ES-davefx-medium"))
        assertNull(VocesRemotas.porId("vits-piper-es_ES-davefx-medium"))
    }

    private data class PiperAsset(val id: String, val sizeBytes: Long, val sha256: String) {
        companion object {
            val ALL = listOf(
                PiperAsset(
                    "vits-piper-es_ES-sharvard-medium-int8",
                    23_477_120L,
                    "bf5507cbdedea650365bd6175b3164a8ecca5847533ddf97afcba9d76ea599d1",
                ),
                PiperAsset(
                    "vits-piper-es_ES-miro-high-int8",
                    21_273_088L,
                    "412fffeb1e02ef6356c31d85f7f2639f66f1f82fe23117f225c374097a96e4c1",
                ),
                PiperAsset(
                    "vits-piper-es_ES-glados-medium-int8",
                    21_193_827L,
                    "e53ca3bcce7ed004428fd14dc5b5ff17b83d2da4ffa191e2b279435ba728f740",
                ),
                PiperAsset(
                    "vits-piper-es_ES-davefx-medium-int8",
                    21_171_632L,
                    "8bb8ac1cefb727caec9bd9c6c3185c673c8b42c53bd29bb25d5a7715dac37125",
                ),
                PiperAsset(
                    "vits-piper-es_ES-carlfm-x_low-int8",
                    13_356_095L,
                    "fe5b74e55254e2a568a4e4d73fcfcc02580c7957fc337777adf46e5fdfe10218",
                ),
                PiperAsset(
                    "vits-piper-es_MX-claude-high-int8",
                    21_216_685L,
                    "0f9fc9c07d2e17bdc0f5f33a657addae92085da85704cb86a861e59d32f3bbfa",
                ),
                PiperAsset(
                    "vits-piper-es_MX-ald-medium-int8",
                    21_283_187L,
                    "447e82d080719409db08e54a4b6eec2e4b6ba850b98dcaf09d3fc67bf30ff692",
                ),
            )
        }
    }

    private companion object {
        const val TARBALLS =
            "https://github.com/k2-fsa/sherpa-onnx/releases/download/tts-models"
        const val KOKORO_SHA256 =
            "72c347230107ef8a31098ec4d468a605244beef5f1ed00db97efa13518800653"
        const val KOKORO_SIZE_BYTES = 132_353_410L
        const val TOTAL_VOCES = 10
    }
}
