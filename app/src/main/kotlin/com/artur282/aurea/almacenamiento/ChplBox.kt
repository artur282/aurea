package com.artur282.aurea.almacenamiento

import java.io.ByteArrayOutputStream

/**
 * Marca de capítulo con su inicio en unidades de 100 ns, la unidad que usa la
 * caja `chpl` de Nero.
 */
internal data class ChapterMark(
    val start100Ns: Long,
    val title: String,
)

/**
 * Caja `chpl` (capítulos de Nero): la leen VLC, mpv, foobar2000, mutagen y
 * FFmpeg, y es la vía sin dependencias para que un `.m4b` muestre capítulos sin
 * inventar una pista de texto.
 *
 * Estructura (FullBox, versión 1):
 * ```
 * size + 'chpl'
 * version=1 + flags=0        (4 bytes)
 * reserved                   (4 bytes)
 * chapterCount               (1 byte)
 * por capítulo:
 *   start                    (8 bytes, 100 ns)
 *   titleLength              (1 byte, UTF-8)
 *   title                    (titleLength bytes)
 * ```
 *
 * FFmpeg sólo lee el campo reservado cuando `version != 0`, por eso se escribe
 * la versión 1 completa. El título se trunca a 255 bytes **sin partir un
 * carácter UTF-8**: un título mojibake es peor que uno corto.
 */
internal class ChplBox(private val chapters: List<ChapterMark>) {

    fun toBytes(): ByteArray {
        require(chapters.size <= MAX_CHAPTERS) {
            "chpl admite como máximo $MAX_CHAPTERS capítulos y hay ${chapters.size}"
        }
        val body = ByteArrayOutputStream()
        body.write(intBytes(VERSION shl 24))
        body.write(intBytes(0))
        body.write(chapters.size)
        chapters.forEach { mark ->
            require(mark.start100Ns >= 0) {
                "El inicio del capítulo '${mark.title}' es negativo: ${mark.start100Ns}"
            }
            body.write(longBytes(mark.start100Ns))
            val title = utf8TitleBytes(mark.title)
            body.write(title.size)
            body.write(title, 0, title.size)
        }
        return encodeMp4Box(TYPE, body.toByteArray())
    }

    companion object {
        const val TYPE = "chpl"

        /** El contador de capítulos es un único byte. */
        const val MAX_CHAPTERS = 255

        /** El largo del título es un único byte. */
        const val MAX_TITLE_BYTES = 255

        private const val VERSION = 1
    }
}

/**
 * Codifica [title] en UTF-8 y lo recorta a [maxBytes] sin dejar una secuencia
 * multibyte a medias: si el byte límite cae dentro de un carácter, se descarta
 * el carácter completo.
 */
internal fun utf8TitleBytes(title: String, maxBytes: Int = ChplBox.MAX_TITLE_BYTES): ByteArray {
    val bytes = title.toByteArray(Charsets.UTF_8)
    if (bytes.size <= maxBytes) return bytes
    var end = maxBytes
    while (end > 0 && (bytes[end].toInt() and 0xC0) == 0x80) end--
    return bytes.copyOf(end)
}

private fun intBytes(value: Int): ByteArray {
    val out = ByteArray(4)
    writeInt(out, 0, value)
    return out
}

private fun longBytes(value: Long): ByteArray {
    val out = ByteArray(8)
    writeInt64(out, 0, value)
    return out
}
