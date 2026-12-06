package com.artur282.aurea.lector

import com.artur282.aurea.core.model.ChapterSidecar
import com.artur282.aurea.core.model.SidecarUtterance
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** Tramos de audio por párrafo: agrupación del sidecar y párrafo activo. */
class TramosDeParrafoTest {

    @Test
    fun `agrupa las frases de cada parrafo en su tramo`() {
        val sidecar = ChapterSidecar(
            chapter = 0,
            durationMs = 5000,
            voice = "voz",
            utterances = listOf(
                frase(0, 0, 0, 1000),
                frase(1, 0, 1000, 2500),
                frase(2, 1, 2500, 4000),
            ),
        ).toJson()

        assertEquals(
            listOf(TramoParrafo(0, 0, 2500), TramoParrafo(1, 2500, 4000)),
            tramosDelSidecar(sidecar),
        )
    }

    @Test
    fun `el parrafo activo sigue la posicion del audio`() {
        val tramos = listOf(TramoParrafo(0, 0, 2500), TramoParrafo(1, 2500, 4000))

        assertEquals(0, parrafoEnMs(tramos, 0))
        assertEquals(0, parrafoEnMs(tramos, 2499))
        assertEquals(1, parrafoEnMs(tramos, 2500))
        assertEquals(1, parrafoEnMs(tramos, 3999))
        assertEquals(1, parrafoEnMs(tramos, 9999))
    }

    @Test
    fun `antes del primer tramo resalta el primer parrafo`() {
        val tramos = listOf(TramoParrafo(3, 120, 900))

        assertEquals(3, parrafoEnMs(tramos, 0))
        assertEquals(3, parrafoEnMs(tramos, 150))
    }

    @Test
    fun `sin tramos no hay parrafo activo`() {
        assertNull(parrafoEnMs(emptyList(), 500))
    }

    @Test
    fun `un sidecar sin frases no produce tramos`() {
        val vacio = ChapterSidecar(chapter = 0, durationMs = 0, voice = "voz", utterances = emptyList())

        assertEquals(emptyList<TramoParrafo>(), tramosDelSidecar(vacio.toJson()))
    }

    private fun frase(index: Int, parrafo: Int, start: Long, end: Long) = SidecarUtterance(
        index = index,
        paragraphIndex = parrafo,
        startMs = start,
        endMs = end,
        text = "frase " + index,
        charStart = 0,
        charEnd = 1,
    )
}
