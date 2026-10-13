package com.artur282.audilibros.biblioteca

import com.artur282.audilibros.data.ProgressEntity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * Etiqueta de la tarjeta del carrusel: capítulo y porcentaje del capítulo
 * cuando se conoce su duración (lámina `biblioteca_audilibros`), tiempo exacto
 * como respaldo y «Terminado» para un libro escuchado del todo.
 */
class CarruselContinuarTest {

    @Test
    fun `sin progreso no hay etiqueta`() {
        assertNull(etiquetaContinuar(progress = null, chapterDurationMs = null))
    }

    @Test
    fun `con duracion muestra capitulo y porcentaje`() {
        assertEquals(
            "Cap. 2 · 13 %",
            etiquetaContinuar(progreso(positionMs = 65_000), chapterDurationMs = 500_000),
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
            ),
        )
    }

    @Test
    fun `el porcentaje se recorta a cien`() {
        assertEquals(
            "Cap. 2 · 100 %",
            etiquetaContinuar(progreso(positionMs = 900_000), chapterDurationMs = 500_000),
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
