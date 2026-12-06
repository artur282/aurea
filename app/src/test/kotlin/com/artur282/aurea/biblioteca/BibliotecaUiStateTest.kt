package com.artur282.aurea.biblioteca

import com.artur282.aurea.data.BookEntity
import com.artur282.aurea.data.LibraryRow
import com.artur282.aurea.data.ProgressEntity
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * La pantalla pinta el carrusel «Continuar escuchando» y la rejilla: el
 * carrusel es un atajo y la rejilla es la biblioteca entera, así que un libro
 * con progreso aparece en los dos y nunca desaparece de «Tus Documentos».
 */
class BibliotecaUiStateTest {

    @Test
    fun `un libro con progreso aparece en el carrusel y en la rejilla`() {
        val state = BibliotecaUiState(
            books = listOf(fila("a", conProgreso = true), fila("b", conProgreso = false)),
            loading = false,
        )

        assertEquals(listOf("a"), state.continuarEscuchando.map { it.book.id })
        assertEquals(listOf("a", "b"), state.rejilla.map { it.book.id })
    }

    @Test
    fun `sin progreso el carrusel queda vacio y la rejilla tiene todo`() {
        val state = BibliotecaUiState(
            books = listOf(fila("a", conProgreso = false), fila("b", conProgreso = false)),
            loading = false,
        )

        assertEquals(emptyList<LibraryRow>(), state.continuarEscuchando)
        assertEquals(listOf("a", "b"), state.rejilla.map { it.book.id })
    }

    private fun fila(id: String, conProgreso: Boolean) = LibraryRow(
        book = BookEntity(
            id = id,
            title = "Libro $id",
            sourcePath = "sources/$id.epub",
            addedAt = 1,
        ),
        runningProgress = null,
        doneChapters = 0,
        totalChapters = 1,
        progress = if (conProgreso) {
            ProgressEntity(
                bookId = id,
                chapterIndex = 0,
                sentenceIndex = 0,
                positionMs = 0,
                updatedAt = 1,
            )
        } else {
            null
        },
    )
}
