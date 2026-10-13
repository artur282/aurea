package com.artur282.audilibros.conversion

import java.io.ByteArrayOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/**
 * Construye en memoria un EPUB mínimo para los tests de la conversión:
 * `mimetype`, `META-INF/container.xml`, un OPF y un XHTML por capítulo, en
 * orden de spine. Es el equivalente local del [TestEpubBuilder] de `:core`,
 * que no es visible desde los tests de `:app`.
 *
 * Opcionalmente añade serie de calibre y una portada EPUB3
 * (`properties="cover-image"`), que es lo que necesitan los tests de la
 * importación de biblioteca.
 */
internal object TestEpub {

    fun build(
        title: String = "Libro de prueba",
        author: String = "Autora de prueba",
        chapters: List<List<String>>,
        series: String? = null,
        seriesIndex: Int? = null,
        cover: ByteArray? = null,
    ): ByteArray {
        val output = ByteArrayOutputStream()
        ZipOutputStream(output).use { zip ->
            zip.writeEntry("mimetype", "application/epub+zip")
            zip.writeEntry("META-INF/container.xml", container())
            zip.writeEntry("OEBPS/content.opf", opf(title, author, chapters.size, series, seriesIndex, cover))
            chapters.forEachIndexed { index, paragraphs ->
                zip.writeEntry("OEBPS/ch$index.xhtml", xhtml(index, paragraphs))
            }
            cover?.let { zip.writeEntry(COVER_PATH, it) }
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

    private fun opf(
        title: String,
        author: String,
        chapterCount: Int,
        series: String?,
        seriesIndex: Int?,
        cover: ByteArray?,
    ): String = buildString {
        append("<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n")
        append("<package xmlns=\"http://www.idpf.org/2007/opf\" version=\"2.0\">\n")
        append("  <metadata xmlns:dc=\"http://purl.org/dc/elements/1.1/\">\n")
        append("    <dc:title>${escapeXml(title)}</dc:title>\n")
        append("    <dc:creator>${escapeXml(author)}</dc:creator>\n")
        append("    <dc:language>es</dc:language>\n")
        series?.let { append("    <meta name=\"calibre:series\" content=\"${escapeXml(it)}\"/>\n") }
        seriesIndex?.let { append("    <meta name=\"calibre:series_index\" content=\"$it\"/>\n") }
        append("  </metadata>\n")
        append("  <manifest>\n")
        repeat(chapterCount) { index ->
            append("    <item id=\"ch$index\" href=\"ch$index.xhtml\" ")
            append("media-type=\"application/xhtml+xml\"/>\n")
        }
        if (cover != null) {
            append("    <item id=\"cover-image\" href=\"$COVER_ENTRY\" ")
            append("media-type=\"image/jpeg\" properties=\"cover-image\"/>\n")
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
        writeEntry(path, content.toByteArray(Charsets.UTF_8))
    }

    private fun ZipOutputStream.writeEntry(path: String, content: ByteArray) {
        putNextEntry(ZipEntry(path))
        write(content)
        closeEntry()
    }

    private const val COVER_PATH = "OEBPS/cover.jpg"
    private const val COVER_ENTRY = "cover.jpg"
}
