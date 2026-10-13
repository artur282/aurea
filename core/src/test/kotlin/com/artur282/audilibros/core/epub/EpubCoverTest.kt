package com.artur282.audilibros.core.epub

import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertNull

/**
 * Tests de la extracción de portada: EPUB3 (`properties="cover-image"`),
 * calibre (`meta name="cover"`), ausencia de portada y referencias rotas.
 */
class EpubCoverTest {

    @Test
    fun `extrae la portada EPUB3 declarada con properties cover-image`() {
        val epub = TestEpubBuilder()
            .chapter("Text/uno.xhtml", "Uno", listOf("Texto."))
            .cover("Images/cover.jpg", JPEG)
            .build()

        val cover = EpubCover.extract(epub)

        assertEquals("image/jpeg", cover!!.mediaType)
        assertContentEquals(JPEG, cover.bytes)
    }

    @Test
    fun `extrae la portada declarada en meta name cover`() {
        val epub = TestEpubBuilder()
            .chapter("Text/uno.xhtml", "Uno", listOf("Texto."))
            .metadata("""<meta name="cover" content="portada"/>""")
            .cover("Images/portada.png", PNG, mediaType = "image/png", id = "portada", properties = "")
            .build()

        val cover = EpubCover.extract(epub)

        assertEquals("image/png", cover!!.mediaType)
        assertContentEquals(PNG, cover.bytes)
    }

    @Test
    fun `si el meta cover apunta a un id inexistente cae a properties cover-image`() {
        val epub = TestEpubBuilder()
            .chapter("Text/uno.xhtml", "Uno", listOf("Texto."))
            .metadata("""<meta name="cover" content="no-existe"/>""")
            .cover("Images/cover.jpg", JPEG)
            .build()

        val cover = EpubCover.extract(epub)

        assertContentEquals(JPEG, cover!!.bytes)
    }

    @Test
    fun `sin portada declarada devuelve null`() {
        val epub = TestEpubBuilder()
            .chapter("Text/uno.xhtml", "Uno", listOf("Texto."))
            .build()

        assertNull(EpubCover.extract(epub))
    }

    @Test
    fun `una portada declarada que falta en el ZIP devuelve null`() {
        val epub = TestEpubBuilder()
            .chapter("Text/uno.xhtml", "Uno", listOf("Texto."))
            .metadata("""<meta name="cover" content="portada"/>""")
            .build()

        assertNull(EpubCover.extract(epub))
    }

    @Test
    fun `un item que no es imagen no se toma como portada`() {
        val epub = TestEpubBuilder()
            .chapter("Text/uno.xhtml", "Uno", listOf("Texto."))
            .metadata("""<meta name="cover" content="falso"/>""")
            .cover("Text/falso.xhtml", HTML, mediaType = "text/html", id = "falso", properties = "")
            .build()

        assertNull(EpubCover.extract(epub))
    }

    @Test
    fun `resuelve los escapes por ciento del href de la portada`() {
        val epub = TestEpubBuilder()
            .chapter("Text/uno.xhtml", "Uno", listOf("Texto."))
            .cover("Images/port%20ada.jpg", JPEG)
            .build()

        val cover = EpubCover.extract(epub)

        assertContentEquals(JPEG, cover!!.bytes)
    }

    @Test
    fun `un EPUB sin container devuelve null en vez de fallar`() {
        assertNull(EpubCover.extract("no soy un zip".toByteArray()))
    }

    private companion object {
        val JPEG = byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0xFF.toByte(), 0x01, 0x02)
        val PNG = byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A)
        val HTML = "<html><body>no soy una imagen</body></html>".toByteArray()
    }
}
