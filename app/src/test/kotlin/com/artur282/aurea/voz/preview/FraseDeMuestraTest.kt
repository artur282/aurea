package com.artur282.aurea.voz.preview

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * Contrato de [FraseDeMuestra]: una sola frase, corta y con el nombre visible
 * de la voz, para que quien prueba sepa cuál está sonando.
 */
class FraseDeMuestraTest {

    @Test
    fun `nombrea la voz en una frase fija`() {
        assertEquals(
            "Hola, soy Kokoro · ef_dora. Así suena mi voz en tus audiolibros.",
            FraseDeMuestra.para("Kokoro · ef_dora"),
        )
    }

    @Test
    fun `recorta los espacios del nombre`() {
        assertEquals(
            "Hola, soy em_alex. Así suena mi voz en tus audiolibros.",
            FraseDeMuestra.para("  em_alex  "),
        )
    }

    @Test
    fun `un nombre vacio no deja un hueco en la frase`() {
        assertEquals(
            "Hola, soy esta voz. Así suena mi voz en tus audiolibros.",
            FraseDeMuestra.para("   "),
        )
    }
}
