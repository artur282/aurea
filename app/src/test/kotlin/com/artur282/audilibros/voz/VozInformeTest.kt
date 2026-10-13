package com.artur282.audilibros.voz

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * Pruebas JVM del resumen de la lectura: la línea debe ser estable porque el
 * runbook del S23 la busca literalmente en `adb logcat` y en
 * `filesDir/voice-report.txt`.
 */
class VozInformeTest {

    @Test
    fun `el resumen usa el formato estable TOTAL`() {
        val terminado = UiState.Terminado(
            frases = 9,
            audioMs = 61_234,
            maxGapMs = 12,
            underruns = 1,
        )

        assertEquals(
            "TOTAL frases=9 audio_ms=61234 max_gap_ms=12 underruns=1",
            formatoTotal(terminado),
        )
    }
}
