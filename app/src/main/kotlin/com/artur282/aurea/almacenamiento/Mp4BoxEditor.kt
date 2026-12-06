package com.artur282.aurea.almacenamiento

/**
 * Editor mínimo y puro de cajas MP4: inserta capítulos `chpl` y metadatos
 * iTunes (`udta/meta/ilst`) en un `moov` ya muxado, y ajusta los offsets de
 * chunks si el `moov` crece antes del `mdat`.
 *
 * No conoce Android ni el sistema de archivos: recibe y devuelve bytes, así que
 * toda la lógica delicada (tamaños, FullBox, orden de hijos, UTF-8) se prueba
 * en la JVM.
 */
internal object Mp4BoxEditor {

    private val CONTAINER_TYPES = setOf(
        "trak",
        "mdia",
        "minf",
        "stbl",
        "edts",
        "dinf",
        "udta",
        "mvex",
    )

    /**
     * Devuelve un `moov` nuevo con `udta/chpl` y, si [tags] tiene algo,
     * `udta/meta/ilst`.
     *
     * Si el `udta` ya existe se respeta todo su contenido salvo `chpl` (que se
     * reemplaza) y las tres etiquetas que gestionamos; si `meta` no existe se
     * agrega con su `hdlr` mdir.
     */
    fun addMetadata(
        moov: ByteArray,
        chapters: List<ChapterMark>,
        tags: Mp4Tags,
    ): ByteArray {
        val moovBox = parseSingleMp4Box(moov)
        require(moovBox.type == "moov") {
            "Se esperaba una caja moov y llegó '${moovBox.type}'"
        }
        val children = parseMp4Boxes(moovBox.payload).toMutableList()
        val chpl = parseSingleMp4Box(ChplBox(chapters).toBytes()).payload
        val udtaIndex = children.indexOfFirst { it.type == "udta" }
        val udtaPayload = if (udtaIndex >= 0) children[udtaIndex].payload else ByteArray(0)
        val udta = updateUdta(udtaPayload, chpl, tags)
        if (udtaIndex >= 0) {
            children[udtaIndex] = Mp4Box("udta", udta)
        } else {
            children += Mp4Box("udta", udta)
        }
        return encodeMp4Box("moov", concatBoxes(children))
    }

    /**
     * Suma [delta] a todos los `stco`/`co64` del `moov`. Se usa cuando el
     * `moov` original estaba antes del `mdat` y creció: sin este ajuste los
     * chunks apuntarían a bytes que ya no son suyos.
     */
    fun shiftChunkOffsets(moov: ByteArray, delta: Long): ByteArray {
        require(delta != 0L) { "El ajuste de offsets no puede ser cero" }
        val moovBox = parseSingleMp4Box(moov)
        require(moovBox.type == "moov") {
            "Se esperaba una caja moov y llegó '${moovBox.type}'"
        }
        return encodeMp4Box("moov", shiftContainer(moovBox.payload, delta))
    }

    private fun updateUdta(
        payload: ByteArray,
        chplPayload: ByteArray,
        tags: Mp4Tags,
    ): ByteArray {
        val children = if (payload.isEmpty()) {
            mutableListOf()
        } else {
            parseMp4Boxes(payload).toMutableList()
        }
        replaceBox(children, ChplBox.TYPE, chplPayload)
        if (!tags.isEmpty) {
            val metaIndex = children.indexOfFirst { it.type == "meta" }
            if (metaIndex >= 0) {
                children[metaIndex] = Mp4Box("meta", mergeMeta(children[metaIndex].payload, tags))
            } else {
                children += Mp4Box("meta", newMeta(tags))
            }
        }
        return concatBoxes(children)
    }

    private fun newMeta(tags: Mp4Tags): ByteArray {
        val header = ByteArray(4)
        return header + Mp4Box("hdlr", hdlrPayload()).toBytes() + IlstBox(tags).toBytes()
    }

    private fun mergeMeta(payload: ByteArray, tags: Mp4Tags): ByteArray {
        require(payload.size >= 4) { "Caja meta sin versión/flags" }
        val header = payload.copyOfRange(0, 4)
        val children = parseMp4Boxes(payload, start = 4).toMutableList()
        if (children.none { it.type == "hdlr" }) {
            children.add(0, Mp4Box("hdlr", hdlrPayload()))
        }
        val ilstIndex = children.indexOfFirst { it.type == IlstBox.TYPE }
        if (ilstIndex >= 0) {
            children[ilstIndex] = parseSingleMp4Box(
                IlstBox.merge(children[ilstIndex].payload, tags),
            )
        } else {
            val ilst = parseSingleMp4Box(IlstBox(tags).toBytes()).payload
            children += Mp4Box(IlstBox.TYPE, ilst)
        }
        return header + concatBoxes(children)
    }

    /**
     * `hdlr` de iTunes para metadatos: `pre_defined=0`, handler `mdir`,
     * reserved `appl` + 8 ceros.
     */
    private fun hdlrPayload(): ByteArray {
        val out = ByteArray(24)
        writeInt(out, 0, 0)
        writeInt(out, 4, 0)
        "mdir".toByteArray(Charsets.ISO_8859_1).copyInto(out, 8)
        "appl".toByteArray(Charsets.ISO_8859_1).copyInto(out, 12)
        return out
    }

    private fun replaceBox(children: MutableList<Mp4Box>, type: String, payload: ByteArray) {
        val index = children.indexOfFirst { it.type == type }
        val box = Mp4Box(type, payload)
        if (index >= 0) children[index] = box else children += box
    }

    private fun shiftContainer(payload: ByteArray, delta: Long): ByteArray =
        concatBoxes(
            parseMp4Boxes(payload).map { child ->
                when {
                    child.type == "stco" -> Mp4Box(
                        "stco",
                        shiftedOffsets(child.payload, delta, entryWidth = 4),
                    )

                    child.type == "co64" -> Mp4Box(
                        "co64",
                        shiftedOffsets(child.payload, delta, entryWidth = 8),
                    )

                    child.type in CONTAINER_TYPES -> Mp4Box(
                        child.type,
                        shiftContainer(child.payload, delta),
                    )

                    else -> child
                }
            },
        )

    private fun shiftedOffsets(payload: ByteArray, delta: Long, entryWidth: Int): ByteArray {
        require(payload.size >= 8) { "Tabla de offsets truncada" }
        val count = readUInt32(payload, 4)
        val entriesStart = 8L
        val required = entriesStart + count * entryWidth
        require(required <= payload.size) {
            "Tabla de offsets con $count entradas no entra en ${payload.size} bytes"
        }
        val out = payload.copyOf()
        for (index in 0 until count.toInt()) {
            val at = (entriesStart + index * entryWidth).toInt()
            val current = if (entryWidth == 4) {
                readUInt32(out, at)
            } else {
                readInt64(out, at)
            }
            val shifted = current + delta
            require(shifted >= 0) {
                "El offset $current quedaría negativo con el ajuste $delta"
            }
            if (entryWidth == 4) {
                require(shifted <= 0xFFFFFFFFL) {
                    "El offset $current no entra en 32 bits tras el ajuste $delta"
                }
                writeUInt32(out, at, shifted)
            } else {
                writeInt64(out, at, shifted)
            }
        }
        return out
    }
}
