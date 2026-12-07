package com.artur282.aurea.tts.audio

import kotlin.test.Test
import kotlin.test.assertEquals

class OpusRatesTest {

    @Test
    fun unaVozDe16kSeQuedaEn16kSinRemuestreo() {
        assertEquals(16_000, OpusRates.preferredFor(16_000))
    }

    @Test
    fun unaVozDe22kSubeA24kYNoA48k() {
        assertEquals(24_000, OpusRates.preferredFor(22_050))
    }

    @Test
    fun unaVozDe44kOSuperiorUsaLaFrecuenciaMaxima() {
        assertEquals(48_000, OpusRates.preferredFor(44_100))
        assertEquals(48_000, OpusRates.preferredFor(48_000))
        assertEquals(48_000, OpusRates.preferredFor(96_000))
    }

    @Test
    fun unaVozChicaUsaLaMenorFrecuenciaQueLaCubra() {
        assertEquals(8_000, OpusRates.preferredFor(8_000))
        assertEquals(12_000, OpusRates.preferredFor(11_025))
    }
}
