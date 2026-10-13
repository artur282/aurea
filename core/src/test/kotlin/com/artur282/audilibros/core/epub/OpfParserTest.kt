package com.artur282.audilibros.core.epub

import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * Tests del parser del OPF: metadatos (`dc:title`, `dc:creator`, `dc:language`),
 * manifest, spine en orden y el id del TOC declarado en `spine toc="..."`.
 */
class OpfParserTest {

    @Test
    fun `parsea metadatos, manifest y spine`() {
        val opf = """<?xml version="1.0" encoding="utf-8" standalone="yes"?>
<package xmlns="http://www.idpf.org/2007/opf" unique-identifier="BookId" version="2.0">
  <metadata xmlns:dc="http://purl.org/dc/elements/1.1/" xmlns:opf="http://www.idpf.org/2007/opf">
    <dc:identifier id="BookId" opf:scheme="UUID">urn:uuid:f2c9c6c5-6858-fa44-35da-3609bc772342</dc:identifier>
    <dc:title>Legion</dc:title>
    <dc:creator opf:file-as="Abnett, Dan" opf:role="aut">Dan Abnett</dc:creator>
    <dc:language>es</dc:language>
  </metadata>
  <manifest>
    <item href="toc.ncx" id="ncx" media-type="application/x-dtbncx+xml" />
    <item href="Styles/style.css" id="style.css" media-type="text/css" />
    <item href="Text/HH_07_0000.xhtml" id="HH_07_0000.xhtml" media-type="application/xhtml+xml" />
    <item href="Text/HH_07_0001.xhtml" id="HH_07_0001.xhtml" media-type="application/xhtml+xml" />
    <item href="Text/HH_07_0002.xhtml" id="HH_07_0002.xhtml" media-type="application/xhtml+xml" />
  </manifest>
  <spine toc="ncx">
    <itemref idref="HH_07_0002.xhtml" />
    <itemref idref="HH_07_0000.xhtml" />
    <itemref idref="HH_07_0001.xhtml" />
  </spine>
</package>
""".toByteArray(Charsets.UTF_8)

        val pkg = OpfParser.parse(opf)

        assertEquals("Legion", pkg.title)
        assertEquals("Dan Abnett", pkg.author)
        assertEquals("es", pkg.language)
        assertEquals("ncx", pkg.tocManifestId)
        assertEquals(
            ManifestItem(id = "ncx", href = "toc.ncx", mediaType = "application/x-dtbncx+xml", properties = ""),
            pkg.items["ncx"],
        )
        assertEquals("Styles/style.css", pkg.items.getValue("style.css").href)
        assertEquals(
            listOf("Text/HH_07_0002.xhtml", "Text/HH_07_0000.xhtml", "Text/HH_07_0001.xhtml"),
            pkg.spineHrefs,
        )
    }

    @Test
    fun `conserva las properties del manifest`() {
        val opf = """<?xml version="1.0" encoding="UTF-8"?>
<package xmlns="http://www.idpf.org/2007/opf" version="3.0">
  <manifest>
    <item href="nav.xhtml" id="nav" media-type="application/xhtml+xml" properties="nav"/>
    <item href="Text/uno.xhtml" id="uno" media-type="application/xhtml+xml"/>
  </manifest>
  <spine>
    <itemref idref="uno" />
  </spine>
</package>
""".toByteArray(Charsets.UTF_8)

        val pkg = OpfParser.parse(opf)

        assertEquals("nav", pkg.items.getValue("nav").properties)
        assertEquals("", pkg.items.getValue("uno").properties)
    }

    @Test
    fun `un idref desconocido del spine se ignora`() {
        val opf = """<?xml version="1.0" encoding="UTF-8"?>
<package xmlns="http://www.idpf.org/2007/opf" version="2.0">
  <manifest>
    <item href="Text/uno.xhtml" id="uno" media-type="application/xhtml+xml" />
  </manifest>
  <spine>
    <itemref idref="uno" />
    <itemref idref="no-existe" />
  </spine>
</package>
""".toByteArray(Charsets.UTF_8)

        val pkg = OpfParser.parse(opf)

        assertEquals(listOf("Text/uno.xhtml"), pkg.spineHrefs)
    }

    @Test
    fun `un OPF sin metadatos devuelve campos nulos`() {
        val opf = """<?xml version="1.0" encoding="UTF-8"?>
<package xmlns="http://www.idpf.org/2007/opf" version="2.0">
  <manifest>
    <item href="Text/uno.xhtml" id="uno" media-type="application/xhtml+xml" />
  </manifest>
  <spine>
    <itemref idref="uno" />
  </spine>
</package>
""".toByteArray(Charsets.UTF_8)

        val pkg = OpfParser.parse(opf)

        assertNull(pkg.title)
        assertNull(pkg.author)
        assertNull(pkg.language)
        assertNull(pkg.tocManifestId)
        assertNull(pkg.series)
        assertNull(pkg.seriesIndex)
        assertNull(pkg.coverItemId)
    }

    @Test
    fun `parsea la serie y su indice de calibre`() {
        val opf = """<?xml version="1.0" encoding="UTF-8"?>
<package xmlns="http://www.idpf.org/2007/opf" version="2.0">
  <metadata xmlns:dc="http://purl.org/dc/elements/1.1/">
    <dc:title>El color de la magia</dc:title>
    <meta name="calibre:series" content="Mundodisco"/>
    <meta name="calibre:series_index" content="1.00"/>
  </metadata>
</package>
""".toByteArray(Charsets.UTF_8)

        val pkg = OpfParser.parse(opf)

        assertEquals("Mundodisco", pkg.series)
        assertEquals(1, pkg.seriesIndex)
    }

    @Test
    fun `parsea la serie EPUB3 con belongs-to-collection y group-position`() {
        val opf = """<?xml version="1.0" encoding="UTF-8"?>
<package xmlns="http://www.idpf.org/2007/opf" version="3.0">
  <metadata xmlns:dc="http://purl.org/dc/elements/1.1/">
    <dc:title>El ojo del mundo</dc:title>
    <meta property="belongs-to-collection" id="col">La Rueda del Tiempo</meta>
    <meta refines="#col" property="collection-type">series</meta>
    <meta refines="#col" property="group-position">1</meta>
  </metadata>
</package>
""".toByteArray(Charsets.UTF_8)

        val pkg = OpfParser.parse(opf)

        assertEquals("La Rueda del Tiempo", pkg.series)
        assertEquals(1, pkg.seriesIndex)
    }

    @Test
    fun `entre varias colecciones EPUB3 prefiere la declarada como serie`() {
        val opf = """<?xml version="1.0" encoding="UTF-8"?>
<package xmlns="http://www.idpf.org/2007/opf" version="3.0">
  <metadata xmlns:dc="http://purl.org/dc/elements/1.1/">
    <dc:title>Uno</dc:title>
    <meta property="belongs-to-collection" id="set">Obras completas</meta>
    <meta refines="#set" property="collection-type">set</meta>
    <meta property="belongs-to-collection" id="serie">Saga</meta>
    <meta refines="#serie" property="collection-type">series</meta>
    <meta refines="#serie" property="group-position">4</meta>
  </metadata>
</package>
""".toByteArray(Charsets.UTF_8)

        val pkg = OpfParser.parse(opf)

        assertEquals("Saga", pkg.series)
        assertEquals(4, pkg.seriesIndex)
    }

    @Test
    fun `una coleccion declarada como set no se toma por serie`() {
        val opf = """<?xml version="1.0" encoding="UTF-8"?>
<package xmlns="http://www.idpf.org/2007/opf" version="3.0">
  <metadata xmlns:dc="http://purl.org/dc/elements/1.1/">
    <dc:title>Uno</dc:title>
    <meta property="belongs-to-collection" id="set">Obras completas</meta>
    <meta refines="#set" property="collection-type">set</meta>
  </metadata>
</package>
""".toByteArray(Charsets.UTF_8)

        val pkg = OpfParser.parse(opf)

        assertNull(pkg.series)
        assertNull(pkg.seriesIndex)
    }

    @Test
    fun `el meta cover apunta al item de portada`() {
        val opf = """<?xml version="1.0" encoding="UTF-8"?>
<package xmlns="http://www.idpf.org/2007/opf" version="2.0">
  <metadata>
    <meta name="cover" content="portada"/>
  </metadata>
  <manifest>
    <item href="Images/cover.jpg" id="portada" media-type="image/jpeg"/>
  </manifest>
</package>
""".toByteArray(Charsets.UTF_8)

        assertEquals("portada", OpfParser.parse(opf).coverItemId)
    }

    @Test
    fun `sin meta cover el item con properties cover-image es la portada`() {
        val opf = """<?xml version="1.0" encoding="UTF-8"?>
<package xmlns="http://www.idpf.org/2007/opf" version="3.0">
  <manifest>
    <item href="Images/cover.png" id="imagen" media-type="image/png" properties="cover-image"/>
  </manifest>
</package>
""".toByteArray(Charsets.UTF_8)

        assertEquals("imagen", OpfParser.parse(opf).coverItemId)
    }

    @Test
    fun `si el meta cover apunta a un id inexistente usa properties cover-image`() {
        val opf = """<?xml version="1.0" encoding="UTF-8"?>
<package xmlns="http://www.idpf.org/2007/opf" version="3.0">
  <metadata>
    <meta name="cover" content="no-existe"/>
  </metadata>
  <manifest>
    <item href="Images/cover.png" id="imagen" media-type="image/png" properties="cover-image"/>
  </manifest>
</package>
""".toByteArray(Charsets.UTF_8)

        assertEquals("imagen", OpfParser.parse(opf).coverItemId)
    }

    @Test
    fun `las entidades predefinidas se decodifican`() {
        val opf = """<?xml version="1.0" encoding="UTF-8"?>
<package xmlns="http://www.idpf.org/2007/opf" version="2.0">
  <metadata xmlns:dc="http://purl.org/dc/elements/1.1/">
    <dc:title>Legion &amp; Caos</dc:title>
    <dc:creator>Abnett &lt;Dan&gt;</dc:creator>
  </metadata>
</package>
""".toByteArray(Charsets.UTF_8)

        val pkg = OpfParser.parse(opf)

        assertEquals("Legion & Caos", pkg.title)
        assertEquals("Abnett <Dan>", pkg.author)
    }

    @Test
    fun `un OPF con DOCTYPE externo no falla ni carga el DTD`() {
        val opf = """<?xml version="1.0" encoding="UTF-8"?>
<!DOCTYPE package SYSTEM "http://example.invalid/audilibros.dtd">
<package xmlns="http://www.idpf.org/2007/opf" version="2.0">
  <metadata xmlns:dc="http://purl.org/dc/elements/1.1/">
    <dc:title>Legion</dc:title>
  </metadata>
</package>
""".toByteArray(Charsets.UTF_8)

        assertEquals("Legion", OpfParser.parse(opf).title)
    }

    @Test
    fun `un OPF con entidad externa no resuelve el fichero apuntado`() {
        val secret = Files.createTempFile("audilibros-xxe-", ".txt")
        try {
            Files.writeString(secret, "CONTENIDO-SECRETO")
            val opf = """<?xml version="1.0" encoding="UTF-8"?>
<!DOCTYPE package [
    <!ENTITY xxe SYSTEM "${secret.toUri()}">
]>
<package xmlns="http://www.idpf.org/2007/opf" version="2.0">
  <metadata xmlns:dc="http://purl.org/dc/elements/1.1/">
    <dc:title>&xxe;</dc:title>
  </metadata>
</package>
""".toByteArray(Charsets.UTF_8)

            val pkg = OpfParser.parse(opf)

            assertTrue("CONTENIDO-SECRETO" !in pkg.title.orEmpty())
        } finally {
            Files.deleteIfExists(secret)
        }
    }

    @Test
    fun `un EPUB construido se abre y parsea de principio a fin`() {
        val epub = TestEpubBuilder()
            .chapter("Text/uno.xhtml", "Uno", listOf("Primer párrafo."))
            .chapter("Text/dos.xhtml", "Dos", listOf("Segundo párrafo."))
            .build()

        val entries = EpubArchive.open(epub)
        val opfPath = ContainerParser.rootfilePath(entries.getValue("META-INF/container.xml"))
        val pkg = OpfParser.parse(entries.getValue(opfPath))

        assertEquals("Título de prueba", pkg.title)
        assertEquals("Autor de prueba", pkg.author)
        assertEquals(listOf("Text/uno.xhtml", "Text/dos.xhtml"), pkg.spineHrefs)
        assertEquals(2, pkg.items.size)
    }
}
