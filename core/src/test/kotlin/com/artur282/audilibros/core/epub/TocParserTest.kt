package com.artur282.audilibros.core.epub

import kotlin.test.Test
import kotlin.test.assertEquals

/**
 * Tests de los dos formatos de índice del EPUB: el NCX de EPUB2 y el documento
 * `nav` de EPUB3, con sus títulos, hrefs y niveles.
 */
class TocParserTest {

    @Test
    fun `parsea un NCX con titulos y niveles`() {
        val ncx = """<?xml version="1.0" encoding="UTF-8"?>
<!DOCTYPE ncx PUBLIC "-//NISO//DTD ncx 2005-1//EN" "http://www.daisy.org/z3986/2005/ncx-2005-1.dtd">
<ncx xmlns="http://www.daisy.org/z3986/2005/ncx/" version="2005-1">
  <head>
    <meta name="dtb:uid" content="urn:uuid:f2c9c6c5"/>
    <meta name="dtb:depth" content="2"/>
  </head>
  <docTitle><text>Legion</text></docTitle>
  <navMap>
    <navPoint id="n1" playOrder="1">
      <navLabel><text>Capítulo 1</text></navLabel>
      <content src="Text/uno.xhtml"/>
      <navPoint id="n1-1" playOrder="2">
        <navLabel><text>Sección 1.1</text></navLabel>
        <content src="Text/uno.xhtml#s11"/>
      </navPoint>
    </navPoint>
    <navPoint id="n2" playOrder="3">
      <navLabel><text>  Capítulo   &amp; 2  </text></navLabel>
      <content src="Text/dos.xhtml#inicio"/>
    </navPoint>
  </navMap>
</ncx>
""".toByteArray(Charsets.UTF_8)

        val entries = TocParser.parseNcx(ncx)

        assertEquals(
            listOf(
                TocEntry(title = "Capítulo 1", href = "Text/uno.xhtml", level = 1),
                TocEntry(title = "Sección 1.1", href = "Text/uno.xhtml#s11", level = 2),
                TocEntry(title = "Capítulo & 2", href = "Text/dos.xhtml#inicio", level = 1),
            ),
            entries,
        )
    }

    @Test
    fun `ignora navPoints sin content o sin titulo`() {
        val ncx = """<?xml version="1.0" encoding="UTF-8"?>
<ncx xmlns="http://www.daisy.org/z3986/2005/ncx/" version="2005-1">
  <navMap>
    <navPoint id="sin-content">
      <navLabel><text>Sin content</text></navLabel>
    </navPoint>
    <navPoint id="sin-titulo">
      <navLabel><text>   </text></navLabel>
      <content src="Text/x.xhtml"/>
    </navPoint>
    <navPoint id="ok">
      <navLabel><text>Ok</text></navLabel>
      <content src="Text/ok.xhtml"/>
    </navPoint>
  </navMap>
</ncx>
""".toByteArray(Charsets.UTF_8)

        assertEquals(
            listOf(TocEntry(title = "Ok", href = "Text/ok.xhtml", level = 1)),
            TocParser.parseNcx(ncx),
        )
    }

    @Test
    fun `parsea el nav de EPUB3 con niveles y solo el indice`() {
        val nav = """<?xml version="1.0" encoding="utf-8"?>
<html xmlns="http://www.w3.org/1999/xhtml" xmlns:epub="http://www.idpf.org/2007/ops">
  <head><title>Índice</title></head>
  <body>
    <nav epub:type="landmarks">
      <ol><li><a href="Text/uno.xhtml">Portada</a></li></ol>
    </nav>
    <nav epub:type="toc">
      <h1>Índice</h1>
      <ol>
        <li>
          <a href="Text/uno.xhtml">Uno</a>
          <ol><li><a href="Text/uno.xhtml#s">Uno bis</a></li></ol>
        </li>
        <li><a href="Text/dos.xhtml">Dos</a></li>
      </ol>
    </nav>
  </body>
</html>
"""

        assertEquals(
            listOf(
                TocEntry(title = "Uno", href = "Text/uno.xhtml", level = 1),
                TocEntry(title = "Uno bis", href = "Text/uno.xhtml#s", level = 2),
                TocEntry(title = "Dos", href = "Text/dos.xhtml", level = 1),
            ),
            TocParser.parseNav(nav),
        )
    }

    @Test
    fun `usa el unico nav cuando no declara epub type`() {
        val nav = """<html xmlns="http://www.w3.org/1999/xhtml">
  <body>
    <nav>
      <ol><li><a href="Text/uno.xhtml">Uno</a></li></ol>
    </nav>
  </body>
</html>
"""

        assertEquals(
            listOf(TocEntry(title = "Uno", href = "Text/uno.xhtml", level = 1)),
            TocParser.parseNav(nav),
        )
    }

    @Test
    fun `no mezcla varios navs sin epub type`() {
        val nav = """<html xmlns="http://www.w3.org/1999/xhtml">
  <body>
    <nav><ol><li><a href="Text/guia.xhtml">Guía</a></li></ol></nav>
    <nav><ol><li><a href="Text/pagina1.xhtml">Página 1</a></li></ol></nav>
  </body>
</html>
"""

        assertEquals(emptyList<TocEntry>(), TocParser.parseNav(nav))
    }

    @Test
    fun `ignora los enlaces del nav sin titulo o sin href`() {
        val nav = """<html xmlns="http://www.w3.org/1999/xhtml" xmlns:epub="http://www.idpf.org/2007/ops">
  <body>
    <nav epub:type="toc">
      <ol>
        <li><a href="Text/uno.xhtml">   </a></li>
        <li><a>Sin href</a></li>
        <li><a href="Text/dos.xhtml">Dos</a></li>
      </ol>
    </nav>
  </body>
</html>
"""

        assertEquals(
            listOf(TocEntry(title = "Dos", href = "Text/dos.xhtml", level = 1)),
            TocParser.parseNav(nav),
        )
    }
}
