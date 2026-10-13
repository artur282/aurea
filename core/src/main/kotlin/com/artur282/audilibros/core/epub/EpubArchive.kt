package com.artur282.audilibros.core.epub

import java.io.ByteArrayInputStream
import java.net.URLDecoder
import java.util.zip.ZipInputStream

/**
 * Lee un EPUB (ZIP) entero en memoria como mapa ruta → contenido.
 *
 * Las claves son rutas normalizadas: sin `./` inicial, con `/` como separador y
 * los escapes por ciento decodificados en UTF-8 (`OEBPS/Text/A%20b.xhtml` pasa
 * a `OEBPS/Text/A b.xhtml`). Las entradas de directorio no se incluyen. Un
 * nombre con escapes malformados se deja tal cual en vez de romper el libro.
 */
object EpubArchive {

    /** Devuelve todas las entradas del EPUB indexadas por ruta normalizada. */
    fun open(bytes: ByteArray): Map<String, ByteArray> {
        val entries = linkedMapOf<String, ByteArray>()
        ZipInputStream(ByteArrayInputStream(bytes)).use { zip ->
            var entry = zip.nextEntry
            while (entry != null) {
                if (!entry.isDirectory) {
                    entries[normalize(entry.name)] = zip.readBytes()
                }
                zip.closeEntry()
                entry = zip.nextEntry
            }
        }
        return entries
    }

    private fun normalize(name: String): String =
        decodePercentEscapes(name).replace('\\', '/').removePrefix("./")

    private fun decodePercentEscapes(path: String): String = try {
        URLDecoder.decode(path.replace("+", "%2B"), "UTF-8")
    } catch (_: IllegalArgumentException) {
        path
    }
}
