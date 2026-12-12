package com.artur282.aurea.lector

import com.artur282.aurea.conversion.TestEpub
import com.artur282.aurea.core.pdf.PdfOutlineEntry
import com.artur282.aurea.core.pdf.PdfPage
import com.artur282.aurea.core.pdf.PdfTextDocument
import com.artur282.aurea.core.pdf.PdfTextProvider
import com.artur282.aurea.data.BookEntity
import com.artur282.aurea.data.BookFormat
import java.io.File
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

/**
 * Contrato de [FuenteDeTextoDeApp]: el EPUB real de prueba se lee con
 * `EpubReader`; el PDF pasa por el *seam* [PdfTextProvider] y `PdfBookBuilder`;
 * un PDF sin capa de texto devuelve lista vacía (sin prometer OCR) y un origen
 * ausente falla con un mensaje que nombra el fichero.
 */
class FuenteDeTextoDeAppTest {

    @get:Rule
    val temporal = TemporaryFolder()

    @Test
    fun `un epub devuelve sus capitulos con titulos y parrafos`() = runBlocking {
        val bytes = TestEpub.build(
            title = "Libro de prueba",
            author = "Autora",
            chapters = listOf(
                listOf("Uno", "Dos"),
                listOf("Tres"),
            ),
        )
        val libro = libro(BookFormat.EPUB, bytes)
        val fuente = FuenteDeTextoDeApp(PdfTextProvider { error("no era un PDF") })

        val capitulos = fuente.capitulosDe(libro)

        assertEquals(2, capitulos.size)
        assertEquals(listOf("Uno", "Dos"), capitulos[0].paragraphs)
        assertEquals(listOf("Tres"), capitulos[1].paragraphs)
        assertEquals(listOf(0, 1), capitulos.map { it.index })
    }

    @Test
    fun `un pdf con capa de texto se arma con el proveedor`() = runBlocking {
        val proveedor = PdfTextProvider { bytes ->
            assertEquals(4, bytes.size)
            PdfTextDocument(
                pages = listOf(PdfPage(index = 0, lines = listOf("Hola mundo"))),
                outline = listOf(PdfOutlineEntry(title = "Capítulo 1", pageIndex = 0, level = 0)),
            )
        }
        val libro = libro(BookFormat.PDF, byteArrayOf(1, 2, 3, 4))
        val fuente = FuenteDeTextoDeApp(proveedor)

        val capitulos = fuente.capitulosDe(libro)

        assertEquals(1, capitulos.size)
        assertEquals("Capítulo 1", capitulos[0].title)
        assertEquals(listOf("Hola mundo"), capitulos[0].paragraphs)
    }

    @Test
    fun `un pdf sin capa de texto devuelve lista vacia y no promete ocr`() = runBlocking {
        val proveedor = PdfTextProvider {
            PdfTextDocument(
                pages = listOf(PdfPage(index = 0, lines = emptyList())),
                outline = emptyList(),
            )
        }
        val libro = libro(BookFormat.PDF, byteArrayOf(9))
        val fuente = FuenteDeTextoDeApp(proveedor)

        assertTrue(fuente.capitulosDe(libro).isEmpty())
    }

    @Test
    fun `un origen ausente falla con el fichero en el mensaje`() = runBlocking {
        val libro = BookEntity(
            id = BOOK_ID,
            title = "Sin origen",
            format = BookFormat.EPUB,
            sourcePath = File(temporal.root, "no-existe.epub").absolutePath,
            addedAt = 0,
        )
        val fuente = FuenteDeTextoDeApp(PdfTextProvider { error("no era un PDF") })

        try {
            fuente.capitulosDe(libro)
            fail("debía fallar: el origen no existe")
        } catch (esperado: IllegalStateException) {
            assertTrue(
                "El mensaje debe nombrar el fichero ausente: ${esperado.message}",
                esperado.message.orEmpty().contains("no-existe.epub"),
            )
        }
    }

    private fun libro(format: BookFormat, bytes: ByteArray): BookEntity {
        val extension = when (format) {
            BookFormat.EPUB -> "epub"
            BookFormat.PDF -> "pdf"
            BookFormat.AUREA_STUDIO -> "aurea"
        }
        val source = File(temporal.root, "$BOOK_ID.$extension").apply { writeBytes(bytes) }
        return BookEntity(
            id = BOOK_ID,
            title = "Libro de prueba",
            format = format,
            sourcePath = source.absolutePath,
            addedAt = 0,
        )
    }

    private companion object {
        const val BOOK_ID = "feed01"
    }
}
