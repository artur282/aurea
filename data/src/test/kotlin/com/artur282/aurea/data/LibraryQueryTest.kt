package com.artur282.aurea.data

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * SQL de [LibraryQuery] tal y como lo ejecuta Room: la proyección cruza el
 * libro con los trabajos de conversión y el progreso, los filtros usan `EXISTS`
 * y el orden sale en la propia consulta. Nada se ordena en memoria (eso lo
 * garantiza [BookRepositoryTest]).
 */
class LibraryQueryTest {

    @Test
    fun laProyeccionTraeElLibroLosConteosYElProgresoEnCurso() {
        val sql = LibraryQuery.sql(BookSort.RECENT, LibraryFilter.TODOS, null)

        assertTrue(sql.contains("FROM books b"))
        assertTrue(sql.contains("AS runningProgress"))
        assertTrue(sql.contains("AS doneChapters"))
        assertTrue(sql.contains("AS totalChapters"))
        assertTrue(sql.contains("FROM conversion_jobs j"))
        assertTrue(sql.contains("FROM chapters c"))
    }

    @Test
    fun laProyeccionEmbebeElProgresoConPrefijoParaPoderSerNull() {
        val sql = LibraryQuery.sql(BookSort.RECENT, LibraryFilter.TODOS, null)

        assertTrue(sql.contains("LEFT JOIN progress p ON p.bookId = b.id"))
        assertTrue(sql.contains("p.bookId AS progress_bookId"))
        assertTrue(sql.contains("p.chapterIndex AS progress_chapterIndex"))
        assertTrue(sql.contains("p.sentenceIndex AS progress_sentenceIndex"))
        assertTrue(sql.contains("p.positionMs AS progress_positionMs"))
        assertTrue(sql.contains("p.updatedAt AS progress_updatedAt"))
        assertTrue(sql.contains("p.completed AS progress_completed"))
    }

    @Test
    fun laProyeccionTraeLaDuracionDelCapituloDelProgresoParaElPorcentaje() {
        val sql = LibraryQuery.sql(BookSort.RECENT, LibraryFilter.TODOS, null)
            .replace(Regex("\\s+"), " ")

        assertTrue(
            sql.contains(
                "(SELECT c.durationMs FROM chapters c " +
                    "WHERE c.bookId = b.id AND c.\"index\" = p.chapterIndex) " +
                    "AS progressChapterDurationMs",
            ),
        )
    }

    @Test
    fun todosSinBusquedaNoLlevaWhere() {
        val sql = LibraryQuery.sql(BookSort.TITLE, LibraryFilter.TODOS, null)

        assertFalse(sql.contains("\nWHERE"))
    }

    @Test
    fun convirtiendoUsaExistsSobreLosTrabajosEnCurso() {
        val sql = LibraryQuery.sql(BookSort.RECENT, LibraryFilter.CONVIRTIENDO, null)

        assertTrue(
            sql.contains(
                "EXISTS (SELECT 1 FROM conversion_jobs j WHERE j.bookId = b.id AND j.state = 'RUNNING')",
            ),
        )
    }

    @Test
    fun sinConvertirExcluyeLosLibrosConLaConversionEmpezada() {
        val sql = LibraryQuery.sql(BookSort.RECENT, LibraryFilter.SIN_CONVERTIR, null)

        assertTrue(
            sql.contains(
                "NOT EXISTS (SELECT 1 FROM conversion_jobs j " +
                    "WHERE j.bookId = b.id AND j.state IN ('RUNNING', 'DONE'))",
            ),
        )
    }

    @Test
    fun listoExigeTodoConvertidoYNadaPendiente() {
        val sql = LibraryQuery.sql(BookSort.RECENT, LibraryFilter.LISTO, null)

        assertTrue(
            sql.contains(
                "EXISTS (SELECT 1 FROM conversion_jobs j WHERE j.bookId = b.id AND j.state = 'DONE')",
            ),
        )
        assertTrue(
            sql.contains(
                "NOT EXISTS (SELECT 1 FROM conversion_jobs j WHERE j.bookId = b.id AND j.state <> 'DONE')",
            ),
        )
    }

    @Test
    fun escuchadosUsaExistsSobreElProgresoCompletado() {
        val sql = LibraryQuery.sql(BookSort.RECENT, LibraryFilter.ESCUCHADOS, null)

        assertTrue(
            sql.contains("EXISTS (SELECT 1 FROM progress p WHERE p.bookId = b.id AND p.completed = 1)"),
        )
    }

    @Test
    fun favoritosFiltraPorLaColumnaFavorite() {
        val sql = LibraryQuery.sql(BookSort.RECENT, LibraryFilter.FAVORITOS, null)

        assertTrue(sql.contains("b.favorite = 1"))
    }

    @Test
    fun laBusquedaHaceLikeSobreTituloAutorYSerie() {
        val sql = LibraryQuery.sql(BookSort.RECENT, LibraryFilter.TODOS, "rayuela")

        assertTrue(sql.contains("b.title LIKE '%rayuela%' ESCAPE '\\'"))
        assertTrue(sql.contains("b.author LIKE '%rayuela%' ESCAPE '\\'"))
        assertTrue(sql.contains("b.series LIKE '%rayuela%' ESCAPE '\\'"))
    }

    @Test
    fun laBusquedaEscapaComodinesYComillasSimples() {
        val sql = LibraryQuery.sql(BookSort.RECENT, LibraryFilter.TODOS, "100%_d'Artagnan")

        assertTrue(sql.contains("'%100\\%\\_d''Artagnan%'"))
    }

    @Test
    fun unaBusquedaVaciaOEnBlancoSeIgnora() {
        assertFalse(LibraryQuery.sql(BookSort.RECENT, LibraryFilter.TODOS, "").contains("LIKE"))
        assertFalse(LibraryQuery.sql(BookSort.RECENT, LibraryFilter.TODOS, "   ").contains("\nWHERE"))
    }

    @Test
    fun filtroYBusquedaSeCombinanConAnd() {
        val sql = LibraryQuery.sql(BookSort.RECENT, LibraryFilter.FAVORITOS, "dune")

        assertTrue(sql.contains("WHERE b.favorite = 1"))
        assertTrue(sql.contains("AND (b.title LIKE"))
    }

    @Test
    fun cadaOrdenUsaSusColumnasEnLaConsulta() {
        assertTrue(LibraryQuery.sql(BookSort.RECENT, LibraryFilter.TODOS, null).contains("b.addedAt DESC"))
        assertTrue(LibraryQuery.sql(BookSort.AUTHOR, LibraryFilter.TODOS, null).contains("b.author COLLATE"))
        assertTrue(LibraryQuery.sql(BookSort.SERIES, LibraryFilter.TODOS, null).contains("b.series COLLATE"))
        assertTrue(LibraryQuery.sql(BookSort.TITLE, LibraryFilter.TODOS, null).contains("b.title COLLATE"))
    }

    @Test
    fun elOrdenPorSerieUsaElNumeroYDesempataPorTituloEId() {
        val sql = LibraryQuery.sql(BookSort.SERIES, LibraryFilter.TODOS, null)
            .replace(Regex("\\s+"), " ")

        assertTrue(
            sql.contains(
                "ORDER BY b.pinned DESC, b.series COLLATE NOCASE ASC, b.seriesIndex ASC, " +
                    "b.title COLLATE NOCASE ASC, b.id ASC",
            ),
        )
    }

    @Test
    fun losAncladosVanPrimeroEnCualquierOrden() {
        BookSort.entries.forEach { orden ->
            val sql = LibraryQuery.sql(orden, LibraryFilter.TODOS, null).replace(Regex("\\s+"), " ")
            assertTrue("Falta el prefijo de anclados en " + orden, sql.contains("ORDER BY b.pinned DESC, "))
        }
    }

    @Test
    fun ancladosFiltraPorLaColumnaPinned() {
        val sql = LibraryQuery.sql(BookSort.RECENT, LibraryFilter.ANCLADOS, null)

        assertTrue(sql.contains("b.pinned = 1"))
    }
}
