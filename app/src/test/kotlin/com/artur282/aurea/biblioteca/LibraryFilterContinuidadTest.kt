package com.artur282.aurea.biblioteca

import com.artur282.aurea.data.BookSort
import com.artur282.aurea.data.LibraryFilter
import com.artur282.aurea.data.LibraryQuery
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Filtros de continuidad (S8): SQL puro de [LibraryQuery] y etiquetas de los
 * chips, sin tocar la base de datos. Los existentes conservan su texto.
 */
class LibraryFilterContinuidadTest {

    @Test
    fun `la proyeccion trae el titulo del capitulo del progreso`() {
        val sql = LibraryQuery.sql(BookSort.RECENT, LibraryFilter.TODOS, null)
            .replace(Regex("\\s+"), " ")

        assertTrue(
            sql.contains(
                "LEFT JOIN chapters pc ON pc.bookId = b.id " +
                    "AND pc.\"index\" = p.chapterIndex",
            ),
        )
        assertTrue(sql.contains("pc.title AS progressChapterTitle"))
    }

    @Test
    fun `en curso exige progreso sin completar`() {
        val sql = LibraryQuery.sql(BookSort.RECENT, LibraryFilter.EN_CURSO, null)

        assertTrue(
            sql.contains(
                "EXISTS (SELECT 1 FROM progress p WHERE p.bookId = b.id AND p.completed = 0)",
            ),
        )
    }

    @Test
    fun `por empezar exige audio listo y ningun progreso`() {
        val sql = LibraryQuery.sql(BookSort.RECENT, LibraryFilter.POR_EMPEZAR, null)

        assertTrue(
            sql.contains("NOT EXISTS (SELECT 1 FROM progress p WHERE p.bookId = b.id)"),
        )
        assertTrue(
            sql.contains(
                "EXISTS (SELECT 1 FROM conversion_jobs j " +
                    "WHERE j.bookId = b.id AND j.state = 'DONE')",
            ),
        )
    }

    @Test
    fun `terminados exige progreso completado`() {
        val sql = LibraryQuery.sql(BookSort.RECENT, LibraryFilter.TERMINADOS, null)

        assertTrue(
            sql.contains(
                "EXISTS (SELECT 1 FROM progress p WHERE p.bookId = b.id AND p.completed = 1)",
            ),
        )
    }

    @Test
    fun `los chips nuevos tienen su etiqueta`() {
        assertEquals("En curso", etiquetaDe(LibraryFilter.EN_CURSO))
        assertEquals("Por empezar", etiquetaDe(LibraryFilter.POR_EMPEZAR))
        assertEquals("Terminados", etiquetaDe(LibraryFilter.TERMINADOS))
    }

    @Test
    fun `los chips existentes conservan su etiqueta`() {
        assertEquals("Todos", etiquetaDe(LibraryFilter.TODOS))
        assertEquals("Convirtiendo", etiquetaDe(LibraryFilter.CONVIRTIENDO))
        assertEquals("Sin convertir", etiquetaDe(LibraryFilter.SIN_CONVERTIR))
        assertEquals("Listo", etiquetaDe(LibraryFilter.LISTO))
        assertEquals("Escuchados", etiquetaDe(LibraryFilter.ESCUCHADOS))
        assertEquals("Favoritos", etiquetaDe(LibraryFilter.FAVORITOS))
        assertEquals("Anclados", etiquetaDe(LibraryFilter.ANCLADOS))
    }
}
