package com.artur282.audilibros.conversion

import com.artur282.audilibros.core.epub.EpubReader
import com.artur282.audilibros.core.model.ExtractedChapter
import com.artur282.audilibros.data.BookFormat
import com.artur282.audilibros.data.BookIdentity
import com.artur282.audilibros.data.BookRepository
import com.artur282.audilibros.data.NewBook
import com.artur282.audilibros.data.NewChapter

/**
 * Un libro importado: su id estable y los capítulos dados de alta en la cola.
 *
 * @property chapterTitles título de cada capítulo (o `null`), en orden de
 *   lectura; su tamaño es el número de capítulos y sus posiciones son los
 *   índices que espera [ChapterSource.utterancesOf].
 */
data class ImportedBook(
    val bookId: String,
    val title: String,
    val author: String?,
    val chapterTitles: List<String?>,
) {
    /** Índices de capítulo, en orden de lectura. */
    val chapterIndices: List<Int> get() = chapterTitles.indices.toList()
}

/**
 * Alta de un EPUB en la cola de conversión (pantalla de depuración).
 *
 * Identifica el fichero por el SHA-256 de su contenido, lo copia a
 * `filesDir/sources/<bookId>.epub`, **registra el libro y sus capítulos** y da
 * de alta un trabajo por capítulo a través de [ConversionQueue.enqueueBook]
 * (que además arranca la cola). El registro es obligatorio desde la v2 del
 * esquema: `conversion_jobs.bookId` es una FK a `books` y encolar sin libro
 * padre falla. El id derivado del contenido hace la importación idempotente:
 * volver a elegir el mismo fichero reutiliza la fila y sus trabajos.
 *
 * La copia se escribe en `<bookId>.epub.part` y se renombra atómicamente
 * ([ConversionStorage.writeSource]), de modo que una muerte a mitad de
 * escritura no deja un EPUB truncado con el nombre definitivo. Al reimportar
 * sólo se salta la copia si el fichero existente tiene el tamaño esperado; en
 * caso contrario (copia truncada) se reescribe, así que reimportar repara el
 * origen de un libro que de otro modo fallaría capítulo a capítulo para
 * siempre.
 *
 * No persiste portada: este es el camino de depuración; la importación de la
 * biblioteca con portada es `BookImporter`. Leer los metadatos y copiar el
 * fichero son operaciones de disco: el llamador decide el dispatcher (la
 * pantalla lo hace en `Dispatchers.IO`).
 */
class BookIntake(
    private val storage: ConversionStorage,
    private val books: BookRepository,
    private val queue: ConversionQueue,
) {

    /** Importa [bytes], el EPUB elegido con SAF en la pantalla de conversión. */
    suspend fun import(bytes: ByteArray): ImportedBook {
        val book = EpubReader.read(bytes)
        require(book.chapters.isNotEmpty()) {
            "El EPUB no tiene ningún capítulo con texto"
        }
        val bookId = BookId.of(bytes)
        val source = storage.writeSource(bookId, EPUB_EXTENSION, bytes)
        val title = book.title.ifBlank { bookId }
        books.importOrReuse(
            book = NewBook(
                id = bookId,
                title = title,
                author = book.author,
                series = book.series,
                seriesIndex = book.seriesIndex,
                language = book.language,
                format = BookFormat.EPUB,
                sourcePath = source.absolutePath,
                chapters = book.chapters.map { it.toNewChapter() },
            ),
            contentSizeBytes = bytes.size.toLong(),
            overwrite = false,
        )
        val chapterIndices = book.chapters.map { it.index }
        queue.enqueueBook(bookId, chapterIndices)
        return ImportedBook(
            bookId = bookId,
            title = title,
            author = book.author,
            chapterTitles = book.chapters.map { it.title },
        )
    }

    private fun ExtractedChapter.toNewChapter() =
        NewChapter(index = index, title = title, charCount = text.length)

    private companion object {
        const val EPUB_EXTENSION = "epub"
    }
}

/** Identidad estable de un libro: SHA-256 del contenido en hexadecimal. */
internal object BookId {

    fun of(bytes: ByteArray): String = BookIdentity.of(bytes)
}
