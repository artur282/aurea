package com.artur282.audilibros.voz.catalogo

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Integridad del catálogo remoto: los 25 assets `vits-piper-es*` del release
 * `tts-models` de k2-fsa más los dos `mls_*` que sólo publica el mirror
 * `csukuangfj`, con los `sha256`/tamaños verificados el 2026-09-13, las
 * muestras de `rhasspy/piper-voices` y los metadatos curados (país y género).
 */
class VocesRemotasTest {

    private val idsVerificados = listOf(
        "es-glados-medium",
        "es_AR-daniela-high-fp16",
        "es_AR-daniela-high-int8",
        "es_AR-daniela-high",
        "es_ES-carlfm-x_low-fp16",
        "es_ES-carlfm-x_low-int8",
        "es_ES-carlfm-x_low",
        "es_ES-davefx-medium-fp16",
        "es_ES-davefx-medium-int8",
        "es_ES-davefx-medium",
        "es_ES-glados-medium-fp16",
        "es_ES-glados-medium-int8",
        "es_ES-glados-medium",
        "es_ES-miro-high-fp16",
        "es_ES-miro-high-int8",
        "es_ES-miro-high",
        "es_ES-sharvard-medium-fp16",
        "es_ES-sharvard-medium-int8",
        "es_ES-sharvard-medium",
        "es_MX-ald-medium-fp16",
        "es_MX-ald-medium-int8",
        "es_MX-ald-medium",
        "es_MX-claude-high-fp16",
        "es_MX-claude-high-int8",
        "es_MX-claude-high",
        "es_ES-mls_9972-low",
        "es_ES-mls_10246-low",
    )

    @Test
    fun `el catalogo tiene los 25 assets del release mas los dos mls del mirror`() {
        val ids = VocesRemotas.TODAS.map { it.id }

        assertEquals(27, ids.size)
        assertEquals(ids.size, ids.distinct().size)
        assertEquals(idsVerificados, ids)
    }

    @Test
    fun `los tarballs de github llevan el sha256 y el tamano verificados`() {
        assetsVerificados.forEach { (id, esperado) ->
            val fuente = VocesRemotas.porId(id)!!
                .fuentes.single { it.origen == OrigenDeVoz.GITHUB_TARBZ2 }
            assertEquals("$id sha256", esperado.first, fuente.sha256)
            assertEquals("$id size", esperado.second, fuente.sizeBytes)
            assertEquals(
                "https://github.com/k2-fsa/sherpa-onnx/releases/download/tts-models/" +
                    "vits-piper-$id.tar.bz2",
                fuente.url,
            )
        }
        assertEquals(
            25,
            VocesRemotas.TODAS.count { voz ->
                voz.fuentes.any { it.origen == OrigenDeVoz.GITHUB_TARBZ2 }
            },
        )
    }

    @Test
    fun `el mirror de huggingface existe en las voces base y no en las variantes`() {
        mirrorsVerificados.forEach { (id, bytes) ->
            val fuente = VocesRemotas.porId(id)!!
                .fuentes.single { it.origen == OrigenDeVoz.HUGGINGFACE_ARCHIVOS }
            assertEquals(
                "https://huggingface.co/csukuangfj/vits-piper-$id",
                fuente.url,
            )
            assertNull("$id no debe fingir checksum", fuente.sha256)
            assertEquals("$id bytes", bytes, fuente.sizeBytes)
        }
        VocesRemotas.TODAS
            .filter { it.id.endsWith("-fp16") || it.id.endsWith("-int8") }
            .forEach { variante ->
                assertTrue(
                    variante.id,
                    variante.fuentes.none { it.origen == OrigenDeVoz.HUGGINGFACE_ARCHIVOS },
                )
            }
    }

    @Test
    fun `las voces con muestra publica usan el mp3 verificado de piper-voices`() {
        val carpetas = mapOf(
            "es_AR-daniela-high" to "es_AR/daniela/high",
            "es_ES-carlfm-x_low" to "es_ES/carlfm/x_low",
            "es_ES-davefx-medium" to "es_ES/davefx/medium",
            "es_ES-mls_9972-low" to "es_ES/mls_9972/low",
            "es_ES-mls_10246-low" to "es_ES/mls_10246/low",
            "es_ES-sharvard-medium" to "es_ES/sharvard/medium",
            "es_MX-ald-medium" to "es_MX/ald/medium",
            "es_MX-claude-high" to "es_MX/claude/high",
        )

        carpetas.forEach { (id, carpeta) ->
            val voz = VocesRemotas.porId(id)!!
            assertEquals(
                "https://huggingface.co/rhasspy/piper-voices/resolve/main/es/" +
                    "$carpeta/samples/speaker_0.mp3",
                voz.muestras.first().url,
            )
        }
        val sharvard = VocesRemotas.porId("es_ES-sharvard-medium")!!
        assertEquals(listOf(0, 1), sharvard.muestras.map { it.speakerId })
    }

    @Test
    fun `las variantes reutilizan la muestra de su modelo base y la rotulan`() {
        val pares = listOf(
            "es_ES-davefx-medium-fp16" to "es_ES-davefx-medium",
            "es_AR-daniela-high-int8" to "es_AR-daniela-high",
            "es_MX-claude-high-fp16" to "es_MX-claude-high",
        )

        pares.forEach { (varianteId, baseId) ->
            val variante = VocesRemotas.porId(varianteId)!!
            val base = VocesRemotas.porId(baseId)!!
            assertEquals(varianteId, 1, variante.muestras.size)
            assertEquals(base.muestras.single().url, variante.muestras.single().url)
            assertTrue(
                variante.muestras.single().titulo,
                variante.muestras.single().titulo.contains("voz base"),
            )
        }
        assertEquals(
            listOf(0, 1),
            VocesRemotas.porId("es_ES-sharvard-medium-fp16")!!.muestras.map { it.speakerId },
        )
    }

    @Test
    fun `glados y miro no tienen muestra publica y no se inventa ninguna`() {
        val sinMuestra = listOf(
            "es-glados-medium",
            "es_ES-glados-medium",
            "es_ES-miro-high",
            "es_ES-glados-medium-fp16",
            "es_ES-glados-medium-int8",
            "es_ES-miro-high-fp16",
            "es_ES-miro-high-int8",
        )

        sinMuestra.forEach { id ->
            assertTrue(id, VocesRemotas.porId(id)!!.muestras.isEmpty())
        }
    }

    @Test
    fun `el pais sale del id y el genero del nombre, sin inventar`() {
        assertEquals("es-AR", VocesRemotas.porId("es_AR-daniela-high")!!.pais)
        assertEquals("es-ES", VocesRemotas.porId("es_ES-sharvard-medium")!!.pais)
        assertEquals("es-MX", VocesRemotas.porId("es_MX-claude-high")!!.pais)
        assertNull(VocesRemotas.porId("es-glados-medium")!!.pais)

        assertEquals(GeneroDeVoz.MUJER, VocesRemotas.porId("es_AR-daniela-high")!!.genero)
        listOf("es_ES-davefx-medium", "es_ES-carlfm-x_low").forEach { id ->
            assertEquals(id, GeneroDeVoz.HOMBRE, VocesRemotas.porId(id)!!.genero)
        }
        listOf(
            "es_ES-sharvard-medium",
            "es_MX-claude-high",
            "es_MX-ald-medium",
            "es_ES-miro-high",
            "es-glados-medium",
            "es_ES-mls_9972-low",
        ).forEach { id ->
            assertEquals(id, GeneroDeVoz.SIN_DATO, VocesRemotas.porId(id)!!.genero)
        }
    }

    @Test
    fun `es-glados-medium no publica digest en la api y su sha256 se calculo del tarball`() {
        val fuente = VocesRemotas.porId("es-glados-medium")!!
            .fuentes.single { it.origen == OrigenDeVoz.GITHUB_TARBZ2 }

        assertEquals(
            "6d65dba9ca1bb59f2241b6f8f3f5f03b8a12544244b7caf405672bdb6c2d4d08",
            fuente.sha256,
        )
        assertEquals(67_204_723L, fuente.sizeBytes)
    }

    @Test
    fun `los mls solo tienen la fuente del mirror`() {
        val mls = VocesRemotas.porId("es_ES-mls_9972-low")!!

        assertEquals(
            "https://huggingface.co/csukuangfj/vits-piper-es_ES-mls_9972-low",
            mls.fuentes.single().url,
        )
        assertNull(mls.fuentes.single().sha256)
        assertEquals(81_105_546L, mls.sizeBytes)
    }

    private val assetsVerificados = mapOf(
        "es-glados-medium" to
            ("6d65dba9ca1bb59f2241b6f8f3f5f03b8a12544244b7caf405672bdb6c2d4d08" to 67_204_723L),
        "es_AR-daniela-high-fp16" to
            ("efe8b6a931c61cdc0b4b41ba79af089b4b25f637ea45c90c7cca61884cbe0dd1" to 58_533_984L),
        "es_AR-daniela-high-int8" to
            ("7218f0a119e4c16533ac187f71ab3019f2092f1594e43fef8392ae1f5b64abab" to 35_069_782L),
        "es_AR-daniela-high" to
            ("71cbf6b7f646ab74f3c51336151abef41e6c54467ac929ffdb19ed706a07dd7b" to 115_562_134L),
        "es_ES-carlfm-x_low-fp16" to
            ("65f953ebdbac6b325b09d6ec58293b78104692bdf2eb7515c00a64411d25610e" to 16_519_586L),
        "es_ES-carlfm-x_low-int8" to
            ("fe5b74e55254e2a568a4e4d73fcfcc02580c7957fc337777adf46e5fdfe10218" to 13_356_095L),
        "es_ES-carlfm-x_low" to
            ("15585c5add2ab1915ce69e8c966c7c9fb0b6afb21f9b92f18110fda5a4787f99" to 26_520_563L),
        "es_ES-davefx-medium-fp16" to
            ("604087d0701eaff11319882ad2b1fac78db3d91e662f20b3e3be729fe1934d2b" to 35_898_551L),
        "es_ES-davefx-medium-int8" to
            ("8bb8ac1cefb727caec9bd9c6c3185c673c8b42c53bd29bb25d5a7715dac37125" to 21_171_632L),
        "es_ES-davefx-medium" to
            ("a3f6beb54a9cb893279f72978a22f807a4d9fc9c7848157b524d5cc7b7f58b22" to 67_184_952L),
        "es_ES-glados-medium-fp16" to
            ("7d1fd68db3ed49eb84b8678bd6bc4e5bf9dd8c2ac76b26bb03fec6b46da80cd9" to 35_889_267L),
        "es_ES-glados-medium-int8" to
            ("e53ca3bcce7ed004428fd14dc5b5ff17b83d2da4ffa191e2b279435ba728f740" to 21_193_827L),
        "es_ES-glados-medium" to
            ("dfd13b3994a4ed8739eaeaa34a811bfc1dc1c71e9c8f95d890dc77395271f671" to 67_214_285L),
        "es_ES-miro-high-fp16" to
            ("a9a7c30380dfe711892a327eb1a7a7db93ab2e1292488824a0096cc4f9532356" to 35_869_800L),
        "es_ES-miro-high-int8" to
            ("412fffeb1e02ef6356c31d85f7f2639f66f1f82fe23117f225c374097a96e4c1" to 21_273_088L),
        "es_ES-miro-high" to
            ("15c7593c9e6eed29b48df983708672091c6ce3556485f351c2eb917cf3e5c2db" to 67_162_898L),
        "es_ES-sharvard-medium-fp16" to
            ("72bca80bba7ab78e3a49d97393840e2452f2b7c42370e9f1d5b0762b70b911ee" to 41_936_560L),
        "es_ES-sharvard-medium-int8" to
            ("bf5507cbdedea650365bd6175b3164a8ecca5847533ddf97afcba9d76ea599d1" to 23_477_120L),
        "es_ES-sharvard-medium" to
            ("b30a7a83df0518f0ee1c7039506648cade99f1f9b498fc49ed2ced2e2536bb5a" to 80_318_184L),
        "es_MX-ald-medium-fp16" to
            ("d3c7fb175f06d40595a135140af17f8ca553001ec35bda256977405a39879ad4" to 35_908_235L),
        "es_MX-ald-medium-int8" to
            ("447e82d080719409db08e54a4b6eec2e4b6ba850b98dcaf09d3fc67bf30ff692" to 21_283_187L),
        "es_MX-ald-medium" to
            ("c60cf7bc853eb01a875fba0756523fecf9d9f46c763b19785d223fc981fb4fb6" to 67_196_497L),
        "es_MX-claude-high-fp16" to
            ("0cd86b81d1dfb40babb0d7f2c821451a7d661f825ab16a023a6e79d653e206cf" to 35_879_528L),
        "es_MX-claude-high-int8" to
            ("0f9fc9c07d2e17bdc0f5f33a657addae92085da85704cb86a861e59d32f3bbfa" to 21_216_685L),
        "es_MX-claude-high" to
            ("ec33fb689c248fe64810aab564cba97babf0f506672cfd404928d46e751a4721" to 67_207_890L),
    )

    private val mirrorsVerificados = mapOf(
        "es-glados-medium" to 81_123_820L,
        "es_AR-daniela-high" to 131_854_267L,
        "es_ES-carlfm-x_low" to 46_131_805L,
        "es_ES-davefx-medium" to 81_203_135L,
        "es_ES-glados-medium" to 81_123_820L,
        "es_ES-miro-high" to 81_156_603L,
        "es_ES-sharvard-medium" to 94_735_673L,
        "es_MX-ald-medium" to 81_203_240L,
        "es_MX-claude-high" to 81_125_851L,
    )
}
