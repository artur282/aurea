package com.artur282.aurea.data

import androidx.sqlite.db.SimpleSQLiteQuery
import java.io.File
import kotlinx.coroutines.flow.Flow

/**
 * Un libro listo para dar de alta tras importarlo: el `id` ya es el SHA-256
 * del contenido y `sourcePath`/`coverPath` apuntan a las copias en
 * almacenamiento propio. Los metadatos opcionales son `null` cuando el fichero
 * no los declara; no se inventan cadenas vacías.
 */
data class NewBook(
    val id: String,
    val title: String,
    val author: String? = null,
    val series: String? = null,
    val seriesIndex: Int? = null,
    val language: String? = null,
    val format: BookFormat? = null,
    val sourcePath: String,
    val coverPath: String? = null,
    val status: BookStatus = BookStatus.IMPORTED,
    val chapters: List<NewChapter> = emptyList(),
)

/**
 * Un capítulo del alta: [charCount] puede ser 0 si el importador aún no lo
 * conoce y [ChapterEntity.durationMs] se rellenará al publicar el audio.
 */
data class NewChapter(
    val index: Int,
    val title: String? = null,
    val charCount: Int = 0,
    val durationMs: Long? = null,
)

/**
 * Campos editables de los metadatos. [title] es obligatorio; el resto se
 * reemplaza tal cual, así que `null` limpia el campo (no significa "no
 * cambiar").
 */
data class MetadataPatch(
    val title: String,
    val author: String? = null,
    val series: String? = null,
    val seriesIndex: Int? = null,
    val language: String? = null,
)

/** Cómo resolvió [BookRepository.importOrReuse] una importación. */
enum class ImportResolution {
    /** No existía: se insertó la fila canónica. */
    INSERTED,

    /** Ya existía el SHA-256: se reutilizó (o se sobrescribió su metadata). */
    REUSED,

    /** Existía una fila legacy del mismo contenido: se absorbió y reconcilió. */
    MERGED,
}

/**
 * Fachada de la biblioteca para la UI: construye las entidades del alta, sella
 * `addedAt` y traduce cada operación a una sentencia dirigida por `id`, de modo
 * que ninguna pantalla maneje filas completas.
 *
 * @param clock fuente de milisegundos epoch; inyectable para los tests.
 */
class BookRepository(
    private val dao: BookDao,
    private val clock: () -> Long = System::currentTimeMillis,
) {

    /**
     * Filas de biblioteca ordenadas, filtradas y buscadas por SQL. Cambiar de
     * orden o de chip sólo cambia la consulta: la lista nunca se ordena aquí.
     */
    fun observeLibrary(
        sort: BookSort,
        filter: LibraryFilter,
        query: String?,
    ): Flow<List<LibraryRow>> =
        dao.observeLibrary(SimpleSQLiteQuery(LibraryQuery.sql(sort, filter, query)))

    fun observe(bookId: String): Flow<BookEntity?> = dao.observe(bookId)

    suspend fun find(bookId: String): BookEntity? = dao.find(bookId)

    /** Todos los libros; la reconciliación legacy los revisa uno a uno. */
    suspend fun all(): List<BookEntity> = dao.all()

    /**
     * Da de alta [book] con identidad canónica:
     * - si el SHA-256 ya existe, reutiliza la fila (rellena capítulos que
     *   faltaran; con [overwrite] reemplaza además los metadatos importados);
     * - si existe una fila legacy con el mismo título y tamaño de origen, la
     *   absorbe (id canónico y trabajos reencolados) en vez de duplicarla;
     * - si no, inserta la fila nueva.
     */
    suspend fun importOrReuse(
        book: NewBook,
        contentSizeBytes: Long,
        overwrite: Boolean,
    ): ImportResolution {
        if (dao.find(book.id) != null) {
            if (overwrite) {
                dao.overwriteImported(
                    book.toEntity(addedAt = UNUSED_ADDED_AT),
                    book.chapters.map { it.toEntity(book.id) },
                )
            } else {
                dao.insertImported(
                    book.toEntity(addedAt = UNUSED_ADDED_AT),
                    book.chapters.map { it.toEntity(book.id) },
                )
            }
            return ImportResolution.REUSED
        }
        val legacy = findLegacyMatch(book, contentSizeBytes)
        if (legacy != null) {
            dao.absorbLegacy(
                merged = BookMerge.absorbImported(
                    legacy = legacy,
                    imported = book,
                    preferImportedMetadata = overwrite,
                ),
                legacyId = legacy.id,
            )
            return ImportResolution.MERGED
        }
        dao.insertImported(
            book.toEntity(addedAt = clock()),
            book.chapters.map { it.toEntity(book.id) },
        )
        return ImportResolution.INSERTED
    }

    /**
     * Fila legacy cuyo título normalizado y tamaño de origen coinciden con la
     * importación. `null` si no hay un match seguro.
     */
    suspend fun findLegacyMatch(book: NewBook, contentSizeBytes: Long): BookEntity? {
        val legacyId = BookIdentity.findLegacyMatch(
            title = book.title,
            contentSizeBytes = contentSizeBytes,
            candidates = legacyCandidates(),
        ) ?: return null
        return dao.find(legacyId)
    }

    /**
     * Reconciliación de arranque: cada fila con id legacy se reescribe con el
     * SHA-256 de su origen copiado. Si ya existe la fila canónica, se fusionan
     * conservando preferencias e historia. Devuelve cuántas absorbió.
     *
     * Es idempotente: una vez canónicas, las filas no se vuelven a tocar.
     */
    suspend fun reconcileLegacyBooks(): Int {
        var absorbed = 0
        dao.all().filter { !BookIdentity.isCanonical(it.id) }.forEach { legacy ->
            val hash = sourceHash(legacy.sourcePath) ?: return@forEach
            val canonical = dao.find(hash)
            val merged = canonical?.let { BookMerge.mergeRows(it, legacy) } ?: legacy.copy(id = hash)
            dao.absorbLegacy(merged, legacyId = legacy.id)
            absorbed++
        }
        return absorbed
    }

    private suspend fun legacyCandidates(): List<BookIdentity.Candidate> =
        dao.all().filter { !BookIdentity.isCanonical(it.id) }.map { book ->
            BookIdentity.Candidate(
                id = book.id,
                title = book.title,
                sourceSizeBytes = sourceSizeOf(book.sourcePath),
            )
        }

    private fun sourceSizeOf(path: String): Long? =
        path.takeIf { it.isNotBlank() }?.let { candidate ->
            File(candidate).takeIf { it.isFile }?.length()
        }

    private fun sourceHash(path: String): String? =
        path.takeIf { it.isNotBlank() }?.let { BookIdentity.of(File(it)) }

    /** Alta atómica del libro con sus capítulos; reimportar no pisa nada. */
    suspend fun insertImported(book: NewBook) {
        dao.insertImported(
            book.toEntity(addedAt = clock()),
            book.chapters.map { it.toEntity(book.id) },
        )
    }

    /**
     * Reimportación con sobrescritura: reemplaza metadatos, origen, portada,
     * estado y capítulos nuevos sin borrar la conversión ni el progreso. No
     * toca `favorite`, `pinned`, `voiceId`, `addedAt` ni `lastOpenedAt`.
     */
    suspend fun overwriteImported(book: NewBook) {
        dao.overwriteImported(
            book.toEntity(addedAt = UNUSED_ADDED_AT),
            book.chapters.map { it.toEntity(book.id) },
        )
    }

    /** Reemplaza los metadatos editables; devuelve 0 si el libro no existe. */
    suspend fun updateMetadata(bookId: String, patch: MetadataPatch): Int =
        dao.updateMetadata(
            bookId = bookId,
            title = patch.title,
            author = patch.author,
            series = patch.series,
            seriesIndex = patch.seriesIndex,
            language = patch.language,
        )

    suspend fun setFavorite(bookId: String, favorite: Boolean): Int =
        dao.setFavorite(bookId, favorite)

    suspend fun setPinned(bookId: String, pinned: Boolean): Int =
        dao.setPinned(bookId, pinned)

    /** Asigna la voz del libro (o la quita con `null`); es una FK a `voices`. */
    suspend fun setVoiceId(bookId: String, voiceId: String?): Int =
        dao.setVoiceId(bookId, voiceId)

    /** Marca el libro como abierto ahora mismo (carrusel «Continuar»). */
    suspend fun touchLastOpened(bookId: String): Int =
        dao.touchLastOpened(bookId, clock())

    /** Borra el libro y, por `CASCADE`, capítulos, cola, progreso y marcadores. */
    suspend fun delete(bookId: String) = dao.delete(bookId)

    private companion object {
        /** `addedAt` no lo escribe la sobrescritura; solo rellena la entidad. */
        const val UNUSED_ADDED_AT = 0L
    }
}

private fun NewBook.toEntity(addedAt: Long): BookEntity = BookEntity(
    id = id,
    title = title,
    author = author,
    series = series,
    seriesIndex = seriesIndex,
    language = language,
    format = format,
    sourcePath = sourcePath,
    coverPath = coverPath,
    status = status,
    addedAt = addedAt,
)

private fun NewChapter.toEntity(bookId: String): ChapterEntity = ChapterEntity(
    bookId = bookId,
    index = index,
    title = title,
    charCount = charCount,
    durationMs = durationMs,
)
