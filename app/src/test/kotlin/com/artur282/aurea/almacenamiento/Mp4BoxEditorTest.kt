package com.artur282.aurea.almacenamiento

import java.nio.ByteBuffer
import java.nio.ByteOrder
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * El editor inyecta `chpl` y `meta/ilst` en el `moov` real que produce
 * `MediaMuxer`: tiene que agregar `udta` si falta, respetar lo que ya existe y
 * ajustar los offsets si el `moov` crece antes del `mdat`.
 */
class Mp4BoxEditorTest {

    @Test
    fun `agrega udta con chpl y meta cuando el moov no tiene ninguno`() {
        val result = Mp4BoxEditor.addMetadata(
            moov(mvhd()),
            listOf(ChapterMark(0, "Uno"), ChapterMark(10_000_000, "Dos")),
            Mp4Tags(title = "Libro", artist = "Autora", cover = CoverArt.from(JPEG)),
        )

        val moovBox = parseSingleMp4Box(result)
        assertEquals("moov", moovBox.type)
        val children = parseMp4Boxes(moovBox.payload)
        assertEquals(listOf("mvhd", "udta"), children.map { it.type })

        val udta = parseMp4Boxes(children[1].payload)
        assertEquals(listOf("chpl", "meta"), udta.map { it.type })

        val metaChildren = parseMp4Boxes(udta[1].payload, start = 4)
        assertEquals(listOf("hdlr", "ilst"), metaChildren.map { it.type })
        val ilst = parseMp4Boxes(metaChildren[1].payload)
        assertEquals(listOf("©nam", "©ART", "covr"), ilst.map { it.type })
        assertEquals("Libro", textOf(ilst[0]))
        assertEquals("Autora", textOf(ilst[1]))

        assertEquals(listOf("Uno", "Dos"), chplTitles(udta[0].payload))
        assertEquals(listOf(0L, 10_000_000L), chplStarts(udta[0].payload))
    }

    @Test
    fun `sin etiquetas sólo agrega chpl y no inventa meta`() {
        val result = Mp4BoxEditor.addMetadata(
            moov(mvhd()),
            listOf(ChapterMark(0, "Uno")),
            Mp4Tags(),
        )

        val udta = parseMp4Boxes(parseSingleMp4Box(result).payload)[1]
        assertEquals(listOf("chpl"), parseMp4Boxes(udta.payload).map { it.type })
    }

    @Test
    fun `reemplaza el chpl de un udta existente sin duplicarlo`() {
        val oldUdta = encodeMp4Box(
            "udta",
            ChplBox(listOf(ChapterMark(0, "Viejo"))).toBytes(),
        )
        val original = moov(concatBytes(listOf(mvhd(), oldUdta)))

        val result = Mp4BoxEditor.addMetadata(
            original,
            listOf(ChapterMark(0, "Nuevo")),
            Mp4Tags(title = "Título"),
        )

        val udta = parseMp4Boxes(parseSingleMp4Box(result).payload)[1]
        val udtaChildren = parseMp4Boxes(udta.payload)
        assertEquals(1, udtaChildren.count { it.type == "chpl" })
        assertEquals(listOf("Nuevo"), chplTitles(udtaChildren.first { it.type == "chpl" }.payload))
    }

    @Test
    fun `conserva el hdlr y las etiquetas ajenas de un meta existente`() {
        val customHdlr = encodeMp4Box("hdlr", ByteArray(24) { 7 })
        val oldIlst = encodeMp4Box(
            "ilst",
            encodeMp4Box("©too", dataBox(1, "Lavf")),
        )
        val metaPayload = concatBytes(listOf(ByteArray(4), customHdlr, oldIlst))
        val oldUdta = encodeMp4Box("udta", encodeMp4Box("meta", metaPayload))

        val result = Mp4BoxEditor.addMetadata(
            moov(concatBytes(listOf(mvhd(), oldUdta))),
            listOf(ChapterMark(0, "Uno")),
            Mp4Tags(title = "Nuevo"),
        )

        val udta = parseMp4Boxes(parseSingleMp4Box(result).payload)[1]
        val meta = parseMp4Boxes(udta.payload).first { it.type == "meta" }
        val metaChildren = parseMp4Boxes(meta.payload, start = 4)
        assertArrayEquals(customHdlr, metaChildren[0].toBytes())
        assertEquals(
            listOf("©too", "©nam"),
            parseMp4Boxes(metaChildren[1].payload).map { it.type },
        )
    }

    @Test
    fun `agrega hdlr si el meta existente no lo tiene`() {
        val oldIlst = encodeMp4Box("ilst", encodeMp4Box("©too", dataBox(1, "Lavf")))
        val oldUdta = encodeMp4Box(
            "udta",
            encodeMp4Box("meta", concatBytes(listOf(ByteArray(4), oldIlst))),
        )

        val result = Mp4BoxEditor.addMetadata(
            moov(concatBytes(listOf(mvhd(), oldUdta))),
            listOf(ChapterMark(0, "Uno")),
            Mp4Tags(title = "Nuevo"),
        )

        val meta = parseMp4Boxes(parseSingleMp4Box(result).payload)[1]
            .let { parseMp4Boxes(it.payload).first { child -> child.type == "meta" } }
        val metaChildren = parseMp4Boxes(meta.payload, start = 4)
        assertEquals(listOf("hdlr", "ilst"), metaChildren.map { it.type })
        assertEquals(
            listOf("©too", "©nam"),
            parseMp4Boxes(metaChildren[1].payload).map { it.type },
        )
    }

    @Test
    fun `desplaza los stco anidados cuando el moov crece`() {
        val original = moovConTabla(stcoTable(listOf(100, 200)))

        val shifted = Mp4BoxEditor.shiftChunkOffsets(original, 50)

        assertEquals(listOf(150L, 250L), stcoOffsets(shifted))
    }

    @Test
    fun `desplaza también los co64`() {
        val original = moovConTabla(co64Table(listOf(0x1_0000_0000L, 0x2_0000_0000L)))

        val shifted = Mp4BoxEditor.shiftChunkOffsets(original, 7)

        assertEquals(
            listOf(0x1_0000_0007L, 0x2_0000_0007L),
            stcoOffsets(shifted),
        )
    }

    @Test
    fun `falla si un offset de 32 bits se desborda`() {
        val original = moovConTabla(stcoTable(listOf(0xFFFF_FFF0L)))

        assertThrows(IllegalArgumentException::class.java) {
            Mp4BoxEditor.shiftChunkOffsets(original, 0x20)
        }
    }

    @Test
    fun `falla si un offset co64 queda negativo`() {
        val original = moovConTabla(co64Table(listOf(1L)))

        assertThrows(IllegalArgumentException::class.java) {
            Mp4BoxEditor.shiftChunkOffsets(original, -2)
        }
    }

    @Test
    fun `rechaza un moov que no es moov`() {
        assertThrows(IllegalArgumentException::class.java) {
            Mp4BoxEditor.addMetadata(
                encodeMp4Box("mdat", ByteArray(4)),
                listOf(ChapterMark(0, "Uno")),
                Mp4Tags(),
            )
        }
    }

    private val JPEG = byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0xFF.toByte())

    private fun mvhd(): ByteArray = encodeMp4Box("mvhd", ByteArray(16))

    private fun moov(vararg children: ByteArray): ByteArray =
        encodeMp4Box("moov", concatBytes(children.toList()))

    private fun moovConTabla(table: ByteArray): ByteArray {
        val stbl = encodeMp4Box("stbl", table)
        val minf = encodeMp4Box("minf", stbl)
        val mdia = encodeMp4Box("mdia", minf)
        val trak = encodeMp4Box("trak", mdia)
        return moov(mvhd(), trak)
    }

    private fun stcoTable(offsets: List<Long>): ByteArray =
        encodeMp4FullBox("stco", 0, 0, offsetsPayload(offsets, width = 4))

    private fun co64Table(offsets: List<Long>): ByteArray =
        encodeMp4FullBox("co64", 0, 0, offsetsPayload(offsets, width = 8))

    private fun offsetsPayload(offsets: List<Long>, width: Int): ByteArray {
        val buffer = ByteBuffer.allocate(4 + offsets.size * width).order(ByteOrder.BIG_ENDIAN)
        buffer.putInt(offsets.size)
        offsets.forEach { offset ->
            if (width == 4) buffer.putInt(offset.toInt()) else buffer.putLong(offset)
        }
        return buffer.array()
    }

    private fun stcoOffsets(moov: ByteArray): List<Long> {
        val moovBox = parseSingleMp4Box(moov)
        val trak = parseMp4Boxes(moovBox.payload).first { it.type == "trak" }
        val mdia = parseMp4Boxes(trak.payload).first { it.type == "mdia" }
        val minf = parseMp4Boxes(mdia.payload).first { it.type == "minf" }
        val stbl = parseMp4Boxes(minf.payload).first { it.type == "stbl" }
        val table = parseMp4Boxes(stbl.payload).first {
            it.type == "stco" || it.type == "co64"
        }
        val buffer = ByteBuffer.wrap(table.payload).order(ByteOrder.BIG_ENDIAN)
        buffer.int
        val count = buffer.int
        return if (table.type == "stco") {
            (0 until count).map { buffer.int.toLong() and 0xFFFFFFFFL }
        } else {
            (0 until count).map { buffer.long }
        }
    }

    private fun dataBox(dataType: Int, text: String): ByteArray {
        val header = ByteArray(8)
        writeInt(header, 0, dataType)
        writeInt(header, 4, 0)
        return encodeMp4Box("data", header + text.toByteArray(Charsets.UTF_8))
    }

    private fun textOf(item: Mp4Box): String {
        val data = parseMp4Boxes(item.payload).single { it.type == "data" }
        return String(data.payload.copyOfRange(8, data.payload.size), Charsets.UTF_8)
    }

    private fun chplTitles(payload: ByteArray): List<String> = chplFields(payload).map { it.second }

    private fun chplStarts(payload: ByteArray): List<Long> = chplFields(payload).map { it.first }

    private fun chplFields(payload: ByteArray): List<Pair<Long, String>> {
        val buffer = ByteBuffer.wrap(payload).order(ByteOrder.BIG_ENDIAN)
        buffer.position(4 + 4)
        val count = buffer.get().toInt() and 0xFF
        return (0 until count).map {
            val start = buffer.long
            val length = buffer.get().toInt() and 0xFF
            val title = ByteArray(length)
            buffer.get(title)
            start to String(title, Charsets.UTF_8)
        }
    }
}
