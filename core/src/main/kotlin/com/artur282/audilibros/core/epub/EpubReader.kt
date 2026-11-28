package com.artur282.audilibros.core.epub

import com.artur282.audilibros.core.model.ExtractedBook
import com.artur282.audilibros.core.model.ExtractedChapter
import java.io.IOException
import java.net.URLDecoder
import javax.xml.parsers.ParserConfigurationException
import org.jsoup.Jsoup
import org.xml.sax.SAXException

/**
 * Convierte un EPUB completo en un [ExtractedBook].
 *
 * El ensamblado sigue el TOC cuando es usable: cada documento del spine con
 * entrada de índice abre capítulo con el título del índice; los documentos sin
 * entrada usan el `<title>` del XHTML o, si no hay, su primer encabezado. Sin
 * TOC usable se crea un capítulo por documento del spine. Los capítulos sin
 * párrafos se descartan y se reindexan; los documentos que faltan en el ZIP se
 * saltan sin romper la lectura.
 */
object EpubReader {

    private const val CONTAINER_PATH = "META-INF/container.xml"
    private const val NCX_MEDIA_TYPE = "application/x-dtbncx+xml"
    private const val NAV_PROPERTY = "nav"
    private const val FRAGMENT_SEPARATOR = '#'
    private const val PATH_SEPARATOR = '/'
    private const val CURRENT_DIRECTORY = "."
    private const val PARENT_DIRECTORY = ".."
    private const val HEADINGS_SELECTOR = "h1, h2, h3, h4, h5, h6"
    private const val BYTE_ORDER_MARK = "\uFEFF"
    private const val NOTICE_FILE = "notice.html"
    private const val ARCHIVE_NOTICE =
        "This book was produced in EPUB format by the Internet Archive."

    /** Extrae metadatos y capítulos del EPUB [bytes]. */
    fun read(bytes: ByteArray): ExtractedBook {
        val entries = EpubArchive.open(bytes)
        val opfPath = resolveOpfPath(entries)
        val pkg = OpfParser.parse(entries.getValue(opfPath))
        val opfFolder = opfPath.substringBeforeLast(PATH_SEPARATOR, "")
        val spineDocs = pkg.spineHrefs
            .map { resolveHref(opfFolder, it) }
            .filter { it in entries }
        val tocTitles = tocTitles(entries, pkg, opfFolder, spineDocs.toSet())
        return ExtractedBook(
            title = pkg.title.orEmpty(),
            author = pkg.author,
            language = pkg.language,
            chapters = assembleChapters(entries, spineDocs, tocTitles),
            series = pkg.series,
            seriesIndex = pkg.seriesIndex,
        )
    }

    private fun resolveOpfPath(entries: Map<String, ByteArray>): String {
        val container = entries[CONTAINER_PATH]
            ?: throw IllegalArgumentException("EPUB sin $CONTAINER_PATH")
        val opfPath = ContainerParser.rootfilePath(container)
        require(opfPath in entries) { "EPUB sin OPF: $opfPath" }
        return opfPath
    }

    private fun assembleChapters(
        entries: Map<String, ByteArray>,
        spineDocs: List<String>,
        tocTitles: Map<String, String>,
    ): List<ExtractedChapter> {
        val chapters = mutableListOf<ExtractedChapter>()
        spineDocs.forEach { doc ->
            val xhtml = entries.getValue(doc).decodeText()
            val paragraphs = XhtmlTextExtractor.paragraphs(xhtml)
            if (paragraphs.isNotEmpty() && !isArchiveNotice(doc, paragraphs)) {
                chapters += ExtractedChapter(
                    index = chapters.size,
                    title = tocTitles[doc] ?: documentTitle(xhtml),
                    paragraphs = paragraphs,
                )
            }
        }
        return chapters
    }

    /**
     * Los EPUB que Internet Archive genera por OCR incluyen su aviso de
     * escaneado como primer documento del spine. No es contenido del libro y
     * acabaría como capítulo 1 (leído en voz alta con la voz del libro). Se
     * reconoce por nombre de fichero **y** texto, para no descartar un
     * `notice.html` legítimo de otra editorial.
     */
    private fun isArchiveNotice(doc: String, paragraphs: List<String>): Boolean =
        doc.substringAfterLast(PATH_SEPARATOR).equals(NOTICE_FILE, ignoreCase = true) &&
            paragraphs.take(2).any { it.contains(ARCHIVE_NOTICE, ignoreCase = true) }

    private fun documentTitle(xhtml: String): String? {
        val document = Jsoup.parse(xhtml)
        val title = document.title().trim()
        if (title.isNotEmpty()) return title
        return document.selectFirst(HEADINGS_SELECTOR)?.text()?.trim()?.takeIf { it.isNotEmpty() }
    }

    private fun tocTitles(
        entries: Map<String, ByteArray>,
        pkg: OpfPackage,
        opfFolder: String,
        spineDocs: Set<String>,
    ): Map<String, String> {
        for (source in tocSources(entries, pkg, opfFolder)) {
            val titles = parseTitlesOrEmpty(source, spineDocs)
            if (titles.isNotEmpty()) return titles
        }
        return emptyMap()
    }

    private fun parseTitlesOrEmpty(source: TocSource, spineDocs: Set<String>): Map<String, String> = try {
        firstTitlesByDoc(source, spineDocs)
    } catch (_: SAXException) {
        emptyMap()
    } catch (_: ParserConfigurationException) {
        emptyMap()
    } catch (_: IOException) {
        emptyMap()
    }

    private fun firstTitlesByDoc(source: TocSource, spineDocs: Set<String>): Map<String, String> {
        val parsed = if (source.isNcx) {
            TocParser.parseNcx(source.bytes)
        } else {
            TocParser.parseNav(source.bytes.decodeText())
        }
        val titles = linkedMapOf<String, String>()
        parsed.forEach { entry ->
            val doc = resolveHref(source.folder, entry.href)
            if (doc in spineDocs && doc !in titles) titles[doc] = entry.title
        }
        return titles
    }

    private class TocSource(val bytes: ByteArray, val folder: String, val isNcx: Boolean)

    private fun tocSources(
        entries: Map<String, ByteArray>,
        pkg: OpfPackage,
        opfFolder: String,
    ): List<TocSource> {
        val declared = pkg.tocManifestId?.let { pkg.items[it] }?.takeIf { it.mediaType == NCX_MEDIA_TYPE }
        val navItems = pkg.items.values.filter { NAV_PROPERTY in it.properties.split(' ') }
        val ncxItems = pkg.items.values.filter { it.mediaType == NCX_MEDIA_TYPE }
        val candidates = buildList {
            declared?.let { add(it to true) }
            navItems.forEach { add(it to false) }
            ncxItems.forEach { item -> if (item != declared) add(item to true) }
        }
        return candidates.mapNotNull { (item, isNcx) -> sourceFor(entries, opfFolder, item, isNcx) }
    }

    private fun sourceFor(
        entries: Map<String, ByteArray>,
        opfFolder: String,
        item: ManifestItem,
        isNcx: Boolean,
    ): TocSource? {
        val path = resolveHref(opfFolder, item.href)
        val bytes = entries[path] ?: return null
        return TocSource(bytes, path.substringBeforeLast(PATH_SEPARATOR, ""), isNcx)
    }

    /** Resuelve un href del EPUB contra [baseFolder] (compartido con [EpubCover]). */
    internal fun resolveHref(baseFolder: String, href: String): String {
        val rawPath = href.substringBefore(FRAGMENT_SEPARATOR).trim()
        val decoded = decodePercentEscapes(rawPath).replace('\\', PATH_SEPARATOR)
        val segments = mutableListOf<String>()
        if (!decoded.startsWith(PATH_SEPARATOR)) {
            segments += baseFolder.split(PATH_SEPARATOR).filter { it.isNotEmpty() }
        }
        decoded.split(PATH_SEPARATOR).forEach { segment ->
            when (segment) {
                "", CURRENT_DIRECTORY -> Unit
                PARENT_DIRECTORY -> if (segments.isNotEmpty()) segments.removeAt(segments.lastIndex)
                else -> segments += segment
            }
        }
        return segments.joinToString(PATH_SEPARATOR.toString())
    }

    private fun decodePercentEscapes(path: String): String = try {
        URLDecoder.decode(path.replace("+", "%2B"), "UTF-8")
    } catch (_: IllegalArgumentException) {
        path
    }

    private fun ByteArray.decodeText(): String =
        toString(Charsets.UTF_8).removePrefix(BYTE_ORDER_MARK)
}
