package com.artur282.aurea.biblioteca

import com.artur282.aurea.data.ProgressEntity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * Etiqueta de la tarjeta del carrusel: capítulo y tiempo restante ajustado a la
 * velocidad de escucha (S7), tiempo exacto como respaldo cuando no se conoce la
 * duración y «Terminado» para un libro escuchado del todo.
 */
class CarruselContinuarTest {

    @Test
    fun `sin progreso no hay etiqueta`() {
        assertNull(etiquetaContinuar(progress = null, chapterDurationMs = null))
    }

    @Test
    fun `el tiempo restante se ajusta a la velocidad actual`() {
        // Quedan 17,5 min de audio real: a 1.25× se escuchan en 14 min.
        assertEquals(
            "14 min a 1.25×",
            etiquetaContinuar(
                progreso(positionMs = 2_550_000),
                chapterDurationMs = 3_600_000,
                velocidad = 1.25f,
            ),
        )
    }

    @Test
    fun `a media velocidad el restante se alarga`() {
        assertEquals(
            "20 min a 0.5×",
            etiquetaContinuar(
                progreso(positionMs = 0),
                chapterDurationMs = 600_000,
                velocidad = 0.5f,
            ),
        )
    }

    @Test
    fun `el restante se redondea hacia arriba al minuto`() {
        assertEquals(
            "3 min a 2×",
            etiquetaContinuar(
                progreso(positionMs = 0),
                chapterDurationMs = 300_000,
                velocidad = 2f,
            ),
        )
    }

    @Test
    fun `sin duracion conocida cae al tiempo exacto`() {
        assertEquals(
            "Capítulo 2 · 1:05",
            etiquetaContinuar(progreso(positionMs = 65_000), chapterDurationMs = null),
        )
    }

    @Test
    fun `un libro terminado lo dice`() {
        assertEquals(
            "Terminado",
            etiquetaContinuar(
                progreso(positionMs = 500_000, completed = true),
                chapterDurationMs = 500_000,
                velocidad = 2f,
            ),
        )
    }

    private fun progreso(positionMs: Long, completed: Boolean = false) = ProgressEntity(
        bookId = "libro",
        chapterIndex = 1,
        sentenceIndex = 3,
        positionMs = positionMs,
        updatedAt = 1L,
        completed = completed,
    )
}
