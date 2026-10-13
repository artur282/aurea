package com.artur282.audilibros.conversion

import java.io.ByteArrayOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/**
 * Construye en memoria un EPUB mínimo para los tests instrumentados de la
 * conversión: `mimetype`, `META-INF/container.xml`, un OPF y un XHTML por
 * capítulo, en orden de spine.
 *
 * Es una copia local del helper homónimo de `src/test`: los source sets de
 * tests unitarios y de instrumentación no comparten clases, y el
 * [TestEpubBuilder] de `:core` no es visible desde `:app`.
 */
internal object TestEpub {

    fun build(
        title: String = "Libro de prueba",
        author: String = "Autora de prueba",
        chapters: List<List<String>>,
    ): ByteArray {
        val output = ByteArrayOutputStream()
        ZipOutputStream(output).use { zip ->
            zip.writeEntry("mimetype", "application/epub+zip")
            zip.writeEntry("META-INF/container.xml", container())
            zip.writeEntry("OEBPS/content.opf", opf(title, author, chapters.size))
            chapters.forEachIndexed { index, paragraphs ->
                zip.writeEntry("OEBPS/ch$index.xhtml", xhtml(index, paragraphs))
            }
        }
        return output.toByteArray()
    }

    private fun container(): String = """<?xml version="1.0" encoding="UTF-8"?>
<container version="1.0" xmlns="urn:oasis:names:tc:opendocument:xmlns:container">
  <rootfiles>
    <rootfile full-path="OEBPS/content.opf" media-type="application/oebps-package+xml"/>
  </rootfiles>
</container>
"""

    private fun opf(title: String, author: String, chapterCount: Int): String = buildString {
        append("<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n")
        append("<package xmlns=\"http://www.idpf.org/2007/opf\" version=\"2.0\">\n")
        append("  <metadata xmlns:dc=\"http://purl.org/dc/elements/1.1/\">\n")
        append("    <dc:title>${escapeXml(title)}</dc:title>\n")
        append("    <dc:creator>${escapeXml(author)}</dc:creator>\n")
        append("    <dc:language>es</dc:language>\n")
        append("  </metadata>\n")
        append("  <manifest>\n")
        repeat(chapterCount) { index ->
            append("    <item id=\"ch$index\" href=\"ch$index.xhtml\" ")
            append("media-type=\"application/xhtml+xml\"/>\n")
        }
        append("  </manifest>\n")
        append("  <spine>\n")
        repeat(chapterCount) { index ->
            append("    <itemref idref=\"ch$index\"/>\n")
        }
        append("  </spine>\n")
        append("</package>\n")
    }

    private fun xhtml(index: Int, paragraphs: List<String>): String = buildString {
        append("<?xml version=\"1.0\" encoding=\"utf-8\"?>\n")
        append("<html xmlns=\"http://www.w3.org/1999/xhtml\">\n")
        append("  <head><title>Capítulo ${index + 1}</title></head>\n")
        append("  <body>\n")
        paragraphs.forEach { append("    <p>${escapeXml(it)}</p>\n") }
        append("  </body>\n")
        append("</html>\n")
    }

    private fun escapeXml(text: String): String = text
        .replace("&", "&amp;")
        .replace("<", "&lt;")
        .replace(">", "&gt;")

    private fun ZipOutputStream.writeEntry(path: String, content: String) {
        putNextEntry(ZipEntry(path))
        write(content.toByteArray(Charsets.UTF_8))
        closeEntry()
    }
}
