package com.artur282.aurea.almacenamiento

/**
 * Cajas MP4 mínimas para los tests JVM del editor y de `chpl`/`ilst`: se
 * construyen a mano, sin códecs ni dispositivo, y se vuelven a parsear para
 * afirmar sobre bytes exactos.
 */
internal data class FixtureBox(
    val start: Int,
    val headerSize: Int,
    val size: Int,
    val type: String,
)

internal fun fixtureBox(type: String, payload: ByteArray): ByteArray {
    val out = ByteArray(FIXTURE_HEADER_BYTES + payload.size)
    writeUInt32(out, 0, out.size.toLong())
    type.toByteArray(Charsets.ISO_8859_1).copyInto(out, 4)
    payload.copyInto(out, FIXTURE_HEADER_BYTES)
    return out
}

internal fun fixtureU32(value: Int): ByteArray = ByteArray(4).also { writeUInt32(it, 0, value.toLong()) }

internal fun fixtureU32(value: Long): ByteArray = ByteArray(4).also { writeUInt32(it, 0, value) }

internal fun fixtureBoxes(
    bytes: ByteArray,
    start: Int = 0,
    end: Int = bytes.size,
): List<FixtureBox> {
    val boxes = mutableListOf<FixtureBox>()
    var position = start
    while (position < end) {
        val size = readUInt32(bytes, position).toInt()
        val type = String(bytes, position + 4, 4, Charsets.ISO_8859_1)
        require(size >= FIXTURE_HEADER_BYTES && position + size <= end) {
            "Fixture MP4 inválida: caja '$type' de $size bytes en $position"
        }
        boxes += FixtureBox(position, FIXTURE_HEADER_BYTES, size, type)
        position += size
    }
    return boxes
}

internal fun fixtureChild(bytes: ByteArray, parent: FixtureBox, type: String): FixtureBox =
    fixtureBoxes(bytes, parent.start + parent.headerSize, parent.start + parent.size)
        .single { it.type == type }

internal fun fixtureRecord(bytes: ByteArray, box: FixtureBox): ByteArray =
    bytes.copyOfRange(box.start, box.start + box.size)

private const val FIXTURE_HEADER_BYTES = 8
