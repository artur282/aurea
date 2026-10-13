package com.artur282.audilibros.biblioteca

import com.artur282.audilibros.core.epub.CoverImage
import java.io.File
import java.nio.file.Files
import java.nio.file.StandardCopyOption

/**
 * Portadas importadas dentro del almacenamiento privado de la app.
 *
 * Cada portada vive en `filesDir/covers/<bookId>.<ext>`, con la extensión
 * derivada del tipo MIME. Al guardar se escribe `<bookId>.<ext>.part` y se
 * renombra atómicamente; guardar con otra extensión borra la anterior para que
 * un libro no acumule portadas huérfanas.
 *
 * La lectura (`coverOf`) no decodifica nada: devuelve el fichero para que la UI
 * lo decodifique con `BitmapFactory` (decisión de la fase 4, sin dependencias
 * nuevas).
 */
class CoverStore(root: File) {

    /** Raíz de las portadas (`filesDir/covers`). */
    val coversRoot: File = File(root, COVERS_DIR)

    /** Guarda [cover] como portada de [bookId] y devuelve el fichero escrito. */
    fun save(bookId: String, cover: CoverImage): File {
        val target = coverFile(bookId, cover.mediaType)
        target.parentFile?.mkdirs()
        val partial = File(target.parentFile, "${target.name}$PARTIAL_SUFFIX")
        partial.writeBytes(cover.bytes)
        Files.move(
            partial.toPath(),
            target.toPath(),
            StandardCopyOption.REPLACE_EXISTING,
            StandardCopyOption.ATOMIC_MOVE,
        )
        removeOlderCover(bookId, keep = target)
        return target
    }

    /** Portada ya instalada de [bookId], o `null` si no hay ninguna. */
    fun coverOf(bookId: String): File? =
        coversRoot.listFiles()?.firstOrNull { it.isFile && it.name.startsWith("$bookId.") }

    private fun coverFile(bookId: String, mediaType: String): File =
        File(coversRoot, "$bookId.${extensionOf(mediaType)}")

    private fun removeOlderCover(bookId: String, keep: File) {
        coversRoot.listFiles()
            ?.filter { it.isFile && it.name.startsWith("$bookId.") && it != keep }
            ?.forEach { it.delete() }
    }

    private fun extensionOf(mediaType: String): String =
        EXTENSIONS_BY_MEDIA_TYPE[mediaType.substringBefore(';').trim().lowercase()] ?: DEFAULT_EXTENSION

    private companion object {
        const val COVERS_DIR = "covers"
        const val PARTIAL_SUFFIX = ".part"
        const val DEFAULT_EXTENSION = "img"

        val EXTENSIONS_BY_MEDIA_TYPE = mapOf(
            "image/jpeg" to "jpg",
            "image/jpg" to "jpg",
            "image/png" to "png",
            "image/gif" to "gif",
            "image/webp" to "webp",
            "image/bmp" to "bmp",
            "image/svg+xml" to "svg",
        )
    }
}
