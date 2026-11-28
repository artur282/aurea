package com.artur282.audilibros.core.epub

import java.io.ByteArrayOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import kotlin.test.Test
import kotlin.test.assertEquals

/**
 * Tests del ensamblado de capítulos del EPUB: TOC (NCX o nav), títulos de
 * reserva, capítulos vacíos y documentos ausentes.
 */
class EpubReaderTest {

    @Test
    fun `lee un EPUB2 con NCX y usa los titulos del indice`() {
        val epub = TestEpubBuilder()
            .chapter("Text/uno.xhtml", "Uno", listOf("Primer párrafo.", "Segundo párrafo."))
            .chapter("Text/dos.xhtml", "Dos", listOf("Tercer párrafo."))
            .apply {
                ncx = buildNcx("Text/uno.xhtml" to "Capítulo I", "Text/dos.xhtml" to "Capítulo II")
            }
            .build()

        val book = EpubReader.read(epub)

        assertEquals("Título de prueba", book.title)
        assertEquals("Autor de prueba", book.author)
        assertEquals("es", book.language)
        assertEquals(listOf("Capítulo I", "Capítulo II"), book.chapters.map { it.title })
        assertEquals(listOf(0, 1), book.chapters.map { it.index })
        assertEquals(listOf("Uno", "Primer párrafo.", "Segundo párrafo."), book.chapters[0].paragraphs)
        assertEquals(listOf("Dos", "Tercer párrafo."), book.chapters[1].paragraphs)
    }

    @Test
    fun `lee un EPUB3 con nav y usa los titulos del indice`() {
        val epub = TestEpubBuilder()
            .apply {
                opfVersion = "3.0"
                nav = buildNav("Text/uno.xhtml" to "Uno nav", "Text/dos.xhtml" to "Dos nav")
            }
            .chapter("Text/uno.xhtml", "Uno", listOf("Primero."))
            .chapter("Text/dos.xhtml", "Dos", listOf("Segundo."))
            .build()

        val book = EpubReader.read(epub)

        assertEquals(listOf("Uno nav", "Dos nav"), book.chapters.map { it.title })
        assertEquals(listOf(0, 1), book.chapters.map { it.index })
    }

    @Test
    fun `descarta la pagina de aviso generada por Internet Archive`() {
        val epub = TestEpubBuilder()
            .chapter(
                "notice.html",
                null,
                listOf(
                    "This book was produced in EPUB format by the Internet Archive. " +
                        "The book pages were scanned and converted automatically.",
                ),
            )
            .chapter("Text/cuento.xhtml", "Cuento", listOf("Érase una vez."))
            .build()

        val book = EpubReader.read(epub)

        assertEquals(listOf("Cuento"), book.chapters.map { it.title })
        assertEquals(listOf(0), book.chapters.map { it.index })
        assertEquals(listOf("Cuento", "Érase una vez."), book.chapters.single().paragraphs)
    }

    @Test
    fun `propaga la serie de calibre al libro extraido`() {
        val epub = TestEpubBuilder()
            .chapter("Text/uno.xhtml", "Uno", listOf("Texto."))
            .metadata("""<meta name="calibre:series" content="Mundodisco"/>""")
            .metadata("""<meta name="calibre:series_index" content="2.00"/>""")
            .build()

        val book = EpubReader.read(epub)

        assertEquals("Mundodisco", book.series)
        assertEquals(2, book.seriesIndex)
    }

    @Test
    fun `sin TOC crea un capitulo por documento con titulo de reserva`() {
        val epub = TestEpubBuilder()
            .chapter("Text/uno.xhtml", rawXhtml(h1 = "Solo encabezado", paragraphs = listOf("Texto uno.")))
            .chapter("Text/dos.xhtml", rawXhtml(title = "Título documental", paragraphs = listOf("Texto dos.")))
            .chapter("Text/tres.xhtml", rawXhtml(paragraphs = listOf("Texto tres.")))
            .build()

        val book = EpubReader.read(epub)

        assertEquals(3, book.chapters.size)
        assertEquals("Solo encabezado", book.chapters[0].title)
        assertEquals("Título documental", book.chapters[1].title)
        assertEquals(null, book.chapters[2].title)
    }

    @Test
    fun `un capitulo sin texto se descarta y se reindexa`() {
        val epub = TestEpubBuilder()
            .chapter("Text/portada.xhtml", """<html><body><img src="portada.jpg"/></body></html>""")
            .chapter("Text/uno.xhtml", "Uno", listOf("Texto."))
            .apply {
                ncx = buildNcx("Text/portada.xhtml" to "Portada", "Text/uno.xhtml" to "Uno")
            }
            .build()

        val book = EpubReader.read(epub)

        assertEquals(1, book.chapters.size)
        assertEquals(0, book.chapters[0].index)
        assertEquals("Uno", book.chapters[0].title)
        assertEquals(listOf("Uno", "Texto."), book.chapters[0].paragraphs)
    }

    @Test
    fun `una entrada duplicada al mismo documento no crea un capitulo vacio`() {
        val epub = TestEpubBuilder()
            .chapter("Text/uno.xhtml", "Uno", listOf("Texto uno."))
            .chapter("Text/dos.xhtml", "Dos", listOf("Texto dos."))
            .apply {
                ncx = buildNcx(
                    "Text/uno.xhtml#a" to "Primera",
                    "Text/uno.xhtml#b" to "Segunda",
                    "Text/dos.xhtml" to "Dos",
                )
            }
            .build()

        val book = EpubReader.read(epub)

        assertEquals(2, book.chapters.size)
        assertEquals(listOf("Primera", "Dos"), book.chapters.map { it.title })
        assertEquals(listOf(0, 1), book.chapters.map { it.index })
    }

    @Test
    fun `las entradas del TOC fuera del spine se ignoran`() {
        val epub = TestEpubBuilder()
            .chapter("Text/uno.xhtml", "Uno", listOf("Texto."))
            .apply {
                ncx = buildNcx("Text/ajeno.xhtml" to "Ajeno", "Text/uno.xhtml" to "Uno")
            }
            .build()

        val book = EpubReader.read(epub)

        assertEquals(listOf("Uno"), book.chapters.map { it.title })
    }

    @Test
    fun `un NCX corrupto no aborta la lectura y cae a un capitulo por documento`() {
        val epub = TestEpubBuilder()
            .chapter("Text/uno.xhtml", "Uno", listOf("Primer párrafo."))
            .chapter("Text/dos.xhtml", "Dos", listOf("Segundo párrafo."))
            .apply {
                ncx = buildNcx("Text/uno.xhtml" to "Título & roto", "Text/dos.xhtml" to "Dos")
            }
            .build()

        val book = EpubReader.read(epub)

        assertEquals(2, book.chapters.size)
        assertEquals(listOf(0, 1), book.chapters.map { it.index })
        assertEquals(listOf("Uno", "Dos"), book.chapters.map { it.title })
        assertEquals(listOf("Uno", "Primer párrafo."), book.chapters[0].paragraphs)
        assertEquals(listOf("Dos", "Segundo párrafo."), book.chapters[1].paragraphs)
    }

    @Test
    fun `si el NCX es corrupto usa el nav como siguiente fuente del TOC`() {
        val epub = TestEpubBuilder()
            .apply {
                opfVersion = "3.0"
                ncx = buildNcx("Text/uno.xhtml" to "Título & roto")
                nav = buildNav("Text/uno.xhtml" to "Uno nav")
            }
            .chapter("Text/uno.xhtml", "Uno", listOf("Texto."))
            .build()

        val book = EpubReader.read(epub)

        assertEquals(listOf("Uno nav"), book.chapters.map { it.title })
    }

    @Test
    fun `resuelve los hrefs del TOC contra su carpeta y no contra la del OPF`() {
        val epub = TestEpubBuilder(tocFolder = "nav")
            .chapter("Text/uno.xhtml", "Uno", listOf("Texto uno."))
            .chapter("Text/dos.xhtml", "Dos", listOf("Texto dos."))
            .apply {
                ncx = buildNcx(
                    "../Text/uno.xhtml" to "Capítulo I",
                    "../Text/dos.xhtml" to "Capítulo II",
                )
            }
            .build()

        val book = EpubReader.read(epub)

        assertEquals(listOf("Capítulo I", "Capítulo II"), book.chapters.map { it.title })
    }

    @Test
    fun `ignora el BOM al leer un documento`() {
        val epub = TestEpubBuilder()
            .chapter("Text/uno.xhtml", "\uFEFF" + rawXhtml(h1 = "Uno", paragraphs = listOf("Texto.")))
            .build()

        val book = EpubReader.read(epub)

        assertEquals("Uno", book.chapters[0].title)
        assertEquals(listOf("Uno", "Texto."), book.chapters[0].paragraphs)
    }

    @Test
    fun `un documento del spine que falta en el ZIP se salta sin romper`() {
        val epub = buildEpubWithMissingChapter()

        val book = EpubReader.read(epub)

        assertEquals("Fantasmas", book.title)
        assertEquals(1, book.chapters.size)
        assertEquals("Real", book.chapters[0].title)
        assertEquals(listOf("Real", "Texto real."), book.chapters[0].paragraphs)
    }

    @Test
    fun `resuelve hrefs con escapes por ciento`() {
        val epub = TestEpubBuilder()
            .chapter("Text/cap%20uno.xhtml", "Cap uno", listOf("Texto."))
            .apply {
                ncx = buildNcx("Text/cap%20uno.xhtml" to "Cap uno")
            }
            .build()

        val book = EpubReader.read(epub)

        assertEquals(listOf("Cap uno"), book.chapters.map { it.title })
    }
}

private fun buildNcx(vararg entries: Pair<String, String>): String = buildString {
    append("<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n")
    append("<ncx xmlns=\"http://www.daisy.org/z3986/2005/ncx/\" version=\"2005-1\">\n")
    append("  <navMap>\n")
    entries.forEachIndexed { index, (href, title) ->
        append("    <navPoint id=\"n$index\"><navLabel><text>$title</text></navLabel><content src=\"$href\"/></navPoint>\n")
    }
    append("  </navMap>\n")
    append("</ncx>\n")
}

private fun buildNav(vararg entries: Pair<String, String>): String = buildString {
    append("<?xml version=\"1.0\" encoding=\"utf-8\"?>\n")
    append("<html xmlns=\"http://www.w3.org/1999/xhtml\" xmlns:epub=\"http://www.idpf.org/2007/ops\">\n")
    append("  <head><title>Índice</title></head>\n")
    append("  <body>\n")
    append("    <nav epub:type=\"toc\">\n      <ol>\n")
    entries.forEach { (href, title) ->
        append("        <li><a href=\"$href\">$title</a></li>\n")
    }
    append("      </ol>\n    </nav>\n")
    append("  </body>\n</html>\n")
}

private fun rawXhtml(
    title: String? = null,
    h1: String? = null,
    paragraphs: List<String> = emptyList(),
): String = buildString {
    append("<html xmlns=\"http://www.w3.org/1999/xhtml\"><head>")
    title?.let { append("<title>$it</title>") }
    append("</head><body>")
    h1?.let { append("<h1>$it</h1>") }
    paragraphs.forEach { append("<p>$it</p>") }
    append("</body></html>")
}

private fun buildEpubWithMissingChapter(): ByteArray {
    val output = ByteArrayOutputStream()
    ZipOutputStream(output).use { zip ->
        zip.writeEntry("mimetype", "application/epub+zip")
        zip.writeEntry(
            "META-INF/container.xml",
            """<?xml version="1.0" encoding="UTF-8"?>
<container version="1.0" xmlns="urn:oasis:names:tc:opendocument:xmlns:container">
  <rootfiles>
    <rootfile full-path="OEBPS/content.opf" media-type="application/oebps-package+xml"/>
  </rootfiles>
</container>
""",
        )
        zip.writeEntry(
            "OEBPS/content.opf",
            """<?xml version="1.0" encoding="UTF-8"?>
<package xmlns="http://www.idpf.org/2007/opf" version="2.0">
  <metadata xmlns:dc="http://purl.org/dc/elements/1.1/">
    <dc:title>Fantasmas</dc:title>
  </metadata>
  <manifest>
    <item id="fantasma" href="Text/fantasma.xhtml" media-type="application/xhtml+xml"/>
    <item id="real" href="Text/real.xhtml" media-type="application/xhtml+xml"/>
  </manifest>
  <spine>
    <itemref idref="fantasma"/>
    <itemref idref="real"/>
  </spine>
</package>
""",
        )
        zip.writeEntry(
            "OEBPS/Text/real.xhtml",
            rawXhtml(h1 = "Real", paragraphs = listOf("Texto real.")),
        )
    }
    return output.toByteArray()
}

private fun ZipOutputStream.writeEntry(path: String, content: String) {
    putNextEntry(ZipEntry(path))
    write(content.toByteArray(Charsets.UTF_8))
    closeEntry()
}
