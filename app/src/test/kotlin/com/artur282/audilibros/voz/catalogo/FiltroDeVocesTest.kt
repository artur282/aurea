package com.artur282.audilibros.voz.catalogo

import com.artur282.audilibros.tts.KokoroSpanishVoices
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Reglas de búsqueda del catálogo Kokoro: 3 voces, un paquete compartido. */
class FiltroDeVocesTest {

    @Test
    fun `sin criterios devuelve las tres voces en orden`() {
        val filtro = FiltroDeVoces()

        assertFalse(filtro.activo)
        assertEquals(VocesRemotas.TODAS, filtro.aplicar(VocesRemotas.TODAS))
        assertEquals(3, VocesRemotas.TODAS.size)
    }

    @Test
    fun `un texto en blanco no filtra`() {
        assertFalse(FiltroDeVoces(texto = "   ").activo)
        assertEquals(3, FiltroDeVoces(texto = "   ").aplicar(VocesRemotas.TODAS).size)
    }

    @Test
    fun `busca por nombre sin distinguir mayusculas ni acentos`() {
        val filtro = FiltroDeVoces(texto = "DORA")

        assertTrue(filtro.activo)
        assertEquals(listOf(KokoroSpanishVoices.idFor(KokoroSpanishVoices.PACKAGE_ID, 28)), filtro.aplicar(VocesRemotas.TODAS).map { it.id })
    }

    @Test
    fun `busca por idioma`() {
        assertEquals(3, FiltroDeVoces(texto = "es").aplicar(VocesRemotas.TODAS).size)
    }

    @Test
    fun `busca por el id del hablante`() {
        assertEquals(
            listOf(KokoroSpanishVoices.idFor(KokoroSpanishVoices.PACKAGE_ID, 53)),
            FiltroDeVoces(texto = "em_santa").aplicar(VocesRemotas.TODAS).map { it.id },
        )
    }

    @Test
    fun `filtra por genero`() {
        assertEquals(1, FiltroDeVoces(genero = GeneroDeVoz.MUJER).aplicar(VocesRemotas.TODAS).size)
        assertEquals(2, FiltroDeVoces(genero = GeneroDeVoz.HOMBRE).aplicar(VocesRemotas.TODAS).size)
    }

    @Test
    fun `filtra por pais`() {
        assertEquals(3, FiltroDeVoces(pais = "es-ES").aplicar(VocesRemotas.TODAS).size)
        assertTrue(FiltroDeVoces(pais = "es-MX").aplicar(VocesRemotas.TODAS).isEmpty())
    }

    @Test
    fun `combina texto y genero con Y`() {
        val filtro = FiltroDeVoces(texto = "alex", genero = GeneroDeVoz.HOMBRE, pais = "es-ES")

        assertEquals(
            listOf(KokoroSpanishVoices.idFor(KokoroSpanishVoices.PACKAGE_ID, 29)),
            filtro.aplicar(VocesRemotas.TODAS).map { it.id },
        )
    }

    @Test
    fun `una combinacion imposible no devuelve nada`() {
        assertTrue(FiltroDeVoces(texto = "dora", genero = GeneroDeVoz.HOMBRE).aplicar(VocesRemotas.TODAS).isEmpty())
    }
}
