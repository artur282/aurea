package com.artur282.aurea.biblioteca

import android.content.ContentResolver
import android.net.Uri
import androidx.room.withTransaction
import com.artur282.aurea.conversion.ConversionStorage
import com.artur282.aurea.core.bundle.AureaBundleJson
import com.artur282.aurea.core.bundle.AureaBundleMarks
import com.artur282.aurea.core.bundle.AureaBundleMetadata
import com.artur282.aurea.core.epub.CoverImage
import com.artur282.aurea.core.model.ChapterSidecar
import com.artur282.aurea.core.model.SidecarJson
import com.artur282.aurea.data.AureaDatabase
import com.artur282.aurea.data.BookEntity
import com.artur282.aurea.data.BookFormat
import com.artur282.aurea.data.BookIdentity
import com.artur282.aurea.data.BookRepository
import com.artur282.aurea.data.BookStatus
import com.artur282.aurea.data.ChapterEntity
import com.artur282.aurea.data.ConversionJobEntity
import com.artur282.aurea.data.JobState
import java.io.File
import java.io.FileOutputStream
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.util.UUID
import java.util.zip.ZipInputStream
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Resultado de importar un bundle ya convertido por Aurea Studio. */
sealed interface BundleImportOutcome {
    data class Imported(val title: String) : BundleImportOutcome

    data class Duplicate(val title: String) : BundleImportOutcome

    data class Failed(val title: String, val reason: String) : BundleImportOutcome
}

/** Bundle leído del disco, antes de tocar Room. */
data class ParsedAureaBundle(
    val root: File,
    val metadata: AureaBundleMetadata,
    val marks: AureaBundleMarks,
    val sidecars: Map<Int, ChapterSidecar>,
) {
    fun audioFile(chapterIndex: Int): File =
        File(root, "android/audio/chapter_%05d.opus".format(chapterIndex))

    fun sidecarFile(chapterIndex: Int): File =
        File(root, "android/chapter_%05d.json".format(chapterIndex))
}

/**
 * Importa un ZIP exportado por Aurea Studio (`--android-sidecars`).
 *
 * El ZIP se extrae a `cacheDir`, se valida el bundle y se copia cada capítulo
 * ya convertido a `audio/<bookId>/<índice>.ogg` y su sidecar junto a él. Room
 * recibe el libro en [BookStatus.READY] y una fila `DONE` por capítulo: no se
 * crea ningún trabajo de conversión.
 */
class AureaBundleImporter(
    private val resolver: ContentResolver,
    private val cacheDir: File,
    private val storage: ConversionStorage,
    private val covers: CoverStore,
    private val books: BookRepository,
    private val db: AureaDatabase,
    private val clock: () -> Long = System::currentTimeMillis,
) {

    suspend fun import(uri: Uri, onProgress: (ImportProgress) -> Unit = {}): BundleImportOutcome =
        withContext(Dispatchers.IO) {
            val staging = File(cacheDir, "aurea-bundle-${UUID.randomUUID()}")
            try {
                onProgress(ImportProgress(current = 1, total = 1, title = "Áurea Studio"))
                extractZip(uri, staging)
                val bundle = AureaBundleFiles.parse(AureaBundleFiles.locateRoot(staging))
                store(bundle)
            } catch (error: Exception) {
                BundleImportOutcome.Failed("Áurea Studio", error.readableMessage())
            } finally {
                staging.deleteRecursively()
            }
        }

    private suspend fun store(bundle: ParsedAureaBundle): BundleImportOutcome {
        val sourceAudio = File(bundle.root, "book.opus")
        val bookId = BookIdentity.of(sourceAudio)
            ?: throw IllegalArgumentException("el bundle no tiene un book.opus legible")
        books.find(bookId)?.let { existing ->
            return BundleImportOutcome.Duplicate(existing.title)
        }

        val now = clock()
        val metadataBytes = File(bundle.root, "metadata.json").readBytes()
        val source = storage.writeSource(bookId, "json", metadataBytes)
        val cover = bundle.cover()?.let { covers.save(bookId, it).absolutePath }
        val audioDir = File(storage.audioRoot, bookId).apply { mkdirs() }

        val chapters = bundle.marks.chapters.map { chapter ->
            val sidecar = bundle.sidecars[chapter.index]
                ?: throw IllegalArgumentException("falta el sidecar del capítulo ${chapter.index}")
            sidecar.requireMatches(chapter.index)
            copyFile(bundle.audioFile(chapter.index), File(audioDir, "${chapter.index}.ogg"))
            copyFile(bundle.sidecarFile(chapter.index), File(audioDir, "${chapter.index}.json"))
            ChapterEntity(
                bookId = bookId,
                index = chapter.index,
                title = chapter.title,
                charCount = sidecar.utterances.sumOf { it.text.length },
                durationMs = chapter.durationMs,
            )
        }
        val jobs = chapters.map { chapter ->
            ConversionJobEntity(
                bookId = bookId,
                chapterIndex = chapter.index,
                state = JobState.DONE,
                progress = 100,
                error = null,
                attempts = 0,
                audioPath = File(audioDir, "${chapter.index}.ogg").absolutePath,
                sidecarPath = File(audioDir, "${chapter.index}.json").absolutePath,
                updatedAt = now,
            )
        }
        val book = BookEntity(
            id = bookId,
            title = bundle.metadata.title,
            author = bundle.metadata.author,
            language = bundle.metadata.language,
            format = BookFormat.AUREA_STUDIO,
            sourcePath = source.absolutePath,
            coverPath = cover,
            status = BookStatus.READY,
            addedAt = now,
        )
        runBlockingTransaction {
            db.bookDao().insertImported(book, chapters)
            db.conversionJobDao().insertAll(jobs)
        }
        return BundleImportOutcome.Imported(book.title)
    }

    private suspend fun runBlockingTransaction(block: suspend () -> Unit) {
        db.withTransaction { block() }
    }

    private fun extractZip(uri: Uri, destination: File) {
        destination.mkdirs()
        val root = destination.canonicalFile.toPath()
        var total = 0L
        resolver.openInputStream(uri)?.use { input ->
            ZipInputStream(input.buffered()).use { zip ->
                while (true) {
                    val entry = zip.nextEntry ?: break
                    val target = File(destination, entry.name).canonicalFile
                    require(target.toPath().startsWith(root)) {
                        "el ZIP contiene una ruta fuera del bundle: ${entry.name}"
                    }
                    if (entry.isDirectory) {
                        target.mkdirs()
                    } else {
                        target.parentFile?.mkdirs()
                        FileOutputStream(target).use { output ->
                            val copied = zip.copyTo(output)
                            total += copied
                            require(total <= MAX_BUNDLE_BYTES) {
                                "el bundle supera el límite de ${MAX_BUNDLE_BYTES / (1024 * 1024)} MiB"
                            }
                        }
                    }
                    zip.closeEntry()
                }
            }
        } ?: throw IllegalArgumentException("no se pudo abrir el ZIP")
    }

    private fun copyFile(source: File, target: File) {
        require(source.isFile) { "falta ${source.name}" }
        target.parentFile?.mkdirs()
        val partial = File(target.parentFile, "${target.name}.part")
        Files.copy(source.toPath(), partial.toPath(), StandardCopyOption.REPLACE_EXISTING)
        Files.move(
            partial.toPath(),
            target.toPath(),
            StandardCopyOption.REPLACE_EXISTING,
            StandardCopyOption.ATOMIC_MOVE,
        )
    }

    private fun ChapterSidecar.requireMatches(index: Int) {
        require(chapter == index) {
            "el sidecar del capítulo $chapter no coincide con el capítulo $index"
        }
        require(utterances.isNotEmpty()) { "el capítulo $index no tiene frases" }
    }

    private fun Throwable.readableMessage(): String =
        message?.takeIf { it.isNotBlank() } ?: this::class.java.simpleName

    private companion object {
        const val MAX_BUNDLE_BYTES = 4L * 1024 * 1024 * 1024
    }
}

/** Lectura y validación de la carpeta extraída de un bundle. */
object AureaBundleFiles {

    /** Baja hasta la carpeta que contiene `metadata.json` (el ZIP puede traer un nivel extra). */
    fun locateRoot(staging: File): File {
        if (File(staging, "metadata.json").isFile) return staging
        val candidates = staging.listFiles()
            ?.filter { it.isDirectory && File(it, "metadata.json").isFile }
            .orEmpty()
        return candidates.singleOrNull()
            ?: throw IllegalArgumentException("el ZIP no contiene una carpeta de bundle de Áurea Studio")
    }

    fun parse(root: File): ParsedAureaBundle {
        val metadataFile = File(root, "metadata.json")
        val marksFile = File(root, "book.marks.json")
        require(metadataFile.isFile) { "falta metadata.json" }
        require(marksFile.isFile) { "falta book.marks.json" }
        require(File(root, "book.opus").isFile) { "falta book.opus" }
        val metadata = AureaBundleJson.metadata(metadataFile.readText())
        val marks = AureaBundleJson.marks(marksFile.readText())
        val sidecars = marks.chapters.associate { chapter ->
            val file = File(root, "android/chapter_%05d.json".format(chapter.index))
            require(file.isFile) {
                "falta el sidecar del capítulo ${chapter.index}; reexportá con --android-sidecars"
            }
            val audio = File(root, "android/audio/chapter_%05d.opus".format(chapter.index))
            require(audio.isFile) {
                "falta el audio del capítulo ${chapter.index}; actualizá Áurea Studio a 1.4.2 o posterior"
            }
            chapter.index to SidecarJson.parse(file.readText())
        }
        return ParsedAureaBundle(root = root, metadata = metadata, marks = marks, sidecars = sidecars)
    }

}

private fun ParsedAureaBundle.cover(): CoverImage? {
    for ((name, mediaType) in listOf(
        "cover.jpg" to "image/jpeg",
        "cover.jpeg" to "image/jpeg",
        "cover.png" to "image/png",
    )) {
        val file = File(root, name)
        if (file.isFile) return CoverImage(file.readBytes(), mediaType)
    }
    return null
}
