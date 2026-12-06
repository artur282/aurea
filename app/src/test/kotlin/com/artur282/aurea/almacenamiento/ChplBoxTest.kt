package com.artur282.aurea.almacenamiento

import java.nio.ByteBuffer
import java.nio.ByteOrder
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

/**
 * La caja `chpl` se lee con un parser binario externo (FFmpeg, VLC, mutagen),
 * así que aquí se fija el contrato byte a byte: cabecera, versión, campo
 * reservado, contador, inicios en 100 ns y títulos UTF-8.
 */
class ChplBoxTest {

    @Test
    fun `genera la caja chpl con los bytes exactos`() {
        val box = ChplBox(
            listOf(
                ChapterMark(start100Ns = 0, title = "Intro"),
                ChapterMark(start100Ns = 10_000_000, title = "Capítulo 1"),
            ),
        ).toBytes()

        assertEquals(
            "00 00 00 33 63 68 70 6c 01 00 00 00 00 00 00 00 02 " +
                "00 00 00 00 00 00 00 00 05 49 6e 74 72 6f " +
                "00 00 00 00 00 98 96 80 0b 43 61 70 c3 ad 74 75 6c 6f 20 31",
            box.toHex(),
        )
    }

    @Test
    fun `escribe los títulos en UTF-8 sin perder acentos`() {
        val box = ChplBox(listOf(ChapterMark(0, "Canción de ñandú"))).toBytes()

        assertEquals(listOf("Canción de ñandú"), titlesOf(box))
        assertArrayEquals(encodeUtf8("Canción de ñandú"), titleBytesOf(box).single())
    }

    @Test
    fun `admite un título de exactamente 255 bytes`() {
        val title = "a".repeat(253) + "ñ"

        val bytes = utf8TitleBytes(title)

        assertEquals(255, bytes.size)
        assertEquals(title, String(bytes, Charsets.UTF_8))
    }

    @Test
    fun `recorta el título sin partir un carácter multibyte`() {
        val title = "a".repeat(254) + "ñ" + "z"

        val bytes = utf8TitleBytes(title)

        assertEquals(254, bytes.size)
        assertEquals("a".repeat(254), String(bytes, Charsets.UTF_8))
    }

    @Test
    fun `un título largo se recorta y no se sale del byte de longitud`() {
        val box = ChplBox(listOf(ChapterMark(0, "x".repeat(400)))).toBytes()

        val titleBytes = titleBytesOf(box).single()
        assertEquals(255, titleBytes.size)
        assertEquals(255, titlesOf(box).single().length)
    }

    @Test
    fun `la caja vacía sólo declara cero capítulos`() {
        val box = ChplBox(emptyList()).toBytes()

        assertEquals("00 00 00 11 63 68 70 6c 01 00 00 00 00 00 00 00 00", box.toHex())
        assertEquals(emptyList<Long>(), startsOf(box))
    }

    @Test
    fun `rechaza más de 255 capítulos`() {
        val chapters = (0..255).map { ChapterMark(it.toLong(), "C$it") }

        assertThrows(IllegalArgumentException::class.java) {
            ChplBox(chapters).toBytes()
        }
    }

    @Test
    fun `rechaza un inicio negativo`() {
        assertThrows(IllegalArgumentException::class.java) {
            ChplBox(listOf(ChapterMark(-1, "Mal"))).toBytes()
        }
    }

    private fun ByteArray.toHex(): String =
        joinToString(" ") { "%02x".format(it.toInt() and 0xFF) }

    private fun encodeUtf8(text: String): ByteArray = text.toByteArray(Charsets.UTF_8)

    private fun payloadBuffer(box: ByteArray): ByteBuffer =
        ByteBuffer.wrap(box).order(ByteOrder.BIG_ENDIAN).apply {
            position(8 + 4 + 4)
        }

    private fun startsOf(box: ByteArray): List<Long> {
        val buffer = payloadBuffer(box)
        val count = buffer.get().toInt() and 0xFF
        return (0 until count).map {
            val start = buffer.long
            val length = buffer.get().toInt() and 0xFF
            buffer.position(buffer.position() + length)
            start
        }
    }

    private fun titlesOf(box: ByteArray): List<String> {
        val buffer = payloadBuffer(box)
        val count = buffer.get().toInt() and 0xFF
        return (0 until count).map {
            buffer.long
            val length = buffer.get().toInt() and 0xFF
            val bytes = ByteArray(length)
            buffer.get(bytes)
            String(bytes, Charsets.UTF_8)
        }
    }

    private fun titleBytesOf(box: ByteArray): List<ByteArray> {
        val buffer = payloadBuffer(box)
        val count = buffer.get().toInt() and 0xFF
        return (0 until count).map {
            buffer.long
            val length = buffer.get().toInt() and 0xFF
            val bytes = ByteArray(length)
            buffer.get(bytes)
            bytes
        }
    }
}
