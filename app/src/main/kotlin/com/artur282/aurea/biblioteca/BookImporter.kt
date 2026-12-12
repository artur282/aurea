package com.artur282.aurea.biblioteca

import android.net.Uri
import com.artur282.aurea.conversion.BookId
import com.artur282.aurea.conversion.ConversionQueue
import com.artur282.aurea.conversion.ConversionStorage
import com.artur282.aurea.core.epub.CoverImage
import com.artur282.aurea.core.epub.EpubCover
import com.artur282.aurea.core.epub.EpubReader
import com.artur282.aurea.core.model.ExtractedChapter
import com.artur282.aurea.core.pdf.PdfExtractionResult
import com.artur282.aurea.data.BookFormat
import com.artur282.aurea.data.BookRepository
import com.artur282.aurea.data.BookStatus
import com.artur282.aurea.data.ImportResolution
import com.artur282.aurea.data.NewBook
import com.artur282.aurea.data.NewChapter
import kotlinx.coroutines.CancellationException

/** Qué hacer cuando el SHA-256 del fichero ya está en la biblioteca. */
enum class DuplicatePolicy {
    /** No toca nada y lo informa en [ImportReport.duplicates]. */
    CONSERVAR,

    /**
     * Reemplaza lo importado (metadatos, origen, portada, estado y capítulos
     * nuevos) sin borrar la conversión, el progreso ni las preferencias.
     */
    SOBRESCRIBIR,
}

/** Fichero en curso: [current] va de 1 a [total] y [title] es su nombre legible. */
data class ImportProgress(val current: Int, val total: Int, val title: String)

/** Un fichero que no se pudo importar y por qué. */
data class ImportFailure(val title: String, val reason: String)

/**
 * Resumen de una importación múltiple. Los títulos permiten a la UI listar los
 * duplicados conservados y los fallos, no solo contarlos.
 */
data class ImportReport(
    val imported: List<String>,
    val duplicates: List<String>,
    val failed: List<ImportFailure>,
) {
    internal constructor(outcomes: List<DocumentImport>) : this(
        imported = outcomes.filterIsInstance<DocumentImport.Imported>().map { it.title },
        duplicates = outcomes.filterIsInstance<DocumentImport.Duplicate>().map { it.title },
        failed = outcomes.filterIsInstance<DocumentImport.Failed>()
            .map { ImportFailure(it.title, it.reason) },
    )
}

/** Un documento ya leído de SAF: nombre visible (con extensión) y bytes. */
data class ImportedDocument(val name: String, val bytes: ByteArray)

/** Abre el documento de un `Uri`; en Android lo implementa `SafDocumentOpener`. */
fun interface DocumentOpener {
    fun open(uri: Uri): ImportedDocument
}

/** Resultado por documento dentro de [BookImporter]; [ImportReport] lo agrega. */
internal sealed interface DocumentImport {
    val title: String

    data class Imported(override val title: String) : DocumentImport

    data class Duplicate(override val title: String) : DocumentImport

    data class Failed(override val title: String, val reason: String) : DocumentImport
}

/**
 * Importación de la biblioteca: identifica cada fichero por el SHA-256 de su
 * contenido, extrae metadatos y portada, copia el origen a
 * `filesDir/sources/<bookId>.<ext>` y da de alta `books` + `chapters` en Room.
 *
 * Los EPUB con capítulos se encolan una sola vez en [ConversionQueue]; los PDF
 * no se encolan en esta fase: sin `PdfChapterSource`, la cola EPUB-only los
 * fallaría capítulo a capítulo. Un PDF sin capa de texto queda en
 * [BookStatus.NEEDS_OCR] sin capítulos ni cola.
 *
 * [import] es la puerta de SAF; [importDocuments] recibe documentos ya leídos y
 * es el núcleo puro que cubren los tests JVM.
 */
class BookImporter(
    private val storage: ConversionStorage,
    private val covers: CoverStore,
    private val books: BookRepository,
    private val queue: ConversionQueue,
    private val pdfInspector: PdfInspector,
    private val openDocument: DocumentOpener,
) {

    /**
     * Importa los documentos elegidos con SAF, uno a uno. Un fallo no detiene
     * al resto: queda listado en [ImportReport.failed].
     */
    suspend fun import(
        uris: List<Uri>,
        policy: DuplicatePolicy = DuplicatePolicy.CONSERVAR,
        onProgress: (ImportProgress) -> Unit = {},
    ): ImportReport {
        val outcomes = mutableListOf<DocumentImport>()
        uris.forEachIndexed { index, uri ->
            outcomes += try {
                val document = openDocument.open(uri)
                onProgress(ImportProgress(index + 1, uris.size, document.displayTitle))
                importDocumentSafely(document, policy)
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                DocumentImport.Failed(uri.toString(), error.readableMessage())
            }
        }
        return ImportReport(outcomes)
    }

    /** Núcleo puro: importa documentos ya leídos y agrega el informe. */
    suspend fun importDocuments(
        documents: List<ImportedDocument>,
        policy: DuplicatePolicy = DuplicatePolicy.CONSERVAR,
        onProgress: (ImportProgress) -> Unit = {},
    ): ImportReport {
        val outcomes = mutableListOf<DocumentImport>()
        documents.forEachIndexed { index, document ->
            onProgress(ImportProgress(index + 1, documents.size, document.displayTitle))
            outcomes += importDocumentSafely(document, policy)
        }
        return ImportReport(outcomes)
    }

    private suspend fun importDocumentSafely(
        document: ImportedDocument,
        policy: DuplicatePolicy,
    ): DocumentImport = try {
        importDocument(document, policy)
    } catch (error: CancellationException) {
        throw error
    } catch (error: Exception) {
        DocumentImport.Failed(document.name, error.readableMessage())
    }

    private suspend fun importDocument(
        document: ImportedDocument,
        policy: DuplicatePolicy,
    ): DocumentImport {
        val format = formatOf(document.name)
            ?: return DocumentImport.Failed(
                document.name,
                "Formato no soportado: se espera EPUB o PDF",
            )
        val bookId = BookId.of(document.bytes)
        val existing = books.find(bookId)
        if (existing != null && policy == DuplicatePolicy.CONSERVAR) {
            return DocumentImport.Duplicate(existing.title)
        }

        val extracted = extract(document, format)
        storage.writeSource(bookId, format.extension, document.bytes)
        val newBook = NewBook(
            id = bookId,
            title = extracted.title.ifBlank { document.displayTitle.ifBlank { bookId } },
            author = extracted.author,
            series = extracted.series,
            seriesIndex = extracted.seriesIndex,
            language = extracted.language,
            format = format,
            sourcePath = storage.sourceFile(bookId, format.extension).absolutePath,
            coverPath = extracted.cover?.let { covers.save(bookId, it).absolutePath },
            status = extracted.status,
            chapters = extracted.chapters,
        )
        val resolution = books.importOrReuse(
            book = newBook,
            contentSizeBytes = document.bytes.size.toLong(),
            overwrite = policy == DuplicatePolicy.SOBRESCRIBIR,
        )
        if (format == BookFormat.EPUB) {
            queue.enqueueBook(bookId, newBook.chapters.map { it.index })
        }
        val duplicated = resolution == ImportResolution.REUSED &&
            policy == DuplicatePolicy.CONSERVAR
        return if (duplicated) {
            DocumentImport.Duplicate(newBook.title)
        } else {
            DocumentImport.Imported(newBook.title)
        }
    }

    private fun extract(document: ImportedDocument, format: BookFormat): ImportedMetadata =
        when (format) {
            BookFormat.EPUB -> extractEpub(document.bytes)
            BookFormat.PDF -> extractPdf(document.bytes, document.displayTitle)
            BookFormat.AUREA_STUDIO -> error("los bundles se importan con AureaBundleImporter")
        }

    private fun extractEpub(bytes: ByteArray): ImportedMetadata {
        val book = EpubReader.read(bytes)
        require(book.chapters.isNotEmpty()) { "El EPUB no tiene ningún capítulo con texto" }
        return ImportedMetadata(
            title = book.title,
            author = book.author,
            series = book.series,
            seriesIndex = book.seriesIndex,
            language = book.language,
            status = BookStatus.IMPORTED,
            cover = EpubCover.extract(bytes),
            chapters = book.chapters.map { it.toNewChapter() },
        )
    }

    private fun extractPdf(bytes: ByteArray, title: String): ImportedMetadata {
        val inspection = pdfInspector.inspect(bytes)
        return when (val result = inspection.extraction) {
            PdfExtractionResult.NeedsOcr -> ImportedMetadata(
                title = title,
                author = inspection.author,
                status = BookStatus.NEEDS_OCR,
            )

            is PdfExtractionResult.Extracted -> ImportedMetadata(
                title = title,
                author = inspection.author,
                status = BookStatus.IMPORTED,
                chapters = result.book.chapters.map { it.toNewChapter() },
            )
        }
    }

    private fun formatOf(name: String): BookFormat? =
        when (name.substringAfterLast('.', "").lowercase()) {
            EPUB_EXTENSION -> BookFormat.EPUB
            PDF_EXTENSION -> BookFormat.PDF
            else -> null
        }

    private fun ExtractedChapter.toNewChapter(): NewChapter =
        NewChapter(index = index, title = title, charCount = text.length)

    private fun Throwable.readableMessage(): String =
        message?.takeIf { it.isNotBlank() } ?: this::class.java.simpleName

    private val ImportedDocument.displayTitle: String
        get() = name.substringBeforeLast('.').trim().ifEmpty { name.trim() }

    private val BookFormat.extension: String
        get() = when (this) {
            BookFormat.EPUB -> EPUB_EXTENSION
            BookFormat.PDF -> PDF_EXTENSION
            BookFormat.AUREA_STUDIO -> "aurea"
        }

    private data class ImportedMetadata(
        val title: String,
        val status: BookStatus,
        val author: String? = null,
        val series: String? = null,
        val seriesIndex: Int? = null,
        val language: String? = null,
        val cover: CoverImage? = null,
        val chapters: List<NewChapter> = emptyList(),
    )

    private companion object {
        const val EPUB_EXTENSION = "epub"
        const val PDF_EXTENSION = "pdf"
    }
}
