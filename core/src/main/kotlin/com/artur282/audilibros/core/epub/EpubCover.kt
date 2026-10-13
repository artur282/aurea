package com.artur282.audilibros.core.epub

/**
 * La imagen de portada de un EPUB y su tipo MIME (p. ej. `image/jpeg`).
 *
 * Los bytes son los del fichero tal cual está en el ZIP: `:core` no decodifica
 * ni reencoda. [mediaType] es el declarado en el manifest; si falta o no es de
 * imagen se infiere por la extensión y, si tampoco se reconoce, no se devuelve
 * portada.
 */
data class CoverImage(val bytes: ByteArray, val mediaType: String)

/**
 * Extrae la portada declarada en el OPF: primero el `meta name="cover"`
 * (calibre) y, si no resuelve, el ítem con `properties="cover-image"` (EPUB3).
 *
 * Es tolerante a propósito: un EPUB sin portada o con la referencia rota
 * devuelve `null` en vez de impedir la importación. La resolución de rutas es
 * la misma que usa [EpubReader], incluidos escapes por ciento y `../`.
 */
object EpubCover {

    private const val CONTAINER_PATH = "META-INF/container.xml"
    private const val PATH_SEPARATOR = '/'
    private const val IMAGE_PREFIX = "image/"

    /** Tipos por extensión cuando el manifest no declara un tipo de imagen. */
    private val MEDIA_TYPES_BY_EXTENSION = mapOf(
        "jpg" to "image/jpeg",
        "jpeg" to "image/jpeg",
        "png" to "image/png",
        "gif" to "image/gif",
        "webp" to "image/webp",
        "bmp" to "image/bmp",
        "svg" to "image/svg+xml",
    )

    /** Portada del EPUB [bytes], o `null` si no hay una imagen válida. */
    fun extract(bytes: ByteArray): CoverImage? {
        val entries = EpubArchive.open(bytes)
        val opfPath = runCatching {
            entries.getValue(CONTAINER_PATH).let(ContainerParser::rootfilePath)
        }.getOrNull() ?: return null
        val opfBytes = entries[opfPath] ?: return null
        val pkg = runCatching { OpfParser.parse(opfBytes) }.getOrNull() ?: return null
        val item = pkg.coverItemId?.let(pkg.items::get) ?: return null
        val opfFolder = opfPath.substringBeforeLast(PATH_SEPARATOR, "")
        val coverPath = EpubReader.resolveHref(opfFolder, item.href)
        val image = entries[coverPath] ?: return null
        val mediaType = resolveMediaType(item.mediaType, coverPath) ?: return null
        return CoverImage(image, mediaType)
    }

    private fun resolveMediaType(declared: String, path: String): String? {
        val normalized = declared.substringBefore(';').trim()
        if (normalized.startsWith(IMAGE_PREFIX)) return normalized
        val extension = path.substringAfterLast('.', "").lowercase()
        return MEDIA_TYPES_BY_EXTENSION[extension]
    }
}
