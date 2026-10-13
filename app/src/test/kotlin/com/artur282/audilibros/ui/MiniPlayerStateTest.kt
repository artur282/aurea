package com.artur282.audilibros.ui

import com.artur282.audilibros.playback.PlayerUiState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * Estado derivado del mini-player: sólo existe con algo cargado en el
 * reproductor, y su etiqueta cae al título del capítulo si el libro aún no se
 * resolvió. La composición no hace esta cuenta.
 */
class MiniPlayerStateTest {

    @Test
    fun `sin medio cargado no hay mini-player`() {
        assertNull(estadoMiniPlayer(PlayerUiState(), bookTitle = "Ficciones"))
    }

    @Test
    fun `con medio cargado muestra el libro el capitulo y si suena`() {
        val estado = estadoMiniPlayer(
            PlayerUiState(
                bookId = "libro",
                chapterIndex = 2,
                title = "El Aleph",
                hasMedia = true,
                isPlaying = true,
            ),
            bookTitle = "Ficciones",
        )

        assertEquals("Ficciones", estado?.titulo)
        assertEquals("Capítulo 3 · El Aleph", estado?.subtitulo)
        assertEquals(true, estado?.isPlaying)
    }

    @Test
    fun `sin titulo de libro cae al titulo del capitulo`() {
        val estado = estadoMiniPlayer(
            PlayerUiState(
                bookId = "libro",
                chapterIndex = 0,
                title = "El Sur",
                hasMedia = true,
            ),
            bookTitle = null,
        )

        assertEquals("El Sur", estado?.titulo)
        assertEquals("Capítulo 1 · El Sur", estado?.subtitulo)
    }

    @Test
    fun `con duracion muestra el tiempo del capitulo`() {
        val estado = estadoMiniPlayer(
            PlayerUiState(
                bookId = "libro",
                chapterIndex = 2,
                title = "El Aleph",
                hasMedia = true,
                positionMs = 65_000L,
                durationMs = 300_000L,
            ),
            bookTitle = "Ficciones",
        )

        assertEquals("Capítulo 3 · 1:05 / 5:00", estado?.subtitulo)
    }
}
