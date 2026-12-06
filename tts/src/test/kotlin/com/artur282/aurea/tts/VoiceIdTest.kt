package com.artur282.aurea.tts

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

/** Forma de los ids persistidos: paquete y su variante explicita paquete:sid. */
class VoiceIdTest {

    @Test
    fun `un id sin sufijo es el paquete VITS con hablante cero`() {
        assertEquals(
            VoiceId("vits-piper-es_ES-davefx-medium-int8", TtsConfig.VITS_SPEAKER_ID),
            VoiceId.parse("vits-piper-es_ES-davefx-medium-int8"),
        )
    }

    @Test
    fun `un id con sufijo conserva el sid parseado`() {
        assertEquals(
            VoiceId("vits-piper-es_ES-davefx-medium-int8", 28),
            VoiceId.parse("vits-piper-es_ES-davefx-medium-int8:28"),
        )
    }

    @Test
    fun `accepta la forma explicita paquete dos puntos cero`() {
        assertEquals(
            VoiceId("vits-piper-es_MX-ald-medium-int8", 0),
            VoiceId.parse("vits-piper-es_MX-ald-medium-int8:0"),
        )
    }

    @Test
    fun `rechaza ids vacios o mal formados`() {
        listOf(
            "",
            ":28",
            "paquete:",
            "paquete:-1",
            "paquete:x",
            "paquete:1:2",
            " paquete",
            "paquete ",
        ).forEach { raw -> assertNull(VoiceId.parse(raw), "deberia rechazar «$raw»") }
    }
}
