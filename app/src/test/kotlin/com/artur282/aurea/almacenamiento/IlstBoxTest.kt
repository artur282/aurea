package com.artur282.aurea.almacenamiento

import java.nio.ByteBuffer
import java.nio.ByteOrder
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * `ilst` es el formato de etiquetas de iTunes: un contenedor de cajas con una
 * caja `data` dentro. Los tipos importan (1 UTF-8, 13 JPEG, 14 PNG) y el
 * `merge` no puede duplicar etiquetas ni perder las ajenas.
 */
class IlstBoxTest {

    @Test
    fun `genera título, autor y portada JPEG con los bytes exactos`() {
        val jpeg = byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0xFF.toByte())

        val box = IlstBox(
            Mp4Tags(
                title = "Hola",
                artist = "Ada",
                cover = CoverArt.from(jpeg),
            ),
        ).toBytes()

        assertEquals(
            "00 00 00 5a 69 6c 73 74 " +
                "00 00 00 1c a9 6e 61 6d 00 00 00 14 64 61 74 61 " +
                "00 00 00 01 00 00 00 00 48 6f 6c 61 " +
                "00 00 00 1b a9 41 52 54 00 00 00 13 64 61 74 61 " +
                "00 00 00 01 00 00 00 00 41 64 61 " +
                "00 00 00 1b 63 6f 76 72 00 00 00 13 64 61 74 61 " +
                "00 00 00 0d 00 00 00 00 ff d8 ff",
            box.toHex(),
        )
    }

    @Test
    fun `detecta PNG y lo marca con el tipo 14`() {
        val png = byteArrayOf(
            0x89.toByte(),
            0x50,
            0x4E,
            0x47,
            0x0D,
            0x0A,
            0x1A,
            0x0A,
            0x00,
            0x00,
        )

        val cover = CoverArt.from(png)
        val box = IlstBox(Mp4Tags(cover = cover)).toBytes()

        assertEquals(CoverArt.PNG_TYPE, cover?.dataType)
        val covr = itemsOf(box).single()
        assertEquals("covr", covr.type)
        assertEquals(14, dataTypeOf(covr))
        assertArrayEquals(png, dataPayloadOf(covr))
    }

    @Test
    fun `descarta portadas que no son JPEG ni PNG`() {
        assertNull(CoverArt.from("GIF89a".toByteArray()))
        assertNull(CoverArt.from("RIFF0000WEBP".toByteArray()))
        assertNull(CoverArt.from(ByteArray(0)))
    }

    @Test
    fun `unas etiquetas vacías producen un ilst vacío`() {
        val box = IlstBox(Mp4Tags()).toBytes()

        assertTrue(itemsOf(box).isEmpty())
        assertEquals("00 00 00 08 69 6c 73 74", box.toHex())
    }

    @Test
    fun `merge conserva las etiquetas ajenas y reemplaza la nuestra`() {
        val existing = encodeMp4Box(
            "ilst",
            concatBytes(
                listOf(
                    encodeMp4Box("©too", dataBox(1, "Lavf")),
                    encodeMp4Box("©nam", dataBox(1, "Viejo")),
                ),
            ),
        )

        val merged = IlstBox.merge(
            parseSingleMp4Box(existing).payload,
            Mp4Tags(title = "Nuevo"),
        )
        val items = itemsOf(merged)

        assertEquals(listOf("©too", "©nam"), items.map { it.type })
        assertEquals("Nuevo", textOf(items[1]))
        assertEquals(1, items.count { it.type == "©nam" })
    }

    @Test
    fun `merge agrega la portada a un ilst que sólo tenía título`() {
        val existing = encodeMp4Box(
            "ilst",
            encodeMp4Box("©nam", dataBox(1, "Libro")),
        )

        val merged = IlstBox.merge(
            parseSingleMp4Box(existing).payload,
            Mp4Tags(cover = CoverArt.from(JPEG)),
        )
        val items = itemsOf(merged)

        assertEquals(listOf("©nam", "covr"), items.map { it.type })
        assertEquals(13, dataTypeOf(items[1]))
    }

    private val JPEG = byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0xFF.toByte())

    private fun ByteArray.toHex(): String =
        joinToString(" ") { "%02x".format(it.toInt() and 0xFF) }

    private fun itemsOf(box: ByteArray): List<Mp4Box> =
        parseSingleMp4Box(box).let { ilst -> parseMp4Boxes(ilst.payload) }

    private fun dataOf(item: Mp4Box): Mp4Box =
        parseMp4Boxes(item.payload).single { it.type == "data" }

    private fun dataTypeOf(item: Mp4Box): Int =
        ByteBuffer.wrap(dataOf(item).payload).order(ByteOrder.BIG_ENDIAN).int

    private fun dataPayloadOf(item: Mp4Box): ByteArray {
        val data = dataOf(item)
        return data.payload.copyOfRange(8, data.payload.size)
    }

    private fun textOf(item: Mp4Box): String =
        String(dataPayloadOf(item), Charsets.UTF_8)

    private fun dataBox(dataType: Int, text: String): ByteArray =
        dataBox(dataType, text.toByteArray(Charsets.UTF_8))

    private fun dataBox(dataType: Int, payload: ByteArray): ByteArray {
        val header = ByteArray(8)
        writeInt(header, 0, dataType)
        writeInt(header, 4, 0)
        return encodeMp4Box("data", header + payload)
    }
}
