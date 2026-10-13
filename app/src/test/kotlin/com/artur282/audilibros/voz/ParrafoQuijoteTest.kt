package com.artur282.audilibros.voz

import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Guarda JVM del criterio de los 60 s: el párrafo fijo (1669 caracteres, 10
 * frases tras normalizar y segmentar) debe superar el mínimo que garantiza la
 * duración a la velocidad medida con la voz por defecto (~20,6 caracteres/s).
 */
class ParrafoQuijoteTest {

    @Test
    fun `el parrafo fijo supera los caracteres que garantizan mas de 60 s`() {
        assertTrue(
            "El párrafo tiene ${PARRAFO_QUIJOTE.length} caracteres; se exigen " +
                "al menos $MIN_CHARS para superar los 60 s de audio",
            PARRAFO_QUIJOTE.length >= MIN_CHARS,
        )
    }

    private companion object {
        const val MIN_CHARS = 1_400
    }
}
