package com.artur282.audilibros.core.epub

import java.io.ByteArrayOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/**
 * Construye en memoria un EPUB mínimo y controlable para los tests del lector.
 *
 * El ZIP siempre lleva `mimetype`, `META-INF/container.xml` y un OPF en
 * `OEBPS/content.opf`; los capítulos añadidos con [chapter] van al spine en
 * orden de llamada. [ncx] y [nav] son opcionales: si se indican, se escriben
 * como entradas y se declaran en el manifest (el NCX queda además como `toc`
 * del spine). [extra] añade entradas crudas (CSS, imágenes, otro OPF) cuando un
 * test necesita algo que el constructor no modela.
 */
class TestEpubBuilder(private val tocFolder: String = "") {

    /** Metadatos del OPF; `null` omite el elemento correspondiente. */
    var title: String? = "Título de prueba"
    var author: String? = "Autor de prueba"
    var language: String? = "es"

    /** Versión declarada en `<package version="...">`. */
    var opfVersion: String = "2.0"

    /** NCX literal que se escribirá en `OEBPS/toc.ncx`. */
    var ncx: String? = null

    /** Documento de navegación EPUB3 que se escribirá en `OEBPS/nav.xhtml`. */
    var nav: String? = null

    private val chapters = mutableListOf<Chapter>()
    private val extraEntries = mutableListOf<Pair<String, ByteArray>>()
    private val extraMetadata = mutableListOf<String>()
    private val manifestExtras = mutableListOf<ManifestExtra>()

    private data class Chapter(val fileName: String, val xhtml: String)

    private data class ManifestExtra(
        val id: String,
        val fileName: String,
        val mediaType: String,
        val properties: String,
    )

    /** Añade un capítulo XHTML crudo, en orden de spine. */
    fun chapter(fileName: String, xhtml: String): TestEpubBuilder = apply {
        require(chapters.none { it.fileName == fileName }) { "capítulo duplicado: $fileName" }
        chapters += Chapter(fileName, xhtml)
    }

    /** Añade un capítulo XHTML con un `<h1>` (si [title]) y un `<p>` por párrafo. */
    fun chapter(fileName: String, title: String?, paragraphs: List<String>): TestEpubBuilder =
        chapter(fileName, buildXhtml(title, paragraphs))

    /** Añade una entrada cruda al ZIP. */
    fun extra(path: String, content: ByteArray): TestEpubBuilder = apply {
        extraEntries += path to content
    }

    /** Añade una entrada cruda de texto al ZIP. */
    fun extra(path: String, content: String): TestEpubBuilder =
        extra(path, content.toByteArray(Charsets.UTF_8))

    /** Añade XML crudo dentro de `<metadata>` (calibre, EPUB3, `meta cover`...). */
    fun metadata(xml: String): TestEpubBuilder = apply {
        extraMetadata += xml
    }

    /**
     * Añade una imagen al ZIP y su ítem al manifest (fuera del spine). Por
     * defecto se declara como portada EPUB3 (`properties="cover-image"`); para
     * la portada calibre pasa `properties = ""` y un `meta name="cover"` con
     * [id].
     */
    fun cover(
        fileName: String,
        bytes: ByteArray,
        mediaType: String = "image/jpeg",
        id: String = "cover-image",
        properties: String = "cover-image",
    ): TestEpubBuilder = apply {
        manifestExtras += ManifestExtra(id, fileName, mediaType, properties)
        extraEntries += "$OPF_FOLDER/$fileName" to bytes
    }

    /** Serializa el EPUB completo. */
    fun build(): ByteArray {
        val output = ByteArrayOutputStream()
        ZipOutputStream(output).use { zip ->
            zip.writeEntry(MIMETYPE_PATH, MIMETYPE)
            zip.writeEntry(CONTAINER_PATH, buildContainer())
            zip.writeEntry(OPF_PATH, buildOpf())
            chapters.forEach { zip.writeEntry("$OPF_FOLDER/${it.fileName}", it.xhtml) }
            ncx?.let { zip.writeEntry(tocEntryPath(NCX_FILE_NAME), it) }
            nav?.let { zip.writeEntry(tocEntryPath(NAV_FILE_NAME), it) }
            extraEntries.forEach { (path, content) -> zip.writeEntry(path, content) }
        }
        return output.toByteArray()
    }

    private fun tocEntryPath(fileName: String): String =
        listOf(OPF_FOLDER, tocFolder, fileName)
            .filter { it.isNotEmpty() }
            .joinToString(PATH_SEPARATOR)

    private fun tocManifestHref(fileName: String): String =
        listOf(tocFolder, fileName)
            .filter { it.isNotEmpty() }
            .joinToString(PATH_SEPARATOR)

    private fun buildContainer(): String = """<?xml version="1.0" encoding="UTF-8"?>
<container version="1.0" xmlns="urn:oasis:names:tc:opendocument:xmlns:container">
    <rootfiles>
        <rootfile full-path="$OPF_PATH" media-type="application/oebps-package+xml"/>
    </rootfiles>
</container>
"""

    private fun buildOpf(): String = buildString {
        append("<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n")
        append("<package xmlns=\"http://www.idpf.org/2007/opf\" version=\"$opfVersion\">\n")
        append("  <metadata xmlns:dc=\"http://purl.org/dc/elements/1.1/\">\n")
        title?.let { append("    <dc:title>${escapeXml(it)}</dc:title>\n") }
        author?.let { append("    <dc:creator>${escapeXml(it)}</dc:creator>\n") }
        language?.let { append("    <dc:language>${escapeXml(it)}</dc:language>\n") }
        extraMetadata.forEach { append("    $it\n") }
        append("  </metadata>\n")
        append("  <manifest>\n")
        chapters.forEach {
            append("    <item id=\"${it.fileName}\" href=\"${it.fileName}\" media-type=\"application/xhtml+xml\"/>\n")
        }
        manifestExtras.forEach {
            append("    <item id=\"${it.id}\" href=\"${it.fileName}\" media-type=\"${it.mediaType}\"")
            if (it.properties.isNotEmpty()) append(" properties=\"${it.properties}\"")
            append("/>\n")
        }
        ncx?.let {
            append("    <item id=\"ncx\" href=\"${tocManifestHref(NCX_FILE_NAME)}\" media-type=\"application/x-dtbncx+xml\"/>\n")
        }
        nav?.let {
            append("    <item id=\"nav\" href=\"${tocManifestHref(NAV_FILE_NAME)}\" media-type=\"application/xhtml+xml\" properties=\"nav\"/>\n")
        }
        append("  </manifest>\n")
        append(if (ncx != null) "  <spine toc=\"ncx\">\n" else "  <spine>\n")
        chapters.forEach { append("    <itemref idref=\"${it.fileName}\"/>\n") }
        append("  </spine>\n")
        append("</package>\n")
    }

    private fun buildXhtml(title: String?, paragraphs: List<String>): String = buildString {
        append("<?xml version=\"1.0\" encoding=\"utf-8\"?>\n")
        append("<html xmlns=\"http://www.w3.org/1999/xhtml\">\n")
        append("  <head><title>${escapeXml(title ?: "")}</title></head>\n")
        append("  <body>\n")
        title?.let { append("    <h1>${escapeXml(it)}</h1>\n") }
        paragraphs.forEach { append("    <p>${escapeXml(it)}</p>\n") }
        append("  </body>\n")
        append("</html>\n")
    }

    companion object {
        private const val MIMETYPE_PATH = "mimetype"
        private const val MIMETYPE = "application/epub+zip"
        private const val CONTAINER_PATH = "META-INF/container.xml"
        private const val OPF_FOLDER = "OEBPS"
        private const val OPF_PATH = "OEBPS/content.opf"
        private const val NCX_FILE_NAME = "toc.ncx"
        private const val NAV_FILE_NAME = "nav.xhtml"
        private const val PATH_SEPARATOR = "/"

        private fun escapeXml(text: String): String = text
            .replace("&", "&amp;")
            .replace("<", "&lt;")
            .replace(">", "&gt;")
            .replace("\"", "&quot;")

        private fun ZipOutputStream.writeEntry(path: String, content: String) =
            writeEntry(path, content.toByteArray(Charsets.UTF_8))

        private fun ZipOutputStream.writeEntry(path: String, content: ByteArray) {
            putNextEntry(ZipEntry(path))
            write(content)
            closeEntry()
        }
    }
}
