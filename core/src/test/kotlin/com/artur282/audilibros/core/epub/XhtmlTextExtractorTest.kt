package com.artur282.audilibros.core.epub

import kotlin.test.Test
import kotlin.test.assertEquals

/**
 * Tests de [XhtmlTextExtractor]: convierte el XHTML de un capítulo en una
 * lista de párrafos, separando bloques y descartando ruido.
 */
class XhtmlTextExtractorTest {

    @Test
    fun `separa los parrafos de bloques hermanos`() {
        val html = "<p>A</p><p>B</p>"

        assertEquals(listOf("A", "B"), XhtmlTextExtractor.paragraphs(html))
    }

    @Test
    fun `extrae en orden el texto de divs anidados`() {
        val html = "<div>texto<div>interno</div> resto</div>"

        assertEquals(listOf("texto", "interno", "resto"), XhtmlTextExtractor.paragraphs(html))
    }

    @Test
    fun `une el texto de las etiquetas en linea`() {
        val html = "<p>Con <em>énfasis</em> y <strong>negrita</strong>.</p>"

        assertEquals(listOf("Con énfasis y negrita."), XhtmlTextExtractor.paragraphs(html))
    }

    @Test
    fun `convierte br en un espacio`() {
        val html = "<p>Línea<br/>siguiente</p>"

        assertEquals(listOf("Línea siguiente"), XhtmlTextExtractor.paragraphs(html))
    }

    @Test
    fun `ignora scripts y comentarios`() {
        val html = "<body><p>Visible</p><script>var x=1;</script><!-- comentario --></body>"

        assertEquals(listOf("Visible"), XhtmlTextExtractor.paragraphs(html))
    }

    @Test
    fun `descarta parrafos sin caracteres alfanumericos`() {
        val html = "<p>***</p><p>¿?</p><p>—</p><p>Texto</p>"

        assertEquals(listOf("Texto"), XhtmlTextExtractor.paragraphs(html))
    }

    @Test
    fun `decodifica las entidades html`() {
        val html = "<p>Tom&nbsp;&amp;&nbsp;Jerry &laquo;dijo&raquo;</p>"

        assertEquals(listOf("Tom & Jerry «dijo»"), XhtmlTextExtractor.paragraphs(html))
    }

    @Test
    fun `no produce parrafos vacios`() {
        val html = "<p> </p><p>\n\t</p>"

        assertEquals(emptyList<String>(), XhtmlTextExtractor.paragraphs(html))
    }

    @Test
    fun `normaliza el espacio fino sin ruptura de los millares`() {
        val html = "<p>\u202F40\u202F000\u202F</p>"

        assertEquals(listOf("40 000"), XhtmlTextExtractor.paragraphs(html))
    }

    @Test
    fun `normaliza otros espacios unicode`() {
        val html = "<p>a\u2007b\u2009c\u200Bd</p>"

        assertEquals(listOf("a b c d"), XhtmlTextExtractor.paragraphs(html))
    }

    @Test
    fun `conserva el title de un svg incrustado en el cuerpo`() {
        val html = "<body><div><svg><image href=\"logo.jpg\"/>" +
            "<title>La Herejía de Horus</title></svg></div></body>"

        assertEquals(listOf("La Herejía de Horus"), XhtmlTextExtractor.paragraphs(html))
    }

    @Test
    fun `ignora el title del head del documento`() {
        val html = "<html><head><title>Metadatos</title></head><body><p>Texto</p></body></html>"

        assertEquals(listOf("Texto"), XhtmlTextExtractor.paragraphs(html))
    }

    @Test
    fun `descarta un parrafo que solo contiene espacio fino`() {
        val html = "<p>\u202F</p>"

        assertEquals(emptyList<String>(), XhtmlTextExtractor.paragraphs(html))
    }
}
