package com.artur282.audilibros.core.epub

import java.io.ByteArrayOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * Tests de la lectura del ZIP de un EPUB: las claves del mapa deben ser rutas
 * normalizadas (sin `./`, con `/`, escapes por ciento decodificados) y no deben
 * incluir las entradas de directorio.
 */
class EpubArchiveTest {

    @Test
    fun `normaliza rutas con punto-barra, barras invertidas y escapes`() {
        val epub = zipOf(
            "mimetype" to "application/epub+zip",
            "./OEBPS/Text/HH_07_0005.xhtml" to "<html/>",
            "OEBPS/Text/Cap%C3%ADtulo%20uno.xhtml" to "<html/>",
            "OEBPS\\Text\\extra.xhtml" to "<html/>",
            "OEBPS/Text/a+b.xhtml" to "<html/>",
        )

        val entries = EpubArchive.open(epub)

        assertEquals(
            setOf(
                "mimetype",
                "OEBPS/Text/HH_07_0005.xhtml",
                "OEBPS/Text/Capítulo uno.xhtml",
                "OEBPS/Text/extra.xhtml",
                "OEBPS/Text/a+b.xhtml",
            ),
            entries.keys,
        )
    }

    @Test
    fun `un nombre con por ciento literal no rompe la lectura`() {
        val epub = zipOf("OEBPS/Text/100%.xhtml" to "<html/>")

        val entries = EpubArchive.open(epub)

        assertEquals(setOf("OEBPS/Text/100%.xhtml"), entries.keys)
    }

    @Test
    fun `ignora las entradas de directorio`() {
        val epub = zipOf("OEBPS/Text/" to null, "OEBPS/Text/uno.xhtml" to "<html/>")

        val entries = EpubArchive.open(epub)

        assertEquals(setOf("OEBPS/Text/uno.xhtml"), entries.keys)
    }

    @Test
    fun `conserva el contenido de las entradas`() {
        val content = "<html><body>Hola</body></html>"

        val entries = EpubArchive.open(zipOf("OEBPS/Text/uno.xhtml" to content))

        assertEquals(content, entries.getValue("OEBPS/Text/uno.xhtml").toString(Charsets.UTF_8))
    }

    @Test
    fun `lee un EPUB generado por TestEpubBuilder`() {
        val epub = TestEpubBuilder()
            .chapter("Text/capitulo.xhtml", "<html><body><h1>Uno</h1></body></html>")
            .build()

        val entries = EpubArchive.open(epub)

        assertTrue("mimetype" in entries)
        assertTrue("META-INF/container.xml" in entries)
        assertTrue("OEBPS/content.opf" in entries)
        assertTrue("OEBPS/Text/capitulo.xhtml" in entries)
    }

    private fun zipOf(vararg entries: Pair<String, String?>): ByteArray {
        val output = ByteArrayOutputStream()
        ZipOutputStream(output).use { zip ->
            entries.forEach { (path, content) ->
                zip.putNextEntry(ZipEntry(path))
                if (content != null) zip.write(content.toByteArray(Charsets.UTF_8))
                zip.closeEntry()
            }
        }
        return output.toByteArray()
    }
}
