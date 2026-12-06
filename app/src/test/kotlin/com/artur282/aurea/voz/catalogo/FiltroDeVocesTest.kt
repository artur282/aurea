package com.artur282.aurea.voz.catalogo

import com.artur282.aurea.tts.KokoroSpanishVoices
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Reglas de búsqueda del catálogo: 3 Kokoro con paquete compartido y 7 Piper. */
class FiltroDeVocesTest {

    @Test
    fun `sin criterios devuelve todas las voces en orden`() {
        val filtro = FiltroDeVoces()

        assertFalse(filtro.activo)
        assertEquals(VocesRemotas.TODAS, filtro.aplicar(VocesRemotas.TODAS))
        assertEquals(10, VocesRemotas.TODAS.size)
    }

    @Test
    fun `un texto en blanco no filtra`() {
        assertFalse(FiltroDeVoces(texto = "   ").activo)
        assertEquals(10, FiltroDeVoces(texto = "   ").aplicar(VocesRemotas.TODAS).size)
    }

    @Test
    fun `busca por nombre sin distinguir mayusculas ni acentos`() {
        val filtro = FiltroDeVoces(texto = "DORA")

        assertTrue(filtro.activo)
        assertEquals(
            listOf(KokoroSpanishVoices.idFor(KokoroSpanishVoices.PACKAGE_ID, 28)),
            filtro.aplicar(VocesRemotas.TODAS).map { it.id },
        )
    }

    @Test
    fun `busca por idioma`() {
        assertEquals(10, FiltroDeVoces(texto = "es").aplicar(VocesRemotas.TODAS).size)
        assertEquals(5, FiltroDeVoces(texto = "es-ES").aplicar(VocesRemotas.TODAS).size)
    }

    @Test
    fun `busca por el id del hablante`() {
        assertEquals(
            listOf(KokoroSpanishVoices.idFor(KokoroSpanishVoices.PACKAGE_ID, 53)),
            FiltroDeVoces(texto = "em_santa").aplicar(VocesRemotas.TODAS).map { it.id },
        )
    }

    @Test
    fun `busca una voz Piper por su id de asset`() {
        assertEquals(
            listOf("vits-piper-es_ES-davefx-medium-int8"),
            FiltroDeVoces(texto = "davefx").aplicar(VocesRemotas.TODAS).map { it.id },
        )
    }

    @Test
    fun `filtra por genero`() {
        assertEquals(1, FiltroDeVoces(genero = GeneroDeVoz.MUJER).aplicar(VocesRemotas.TODAS).size)
        assertEquals(4, FiltroDeVoces(genero = GeneroDeVoz.HOMBRE).aplicar(VocesRemotas.TODAS).size)
        assertEquals(5, FiltroDeVoces(genero = GeneroDeVoz.SIN_DATO).aplicar(VocesRemotas.TODAS).size)
    }

    @Test
    fun `filtra por pais`() {
        assertEquals(8, FiltroDeVoces(pais = "es-ES").aplicar(VocesRemotas.TODAS).size)
        assertEquals(2, FiltroDeVoces(pais = "es-MX").aplicar(VocesRemotas.TODAS).size)
        assertTrue(FiltroDeVoces(pais = "es-AR").aplicar(VocesRemotas.TODAS).isEmpty())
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
