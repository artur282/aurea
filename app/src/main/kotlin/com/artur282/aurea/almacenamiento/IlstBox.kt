package com.artur282.aurea.almacenamiento

/**
 * Portada incrustable en `covr`. Sólo JPEG (tipo 13) y PNG (tipo 14), que son
 * los formatos que reconocen iTunes, Apple Books y la mayoría de reproductores.
 * WebP, GIF o SVG se descartan en vez de anunciar una portada que no se verá.
 */
internal class CoverArt private constructor(
    val bytes: ByteArray,
    val dataType: Int,
) {

    companion object {
        const val JPEG_TYPE = 13
        const val PNG_TYPE = 14

        /** Detecta el tipo por los bytes mágicos; `null` si no es JPEG ni PNG. */
        fun from(bytes: ByteArray): CoverArt? = when {
            isJpeg(bytes) -> CoverArt(bytes, JPEG_TYPE)
            isPng(bytes) -> CoverArt(bytes, PNG_TYPE)
            else -> null
        }

        private fun isJpeg(bytes: ByteArray): Boolean =
            bytes.size >= 3 &&
                bytes[0] == 0xFF.toByte() &&
                bytes[1] == 0xD8.toByte() &&
                bytes[2] == 0xFF.toByte()

        private fun isPng(bytes: ByteArray): Boolean =
            bytes.size >= 8 &&
                bytes[0] == 0x89.toByte() &&
                bytes[1] == 0x50.toByte() &&
                bytes[2] == 0x4E.toByte() &&
                bytes[3] == 0x47.toByte() &&
                bytes[4] == 0x0D.toByte() &&
                bytes[5] == 0x0A.toByte() &&
                bytes[6] == 0x1A.toByte() &&
                bytes[7] == 0x0A.toByte()
    }
}

/**
 * Etiquetas iTunes que se escriben en `moov/udta/meta/ilst`: título, autor y
 * portada. Un campo `null` no se escribe.
 */
internal data class Mp4Tags(
    val title: String? = null,
    val artist: String? = null,
    val cover: CoverArt? = null,
) {
    val isEmpty: Boolean
        get() = title == null && artist == null && cover == null
}

/**
 * Caja `ilst` de iTunes con `©nam` (título), `©ART` (autor) y `covr`
 * (portada).
 *
 * Cada etiqueta es una caja cuyo único hijo es una caja `data`:
 * ```
 * data (size + 'data')
 *   type/flags  (4 bytes: versión 0 y tipo 1=UTF-8, 13=JPEG, 14=PNG)
 *   locale      (4 bytes, 0)
 *   contenido
 * ```
 *
 * [merge] conserva las etiquetas que no gestionamos (p. ej. `©too`) y
 * reemplaza las nuestras sin duplicarlas.
 */
internal class IlstBox(private val tags: Mp4Tags) {

    fun toBytes(): ByteArray = encodeMp4Box(TYPE, buildItems(tags))

    companion object {
        const val TYPE = "ilst"
        const val TAG_TITLE = "©nam"
        const val TAG_ARTIST = "©ART"
        const val TAG_COVER = "covr"

        private const val DATA_TYPE_UTF8 = 1

        /**
         * Reconstruye el contenido de un `ilst` existente: mantiene el orden y
         * las cajas desconocidas, y sustituye (o agrega) las tres etiquetas.
         */
        fun merge(existingPayload: ByteArray, tags: Mp4Tags): ByteArray {
            val items = parseMp4Boxes(existingPayload).toMutableList()
            tags.title?.let { replaceItem(items, TAG_TITLE, utf8Data(it)) }
            tags.artist?.let { replaceItem(items, TAG_ARTIST, utf8Data(it)) }
            tags.cover?.let { replaceItem(items, TAG_COVER, coverData(it)) }
            return encodeMp4Box(TYPE, concatBoxes(items))
        }

        private fun buildItems(tags: Mp4Tags): ByteArray {
            val items = mutableListOf<Mp4Box>()
            tags.title?.let { items += Mp4Box(TAG_TITLE, utf8Data(it)) }
            tags.artist?.let { items += Mp4Box(TAG_ARTIST, utf8Data(it)) }
            tags.cover?.let { items += Mp4Box(TAG_COVER, coverData(it)) }
            return concatBoxes(items)
        }

        private fun replaceItem(items: MutableList<Mp4Box>, type: String, payload: ByteArray) {
            val first = items.indexOfFirst { it.type == type }
            val replacement = Mp4Box(type, payload)
            if (first < 0) {
                items += replacement
                return
            }
            items[first] = replacement
            var index = items.lastIndex
            while (index > first) {
                if (items[index].type == type) items.removeAt(index)
                index--
            }
        }

        private fun utf8Data(text: String): ByteArray =
            dataBox(DATA_TYPE_UTF8, text.toByteArray(Charsets.UTF_8))

        private fun coverData(cover: CoverArt): ByteArray =
            dataBox(cover.dataType, cover.bytes)

        private fun dataBox(dataType: Int, payload: ByteArray): ByteArray {
            val header = ByteArray(8)
            writeInt(header, 0, dataType)
            writeInt(header, 4, 0)
            return encodeMp4Box("data", header + payload)
        }
    }
}
