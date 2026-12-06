package com.artur282.aurea.data

import androidx.room.Embedded

/** Criterio de orden de la biblioteca, resuelto por SQL. */
enum class BookSort {
    RECENT,
    AUTHOR,
    SERIES,
    TITLE,
}

/** Chip de filtro de la biblioteca, resuelto por SQL. */
enum class LibraryFilter {
    /** Sin filtro. */
    TODOS,

    /** Anclados por el usuario: se quedan fuera del desalojo de caché. */
    ANCLADOS,

    /** Algún capítulo convirtiéndose ahora mismo. */
    CONVIRTIENDO,

    /** La conversión no ha empezado: ni terminó ni corre nada (los `PENDING` cuentan). */
    SIN_CONVERTIR,

    /** Todos los capítulos tienen audio y no queda nada pendiente. */
    LISTO,

    /** Hay progreso completado: el libro se terminó de escuchar. */
    ESCUCHADOS,

    /** Empezado y sin terminar: tiene progreso y no está completado. */
    EN_CURSO,

    /** Tiene audio listo y nunca se abrió: no hay fila de progreso. */
    POR_EMPEZAR,

    /** El libro se terminó de escuchar (la misma verdad que [ESCUCHADOS]). */
    TERMINADOS,

    /** Marcados como favoritos. */
    FAVORITOS,
}

/**
 * Una fila de la biblioteca: el libro y lo que la UI necesita para el badge,
 * calculado en la propia consulta (nada se ordena ni se agrega en memoria).
 *
 * @property runningProgress porcentaje del trabajo en curso, `null` si no hay
 *   ninguno: `doneChapters == totalChapters` con `runningProgress == null`
 *   significa listo.
 * @property doneChapters capítulos con audio publicado.
 * @property totalChapters capítulos conocidos del libro.
 * @property progress punto de reanudación del libro, `null` si nunca se
 *   escuchó. Es la verdad del carrusel «Continuar escuchando» (capítulo,
 *   posición y `updatedAt`), embebida con prefijo para que una fila sin
 *   `progress` quede en `null` en vez de con campos inventados.
 * @property progressChapterDurationMs duración del capítulo del progreso, si
 *   ya se conoce; permite calcular el tiempo restante en el carrusel sin una
 *   segunda consulta.
 * @property progressChapterTitle título del capítulo del progreso, si el libro
 *   lo tiene; el carrusel lo usa como nombre del capítulo.
 */
data class LibraryRow(
    @Embedded val book: BookEntity,
    val runningProgress: Int?,
    val doneChapters: Int,
    val totalChapters: Int,
    @Embedded(prefix = "progress_") val progress: ProgressEntity? = null,
    val progressChapterDurationMs: Long? = null,
    val progressChapterTitle: String? = null,
)

/**
 * SQL de la biblioteca (ARQUITECTURA.md §10).
 *
 * Filtros y orden viven en la consulta para que Room invalide el `Flow` con
 * cada cambio de los trabajos o el progreso y la UI sólo cambie el SQL, nunca
 * recargue ni reordene listas en memoria. La búsqueda se embebe ya escapada:
 * `LIKE` con `ESCAPE '\'`, comodines `%`/`_` neutralizados y comillas simples
 * dobladas, de modo que el texto del usuario no puede alterar el SQL.
 */
object LibraryQuery {

    /** Consulta completa para `@RawQuery` de [BookDao.observeLibrary]. */
    fun sql(sort: BookSort, filter: LibraryFilter, query: String?): String {
        val conditions = buildList {
            filter.condition()?.let(::add)
            searchCondition(query)?.let(::add)
        }
        return buildString {
            append(PROJECTION)
            if (conditions.isNotEmpty()) {
                append("\nWHERE ").append(conditions.joinToString("\n  AND "))
            }
            // Los anclados van primero en cualquier criterio: anclar es una
            // preferencia de la biblioteca, no un orden que se pueda perder.
            append("\nORDER BY b.pinned DESC, ").append(sort.orderBy())
        }
    }

    private const val PROJECTION = """SELECT b.*,
  (SELECT MAX(j.progress) FROM conversion_jobs j
    WHERE j.bookId = b.id AND j.state = 'RUNNING') AS runningProgress,
  (SELECT COUNT(*) FROM conversion_jobs j
    WHERE j.bookId = b.id AND j.state = 'DONE') AS doneChapters,
  (SELECT COUNT(*) FROM chapters c WHERE c.bookId = b.id) AS totalChapters,
  p.bookId AS progress_bookId,
  p.chapterIndex AS progress_chapterIndex,
  p.sentenceIndex AS progress_sentenceIndex,
  p.positionMs AS progress_positionMs,
  p.updatedAt AS progress_updatedAt,
  p.completed AS progress_completed,
  (SELECT c.durationMs FROM chapters c
    WHERE c.bookId = b.id AND c."index" = p.chapterIndex) AS progressChapterDurationMs,
  pc.title AS progressChapterTitle
FROM books b
LEFT JOIN progress p ON p.bookId = b.id
LEFT JOIN chapters pc ON pc.bookId = b.id AND pc."index" = p.chapterIndex"""

    private fun LibraryFilter.condition(): String? = when (this) {
        LibraryFilter.TODOS -> null
        LibraryFilter.CONVIRTIENDO ->
            "EXISTS (SELECT 1 FROM conversion_jobs j " +
                "WHERE j.bookId = b.id AND j.state = 'RUNNING')"
        LibraryFilter.SIN_CONVERTIR ->
            "NOT EXISTS (SELECT 1 FROM conversion_jobs j " +
                "WHERE j.bookId = b.id AND j.state IN ('RUNNING', 'DONE'))"
        LibraryFilter.LISTO ->
            "EXISTS (SELECT 1 FROM conversion_jobs j " +
                "WHERE j.bookId = b.id AND j.state = 'DONE') AND " +
                "NOT EXISTS (SELECT 1 FROM conversion_jobs j " +
                "WHERE j.bookId = b.id AND j.state <> 'DONE')"
        LibraryFilter.ESCUCHADOS ->
            "EXISTS (SELECT 1 FROM progress p " +
                "WHERE p.bookId = b.id AND p.completed = 1)"
        LibraryFilter.EN_CURSO ->
            "EXISTS (SELECT 1 FROM progress p " +
                "WHERE p.bookId = b.id AND p.completed = 0)"
        LibraryFilter.POR_EMPEZAR ->
            "NOT EXISTS (SELECT 1 FROM progress p WHERE p.bookId = b.id) AND " +
                "EXISTS (SELECT 1 FROM conversion_jobs j " +
                "WHERE j.bookId = b.id AND j.state = 'DONE')"
        LibraryFilter.TERMINADOS ->
            "EXISTS (SELECT 1 FROM progress p " +
                "WHERE p.bookId = b.id AND p.completed = 1)"
        LibraryFilter.FAVORITOS -> "b.favorite = 1"
        LibraryFilter.ANCLADOS -> "b.pinned = 1"
    }

    private fun searchCondition(query: String?): String? {
        val term = query?.trim().orEmpty()
        if (term.isEmpty()) return null
        val pattern = "%${escapeLike(term)}%"
        return "(b.title LIKE '$pattern' ESCAPE '\\' OR " +
            "b.author LIKE '$pattern' ESCAPE '\\' OR " +
            "b.series LIKE '$pattern' ESCAPE '\\')"
    }

    private fun escapeLike(term: String): String =
        term.replace("\\", "\\\\")
            .replace("%", "\\%")
            .replace("_", "\\_")
            .replace("'", "''")

    private fun BookSort.orderBy(): String = when (this) {
        BookSort.RECENT -> "b.addedAt DESC, b.title COLLATE NOCASE ASC, b.id ASC"
        BookSort.AUTHOR -> "b.author COLLATE NOCASE ASC, b.title COLLATE NOCASE ASC, b.id ASC"
        BookSort.SERIES ->
            "b.series COLLATE NOCASE ASC, b.seriesIndex ASC, " +
                "b.title COLLATE NOCASE ASC, b.id ASC"
        BookSort.TITLE -> "b.title COLLATE NOCASE ASC, b.id ASC"
    }
}
