package com.artur282.audilibros.gutendex

import com.artur282.audilibros.core.online.LibroGutendex
import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * Contrato de la traducción de un [LibroGutendex] a la ficha: autores (como
 * mucho dos), temas (como mucho dos) y descargas con separador local.
 */
class FichaGutendexTest {

    @Test
    fun `los autores se unen y se queda con dos`() {
        assertEquals("Miguel de Cervantes Saavedra", autoresDe(LIBRO))
        assertEquals(
            "Miguel de Cervantes Saavedra, Anónimo",
            autoresDe(LIBRO.copy(autores = listOf("Miguel de Cervantes Saavedra", "Anónimo", "Otro"))),
        )
    }

    @Test
    fun `sin autores se declara que no hay`() {
        assertEquals("Autor sin declarar", autoresDe(LIBRO.copy(autores = emptyList())))
        assertEquals("Autor sin declarar", autoresDe(LIBRO.copy(autores = listOf(" "))))
    }

    @Test
    fun `los temas se unen y se queda con dos`() {
        assertEquals("Novela · Aventuras", temasDe(LIBRO))
        assertEquals(
            "Novela · Aventuras",
            temasDe(LIBRO.copy(temas = listOf("Novela", "Aventuras", "Caballería"))),
        )
    }

    @Test
    fun `sin temas no hay linea de temas`() {
        assertNull(temasDe(LIBRO.copy(temas = emptyList())))
    }

    @Test
    fun `las descargas usan el separador de miles local`() {
        val original = Locale.getDefault()
        try {
            Locale.setDefault(Locale.forLanguageTag("es-ES"))
            assertEquals("45.678", formatearDescargas(45678))
        } finally {
            Locale.setDefault(original)
        }
    }

    private companion object {
        val LIBRO = LibroGutendex(
            id = 2000,
            titulo = "Don Quijote de la Mancha",
            autores = listOf("Miguel de Cervantes Saavedra"),
            temas = listOf("Novela", "Aventuras"),
            idiomas = listOf("es"),
            descargas = 45678,
            epubUrl = "https://www.gutenberg.org/ebooks/2000.epub3.images",
            htmlUrl = null,
            txtUrl = null,
        )
    }
}
