package com.artur282.aurea.voz.preview

import com.artur282.aurea.lector.CapituloDeLectura
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Contrato de [SeleccionDeMuestra]: primeras frases completas del primer
 * capítulo, sin vacías, sin separadores y sin recortar palabras.
 */
class SeleccionDeMuestraTest {

    @Test
    fun `toma las primeras tres frases no vacias en orden de lectura`() {
        val capitulo = capitulo(
            "",
            "   ",
            "Primera frase. Segunda frase. Tercera frase. Cuarta frase.",
            "Quinta frase.",
        )

        assertEquals(
            listOf("Primera frase.", "Segunda frase.", "Tercera frase."),
            SeleccionDeMuestra.frases(capitulo),
        )
    }

    @Test
    fun `una frase sin puntuacion final no se recorta`() {
        val frase = "Una frase larga, con comas, que no debe perder ni una sola palabra"

        assertEquals(listOf(frase), SeleccionDeMuestra.frases(capitulo(frase)))
    }

    @Test
    fun `los separadores sin letras ni digitos no cuentan como frases`() {
        val capitulo = capitulo("***", "—", "Primera.", "Segunda.")

        assertEquals(listOf("Primera.", "Segunda."), SeleccionDeMuestra.frases(capitulo))
    }

    @Test
    fun `devuelve las dos frases disponibles si el capitulo solo tiene dos`() {
        assertEquals(
            listOf("Primera.", "Segunda."),
            SeleccionDeMuestra.frases(capitulo("Primera. Segunda.")),
        )
    }

    @Test
    fun `sin capitulo no hay muestra`() {
        assertTrue(SeleccionDeMuestra.frases(null).isEmpty())
    }

    @Test
    fun `normaliza antes de segmentar como la conversion`() {
        assertEquals(
            listOf("Quedan mil páginas."),
            SeleccionDeMuestra.frases(capitulo("Quedan 1.000 páginas.")),
        )
    }

    private fun capitulo(vararg parrafos: String) = CapituloDeLectura(
        index = 0,
        title = "Uno",
        paragraphs = parrafos.toList(),
    )
}
