package com.artur282.aurea.tts

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

/** Forma de los ids persistidos: paquete:sid (Kokoro) y paquete (VITS/Piper). */
class VoiceIdTest {

    @Test
    fun `un id sin sufijo es el paquete VITS con hablante cero`() {
        assertEquals(
            VoiceId("vits-piper-es_ES-davefx-medium-int8", TtsConfig.VITS_SPEAKER_ID),
            VoiceId.parse("vits-piper-es_ES-davefx-medium-int8"),
        )
    }

    @Test
    fun `un id con sufijo conserva el hablante Kokoro`() {
        assertEquals(
            VoiceId("kokoro-int8-multi-lang-v1_0", 28),
            VoiceId.parse("kokoro-int8-multi-lang-v1_0:28"),
        )
        assertEquals(
            VoiceId("kokoro-int8-multi-lang-v1_0", 53),
            VoiceId.parse("kokoro-int8-multi-lang-v1_0:53"),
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
