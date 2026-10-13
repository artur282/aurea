package com.artur282.audilibros.voz.catalogo

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Reglas puras de búsqueda y filtrado del catálogo en línea: texto por nombre,
 * idioma o id (sin acentos ni mayúsculas), género, país y combinaciones. Se
 * ejercitan contra el catálogo real para fijar los recuentos verificados.
 */
class FiltroDeVocesTest {

    @Test
    fun `sin criterios devuelve todas las voces en orden`() {
        val filtro = FiltroDeVoces()

        assertFalse(filtro.activo)
        assertEquals(VocesRemotas.TODAS, filtro.aplicar(VocesRemotas.TODAS))
    }

    @Test
    fun `un texto en blanco no filtra`() {
        val filtro = FiltroDeVoces(texto = "   ")

        assertFalse(filtro.activo)
        assertEquals(VocesRemotas.TODAS.size, filtro.aplicar(VocesRemotas.TODAS).size)
    }

    @Test
    fun `busca por nombre sin distinguir mayusculas ni acentos`() {
        val filtro = FiltroDeVoces(texto = "DÁNIELA")

        assertTrue(filtro.activo)
        val ids = filtro.aplicar(VocesRemotas.TODAS).map { it.id }
        assertEquals(
            listOf(
                "es_AR-daniela-high-fp16",
                "es_AR-daniela-high-int8",
                "es_AR-daniela-high",
            ),
            ids,
        )
    }

    @Test
    fun `busca por idioma`() {
        val filtro = FiltroDeVoces(texto = "es-MX")

        val ids = filtro.aplicar(VocesRemotas.TODAS).map { it.id }
        assertEquals(6, ids.size)
        assertTrue(ids.all { it.startsWith("es_MX-") })
    }

    @Test
    fun `busca tambien por el id exacto del asset`() {
        val filtro = FiltroDeVoces(texto = "mls_9972")

        assertEquals(
            listOf("es_ES-mls_9972-low"),
            filtro.aplicar(VocesRemotas.TODAS).map { it.id },
        )
    }

    @Test
    fun `filtra por genero`() {
        assertEquals(
            3,
            FiltroDeVoces(genero = GeneroDeVoz.MUJER).aplicar(VocesRemotas.TODAS).size,
        )
        assertEquals(
            6,
            FiltroDeVoces(genero = GeneroDeVoz.HOMBRE).aplicar(VocesRemotas.TODAS).size,
        )
        assertEquals(
            18,
            FiltroDeVoces(genero = GeneroDeVoz.SIN_DATO).aplicar(VocesRemotas.TODAS).size,
        )
    }

    @Test
    fun `filtra por pais`() {
        assertEquals(
            3,
            FiltroDeVoces(pais = "es-AR").aplicar(VocesRemotas.TODAS).size,
        )
        assertEquals(
            6,
            FiltroDeVoces(pais = "es-MX").aplicar(VocesRemotas.TODAS).size,
        )
        assertEquals(
            17,
            FiltroDeVoces(pais = "es-ES").aplicar(VocesRemotas.TODAS).size,
        )
    }

    @Test
    fun `combina texto, genero y pais con Y`() {
        val filtro = FiltroDeVoces(
            texto = "claude",
            genero = GeneroDeVoz.SIN_DATO,
            pais = "es-MX",
        )

        val ids = filtro.aplicar(VocesRemotas.TODAS).map { it.id }
        assertEquals(
            listOf(
                "es_MX-claude-high-fp16",
                "es_MX-claude-high-int8",
                "es_MX-claude-high",
            ),
            ids,
        )
    }

    @Test
    fun `una combinacion imposible no devuelve nada`() {
        val filtro = FiltroDeVoces(texto = "daniela", genero = GeneroDeVoz.HOMBRE)

        assertTrue(filtro.aplicar(VocesRemotas.TODAS).isEmpty())
    }
}
