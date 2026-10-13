package com.artur282.audilibros.biblioteca

import com.artur282.audilibros.conversion.ConversionStorage
import com.artur282.audilibros.data.BookEntity
import java.io.File
import org.junit.Assert.assertFalse
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

/**
 * Contrato de [BookDataCleaner]: borrar los datos de un libro elimina su
 * origen, su portada, el audio con sus sidecars y el texto preparado, sin
 * tocar nada más. Son tests JVM: sólo hay ficheros.
 */
class BookDataCleanerTest {

    @get:Rule
    val temporaryFolder = TemporaryFolder()

    private val root: File get() = temporaryFolder.root

    @Test
    fun `borra origen portada audio sidecars y staged`() {
        val storage = ConversionStorage(root)
        val source = escribir("sources/$BOOK_ID.epub", "epub")
        val cover = escribir("covers/$BOOK_ID.jpg", "jpeg")
        val audioDir = File(storage.audioRoot, BOOK_ID).apply { mkdirs() }
        escribir("audio/$BOOK_ID/0.ogg", "audio")
        escribir("audio/$BOOK_ID/0.json", "{}")
        val stagedDir = File(storage.stagedRoot, BOOK_ID).apply { mkdirs() }
        escribir("conversion/$BOOK_ID/0.txt", "texto")
        val readDir = File(storage.readRoot, BOOK_ID).apply { mkdirs() }
        escribir("read/$BOOK_ID/0.json", "[\"texto de lectura\"]")

        BookDataCleaner(storage).delete(libro(source.absolutePath, cover.absolutePath))

        assertFalse(source.exists())
        assertFalse(cover.exists())
        assertFalse(audioDir.exists())
        assertFalse(stagedDir.exists())
        assertFalse(readDir.exists())
    }

    @Test
    fun `borra restos del origen de cualquier extension`() {
        val storage = ConversionStorage(root)
        val source = escribir("sources/$BOOK_ID.epub", "epub")
        escribir("sources/$BOOK_ID.pdf", "pdf")
        escribir("sources/$BOOK_ID.epub.part", "a medias")

        BookDataCleaner(storage).delete(libro(source.absolutePath, coverPath = null))

        assertFalse(File(storage.sourcesRoot, "$BOOK_ID.pdf").exists())
        assertFalse(File(storage.sourcesRoot, "$BOOK_ID.epub.part").exists())
    }

    @Test
    fun `no falla cuando no hay ningun fichero`() {
        BookDataCleaner(ConversionStorage(root)).delete(libro(null, null))
    }

    private fun escribir(rutaRelativa: String, contenido: String): File =
        File(root, rutaRelativa).apply {
            parentFile?.mkdirs()
            writeText(contenido)
        }

    private fun libro(sourcePath: String?, coverPath: String?) = BookEntity(
        id = BOOK_ID,
        title = "Ficciones",
        sourcePath = sourcePath.orEmpty(),
        coverPath = coverPath,
        addedAt = 0,
    )

    private companion object {
        const val BOOK_ID = "a1b2"
    }
}
