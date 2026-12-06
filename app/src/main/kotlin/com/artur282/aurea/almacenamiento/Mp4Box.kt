package com.artur282.aurea.almacenamiento

/**
 * Caja ISO-BMFF mínima: cabecera `size`+`type` y contenido sin cabecera.
 *
 * Es el ladrillo con el que [Mp4BoxEditor] reconstruye `moov` sin una librería
 * de MP4. Al parsear se admite la cabecera de 64 bits (`size == 1`); al
 * reconstruir se escribe siempre la de 32 bits porque `moov` y sus hijos son
 * pequeños (como mucho, la portada incrustada).
 */
internal class Mp4Box(
    val type: String,
    val payload: ByteArray,
) {

    fun toBytes(): ByteArray = encodeMp4Box(type, payload)
}

/** Cabecera mínima de una caja ISO-BMFF. */
internal const val MP4_BOX_HEADER_SIZE = 8

private const val MP4_LARGE_BOX_HEADER_SIZE = 16

/** Serializa una caja con el [payload] indicado (sin cabecera). */
internal fun encodeMp4Box(type: String, payload: ByteArray): ByteArray {
    require(type.length == 4) { "Tipo de caja MP4 inválido: '$type'" }
    val out = ByteArray(MP4_BOX_HEADER_SIZE + payload.size)
    writeInt(out, 0, out.size)
    type.toByteArray(Charsets.ISO_8859_1).copyInto(out, 4)
    payload.copyInto(out, MP4_BOX_HEADER_SIZE)
    return out
}

/** Serializa una FullBox: cuatro bytes de `version`+`flags` antes del contenido. */
internal fun encodeMp4FullBox(
    type: String,
    version: Int,
    flags: Int,
    payload: ByteArray,
): ByteArray {
    require(version in 0..0xFF) { "Versión de caja fuera de rango: $version" }
    require(flags in 0..0xFFFFFF) { "Flags de caja fuera de rango: $flags" }
    val header = ByteArray(4)
    writeInt(header, 0, (version shl 24) or flags)
    return encodeMp4Box(type, header + payload)
}

/**
 * Cajas hijas de [bytes] entre [start] (inclusive) y [end] (exclusivo).
 *
 * @throws IllegalArgumentException si una caja está truncada o se sale del
 *   contenedor; un `moov` mal formado nunca debe producir metadatos a medias.
 */
internal fun parseMp4Boxes(
    bytes: ByteArray,
    start: Int = 0,
    end: Int = bytes.size,
): List<Mp4Box> {
    val boxes = mutableListOf<Mp4Box>()
    var offset = start
    while (offset < end) {
        require(end - offset >= MP4_BOX_HEADER_SIZE) {
            "Caja MP4 truncada: quedan ${end - offset} bytes en $offset"
        }
        val size32 = readUInt32(bytes, offset)
        val type = String(bytes, offset + 4, 4, Charsets.ISO_8859_1)
        val headerSize: Int
        val size: Long = when (size32) {
            0L -> {
                headerSize = MP4_BOX_HEADER_SIZE
                (end - offset).toLong()
            }

            1L -> {
                require(end - offset >= MP4_LARGE_BOX_HEADER_SIZE) {
                    "Caja '$type' con cabecera de 64 bits truncada"
                }
                headerSize = MP4_LARGE_BOX_HEADER_SIZE
                readInt64(bytes, offset + 8)
            }

            else -> {
                headerSize = MP4_BOX_HEADER_SIZE
                size32
            }
        }
        require(size >= headerSize) { "Caja '$type' con tamaño inválido: $size" }
        require(size <= (end - offset).toLong()) {
            "Caja '$type' se sale del contenedor: $size bytes en $offset"
        }
        val boxEnd = offset + size.toInt()
        boxes += Mp4Box(type, bytes.copyOfRange(offset + headerSize, boxEnd))
        offset = boxEnd
    }
    return boxes
}

/** La única caja de [bytes]; falla si hay cero o más de una. */
internal fun parseSingleMp4Box(bytes: ByteArray): Mp4Box =
    parseMp4Boxes(bytes).singleOrNull()
        ?: error("Se esperaba una única caja MP4 y hay otra cantidad")

/** Copia todas las cajas serializadas en un solo `ByteArray`. */
internal fun concatBoxes(boxes: List<Mp4Box>): ByteArray =
    concatBytes(boxes.map { it.toBytes() })

/** Une varios fragmentos en un único array. */
internal fun concatBytes(chunks: List<ByteArray>): ByteArray {
    val total = chunks.sumOf { it.size }
    val out = ByteArray(total)
    var offset = 0
    chunks.forEach { chunk ->
        chunk.copyInto(out, offset)
        offset += chunk.size
    }
    return out
}

/** Lee un entero sin signo de 32 bits en orden big-endian. */
internal fun readUInt32(bytes: ByteArray, offset: Int): Long =
    ((bytes[offset].toLong() and 0xFF) shl 24) or
        ((bytes[offset + 1].toLong() and 0xFF) shl 16) or
        ((bytes[offset + 2].toLong() and 0xFF) shl 8) or
        (bytes[offset + 3].toLong() and 0xFF)

/** Lee un entero de 64 bits en orden big-endian. */
internal fun readInt64(bytes: ByteArray, offset: Int): Long =
    (readUInt32(bytes, offset) shl 32) or readUInt32(bytes, offset + 4)

/** Escribe un entero con signo de 32 bits. */
internal fun writeInt(bytes: ByteArray, offset: Int, value: Int) {
    bytes[offset] = (value ushr 24).toByte()
    bytes[offset + 1] = (value ushr 16).toByte()
    bytes[offset + 2] = (value ushr 8).toByte()
    bytes[offset + 3] = value.toByte()
}

/** Escribe un entero sin signo de 32 bits. */
internal fun writeUInt32(bytes: ByteArray, offset: Int, value: Long) {
    require(value in 0..0xFFFFFFFFL) { "Valor fuera de 32 bits: $value" }
    writeInt(bytes, offset, value.toInt())
}

/** Escribe un entero de 64 bits en orden big-endian. */
internal fun writeInt64(bytes: ByteArray, offset: Int, value: Long) {
    writeInt(bytes, offset, (value ushr 32).toInt())
    writeInt(bytes, offset + 4, value.toInt())
}
