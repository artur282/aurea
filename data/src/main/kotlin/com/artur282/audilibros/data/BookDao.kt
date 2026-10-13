package com.artur282.audilibros.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.RawQuery
import androidx.room.Transaction
import androidx.room.Update
import androidx.sqlite.db.SupportSQLiteQuery
import kotlinx.coroutines.flow.Flow

/**
 * Acceso a los libros de la biblioteca (ARQUITECTURA.md §10).
 *
 * La biblioteca se consulta con [observeLibrary] (`@RawQuery` construido por
 * [LibraryQuery]): Room reejecuta el SQL con cada cambio de `books`,
 * `chapters`, `conversion_jobs` o `progress`, y el ViewModel sólo cambia de
 * consulta. Las escrituras son sentencias dirigidas por `id`, no filas
 * completas, para que dos pantallas no puedan pisarse campos entre sí.
 */
@Dao
abstract class BookDao {

    /** Filas de biblioteca ordenadas/filtradas/buscadas por SQL. */
    @RawQuery(
        observedEntities = [
            BookEntity::class,
            ChapterEntity::class,
            ConversionJobEntity::class,
            ProgressEntity::class,
        ],
    )
    abstract fun observeLibrary(query: SupportSQLiteQuery): Flow<List<LibraryRow>>

    @Query("SELECT * FROM books WHERE id = :bookId")
    abstract fun observe(bookId: String): Flow<BookEntity?>

    @Query("SELECT * FROM books WHERE id = :bookId")
    abstract suspend fun find(bookId: String): BookEntity?

    /** Todos los libros; la reconciliación legacy los revisa uno a uno. */
    @Query("SELECT * FROM books")
    abstract suspend fun all(): List<BookEntity>

    /** Escritura de todos los campos de una fila existente, sin tocar hijos. */
    @Update
    abstract suspend fun update(book: BookEntity): Int

    /** Alta del libro; si ya existe (mismo SHA-256) no lo pisa. */
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    abstract suspend fun insert(book: BookEntity)

    /** Alta de capítulos; los ya existentes se dejan intactos. */
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    abstract suspend fun insertChapters(chapters: List<ChapterEntity>)

    /** Alta atómica de un libro importado con sus capítulos. */
    @Transaction
    open suspend fun insertImported(book: BookEntity, chapters: List<ChapterEntity>) {
        insert(book)
        insertChapters(chapters)
    }

    @Query(
        """
        UPDATE books
        SET title = :title, author = :author, series = :series,
            seriesIndex = :seriesIndex, language = :language
        WHERE id = :bookId
        """,
    )
    abstract suspend fun updateMetadata(
        bookId: String,
        title: String,
        author: String?,
        series: String?,
        seriesIndex: Int?,
        language: String?,
    ): Int

    /**
     * Reemplaza sólo lo que pertenece a la importación. No toca `favorite`,
     * `pinned`, `voiceId`, `addedAt` ni `lastOpenedAt`: sobrescribir un libro
     * no puede perder preferencias ni progreso.
     */
    @Query(
        """
        UPDATE books
        SET title = :title, author = :author, series = :series,
            seriesIndex = :seriesIndex, language = :language, format = :format,
            sourcePath = :sourcePath, coverPath = :coverPath, status = :status
        WHERE id = :bookId
        """,
    )
    abstract suspend fun updateImported(
        bookId: String,
        title: String,
        author: String?,
        series: String?,
        seriesIndex: Int?,
        language: String?,
        format: BookFormat?,
        sourcePath: String,
        coverPath: String?,
        status: BookStatus,
    ): Int

    /** Actualiza lo importado y añade los capítulos nuevos, en una transacción. */
    @Transaction
    open suspend fun overwriteImported(book: BookEntity, chapters: List<ChapterEntity>) {
        updateImported(
            bookId = book.id,
            title = book.title,
            author = book.author,
            series = book.series,
            seriesIndex = book.seriesIndex,
            language = book.language,
            format = book.format,
            sourcePath = book.sourcePath,
            coverPath = book.coverPath,
            status = book.status,
        )
        insertChapters(chapters)
    }

    @Query("UPDATE books SET favorite = :favorite WHERE id = :bookId")
    abstract suspend fun setFavorite(bookId: String, favorite: Boolean): Int

    @Query("UPDATE books SET pinned = :pinned WHERE id = :bookId")
    abstract suspend fun setPinned(bookId: String, pinned: Boolean): Int

    @Query("UPDATE books SET voiceId = :voiceId WHERE id = :bookId")
    abstract suspend fun setVoiceId(bookId: String, voiceId: String?): Int

    @Query("UPDATE books SET lastOpenedAt = :now WHERE id = :bookId")
    abstract suspend fun touchLastOpened(bookId: String, now: Long): Int

    /** Borra el libro; las FK `CASCADE` limpian capítulos, cola y progreso. */
    @Query("DELETE FROM books WHERE id = :bookId")
    abstract suspend fun delete(bookId: String)

    @Query("UPDATE OR IGNORE chapters SET bookId = :to WHERE bookId = :from")
    protected abstract suspend fun moveChapters(from: String, to: String)

    @Query("UPDATE OR IGNORE conversion_jobs SET bookId = :to WHERE bookId = :from")
    protected abstract suspend fun moveConversionJobs(from: String, to: String)

    @Query("UPDATE OR IGNORE progress SET bookId = :to WHERE bookId = :from")
    protected abstract suspend fun moveProgress(from: String, to: String)

    @Query("UPDATE bookmarks SET bookId = :to WHERE bookId = :from")
    protected abstract suspend fun moveBookmarks(from: String, to: String)

    @Query("UPDATE OR IGNORE book_collections SET bookId = :to WHERE bookId = :from")
    protected abstract suspend fun moveBookCollections(from: String, to: String)

    @Query("UPDATE OR IGNORE book_tags SET bookId = :to WHERE bookId = :from")
    protected abstract suspend fun moveBookTags(from: String, to: String)

    @Query("UPDATE listening_sessions SET bookId = :to WHERE bookId = :from")
    protected abstract suspend fun moveListeningSessions(from: String, to: String)

    /**
     * Absorbe la fila [legacyId] en [merged] en una transacción: la fila
     * canónica se crea o actualiza, los hijos se mueven —los que chocan con una
     * fila canónica ya existente se descartan— y el libro legacy se borra con su
     * `CASCADE`. Así un duplicado nunca deja huérfanos jobs, capítulos, progreso
     * ni marcadores.
     */
    @Transaction
    open suspend fun absorbLegacy(merged: BookEntity, legacyId: String) {
        insert(merged)
        update(merged)
        moveChapters(legacyId, merged.id)
        moveConversionJobs(legacyId, merged.id)
        moveProgress(legacyId, merged.id)
        moveBookmarks(legacyId, merged.id)
        moveBookCollections(legacyId, merged.id)
        moveBookTags(legacyId, merged.id)
        moveListeningSessions(legacyId, merged.id)
        delete(legacyId)
    }
}
