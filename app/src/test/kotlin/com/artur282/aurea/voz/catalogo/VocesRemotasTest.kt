package com.artur282.aurea.voz.catalogo

import com.artur282.aurea.tts.TtsConfig
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Catálogo verificado contra el release `tts-models` de sherpa-onnx. */
class VocesRemotasTest {

    @Test
    fun `ofrece siete Piper con sus ids canonicos y en su orden`() {
        assertEquals(TOTAL_VOCES, VocesRemotas.TODAS.size)
        assertEquals(PiperAsset.ALL.map { it.id }, VocesRemotas.TODAS.map { it.id })
        assertEquals(TOTAL_VOCES, VocesRemotas.TODAS.map { it.id }.distinct().size)
    }

    @Test
    fun `la primera voz del catalogo es la que instala la provision automatica`() {
        assertEquals("vits-piper-es_ES-davefx-medium-int8", VocesRemotas.TODAS.first().id)
    }

    @Test
    fun `todas las voces son de la familia Piper y monohablantes`() {
        assertTrue(VocesRemotas.TODAS.all { it.familia == FAMILIA_PIPER })
        assertTrue(VocesRemotas.TODAS.all { it.speakerId == TtsConfig.VITS_SPEAKER_ID })
        assertTrue(VocesRemotas.TODAS.all { it.idioma.isNotEmpty() })
    }

    @Test
    fun `cada voz tiene su tarball con sha y tamano publicados`() {
        assertEquals(PiperAsset.ALL.size, VocesRemotas.TODAS.size)
        VocesRemotas.TODAS.zip(PiperAsset.ALL).forEach { (voz, asset) ->
            val fuente = voz.fuentes.single()
            assertEquals(asset.id, voz.id)
            assertEquals(asset.id, voz.packageId)
            assertEquals("${TARBALLS}/${asset.id}.tar.bz2", fuente.url)
            assertEquals(OrigenDeVoz.GITHUB_TARBZ2, fuente.origen)
            assertEquals(asset.sha256, fuente.sha256)
            assertEquals(asset.sizeBytes, fuente.sizeBytes)
            assertEquals(asset.sizeBytes, voz.sizeBytes)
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
        assertNull(VocesRemotas.porId("kokoro-int8-multi-lang-v1_0:28"))
    }

    private data class PiperAsset(val id: String, val sizeBytes: Long, val sha256: String) {
        companion object {
            val ALL = listOf(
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
        const val TOTAL_VOCES = 7
    }
}
