package com.artur282.audilibros.core.epub

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

/**
 * Tests del parser de `META-INF/container.xml`: debe devolver la ruta del OPF
 * declarada en el primer `rootfile`.
 */
class ContainerParserTest {

    @Test
    fun `lee el rootfile de un container minimo`() {
        val container = """<?xml version="1.0" encoding="UTF-8"?>
<container version="1.0" xmlns="urn:oasis:names:tc:opendocument:xmlns:container">
    <rootfiles>
        <rootfile full-path="OEBPS/content.opf" media-type="application/oebps-package+xml"/>
    </rootfiles>
</container>
""".toByteArray(Charsets.UTF_8)

        assertEquals("OEBPS/content.opf", ContainerParser.rootfilePath(container))
    }

    @Test
    fun `lee el rootfile del container real de Legion`() {
        val legion = """<?xml version="1.0" encoding="UTF-8"?>
<container version="1.0" xmlns="urn:oasis:names:tc:opendocument:xmlns:container">
    <rootfiles>
        <rootfile full-path="OEBPS/content.opf" media-type="application/oebps-package+xml"/>
   </rootfiles>
</container>
""".toByteArray(Charsets.UTF_8)

        assertEquals("OEBPS/content.opf", ContainerParser.rootfilePath(legion))
    }

    @Test
    fun `con varios rootfiles devuelve el primero`() {
        val container = """<?xml version="1.0" encoding="UTF-8"?>
<container version="1.0" xmlns="urn:oasis:names:tc:opendocument:xmlns:container">
    <rootfiles>
        <rootfile full-path="OEBPS/principal.opf" media-type="application/oebps-package+xml"/>
        <rootfile full-path="OEBPS/alternativo.opf" media-type="application/oebps-package+xml"/>
    </rootfiles>
</container>
""".toByteArray(Charsets.UTF_8)

        assertEquals("OEBPS/principal.opf", ContainerParser.rootfilePath(container))
    }

    @Test
    fun `un container sin rootfiles falla con error claro`() {
        val container = """<?xml version="1.0" encoding="UTF-8"?>
<container version="1.0" xmlns="urn:oasis:names:tc:opendocument:xmlns:container">
    <rootfiles/>
</container>
""".toByteArray(Charsets.UTF_8)

        assertFailsWith<IllegalArgumentException> { ContainerParser.rootfilePath(container) }
    }
}
