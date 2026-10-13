package com.artur282.audilibros.core.epub

import org.w3c.dom.Document
import org.w3c.dom.Element
import org.w3c.dom.NodeList

/** Un ítem del manifest del OPF. */
data class ManifestItem(
    val id: String,
    val href: String,
    val mediaType: String,
    val properties: String,
)

/**
 * Lo que interesa del OPF: metadatos opcionales, [items] indexados por id,
 * [spineHrefs] en orden de lectura y [tocManifestId], el id del manifest al que
 * apunta `spine toc="..."`.
 *
 * [series], [seriesIndex] y [coverItemId] son opcionales y se rellenan desde
 * calibre (`calibre:series`, `meta name="cover"`) o EPUB3
 * (`belongs-to-collection`, `properties="cover-image"`).
 */
data class OpfPackage(
    val title: String?,
    val author: String?,
    val language: String?,
    val items: Map<String, ManifestItem>,
    val spineHrefs: List<String>,
    val tocManifestId: String?,
    val series: String? = null,
    val seriesIndex: Int? = null,
    val coverItemId: String? = null,
)

/**
 * Parsea el OPF de un EPUB: metadatos, manifest y spine.
 *
 * El spine se resuelve contra el manifest por `idref`; los `idref` que no
 * existen se ignoran para no romper libros mal formados.
 */
object OpfParser {

    private const val COVER_META_NAME = "cover"
    private const val COVER_IMAGE_PROPERTY = "cover-image"
    private const val CALIBRE_SERIES = "calibre:series"
    private const val CALIBRE_SERIES_INDEX = "calibre:series_index"
    private const val BELONGS_TO_COLLECTION = "belongs-to-collection"
    private const val COLLECTION_TYPE = "collection-type"
    private const val GROUP_POSITION = "group-position"
    private const val SERIES_COLLECTION_TYPE = "series"
    private const val REFINES_PREFIX = "#"

    /** Devuelve el paquete descrito por el OPF. */
    fun parse(opfXml: ByteArray): OpfPackage {
        val document = parseSecureXml(opfXml)
        val items = parseManifest(document)
        val spine = firstElement(document, "spine")
        val metas = metaElements(document)
        val (series, seriesIndex) = parseSeries(metas)
        return OpfPackage(
            title = firstText(document, "dc:title"),
            author = firstText(document, "dc:creator"),
            language = firstText(document, "dc:language"),
            items = items,
            spineHrefs = parseSpineHrefs(spine, items),
            tocManifestId = spine?.getAttribute("toc")?.trim()?.takeIf { it.isNotEmpty() },
            series = series,
            seriesIndex = seriesIndex,
            coverItemId = parseCoverItemId(metas, items),
        )
    }

    private fun parseCoverItemId(
        metas: List<Element>,
        items: Map<String, ManifestItem>,
    ): String? {
        val declared = metas.firstOrNull { it.getAttribute("name") == COVER_META_NAME }
            ?.getAttribute("content")?.trim()?.takeIf { it.isNotEmpty() }
        if (declared != null && items.containsKey(declared)) return declared
        return items.values.firstOrNull { COVER_IMAGE_PROPERTY in it.properties.split(' ') }?.id
    }

    private fun parseSeries(metas: List<Element>): Pair<String?, Int?> {
        val calibreSeries = metas.firstOrNull { it.getAttribute("name") == CALIBRE_SERIES }
            ?.getAttribute("content")?.trim()?.takeIf { it.isNotEmpty() }
        if (calibreSeries != null) {
            val index = metas.firstOrNull { it.getAttribute("name") == CALIBRE_SERIES_INDEX }
                ?.getAttribute("content")?.trim()?.toSeriesIndex()
            return calibreSeries to index
        }
        val collections = metas.filter { it.getAttribute("property") == BELONGS_TO_COLLECTION }
        val collection = collections.firstOrNull { refinedType(metas, it) == SERIES_COLLECTION_TYPE }
            ?: collections.firstOrNull { refinedType(metas, it) == null }
            ?: return null to null
        val name = collection.textContent.trim().takeIf { it.isNotEmpty() }
        return name to groupPosition(metas, collection)
    }

    private fun refinedType(metas: List<Element>, collection: Element): String? {
        val id = collection.getAttribute("id").trim()
        if (id.isEmpty()) return null
        return metas.firstOrNull { it.getAttribute("refines") == "$REFINES_PREFIX$id" }
            ?.takeIf { it.getAttribute("property") == COLLECTION_TYPE }
            ?.textContent?.trim()
    }

    private fun groupPosition(metas: List<Element>, collection: Element): Int? {
        val id = collection.getAttribute("id").trim()
        if (id.isEmpty()) return null
        return metas.firstOrNull {
            it.getAttribute("property") == GROUP_POSITION &&
                it.getAttribute("refines") == "$REFINES_PREFIX$id"
        }?.textContent?.trim()?.toSeriesIndex()
    }

    private fun String.toSeriesIndex(): Int? = toDoubleOrNull()?.toInt()

    private fun parseManifest(document: Document): Map<String, ManifestItem> {
        val manifest = firstElement(document, "manifest") ?: return emptyMap()
        return manifest.getElementsByTagName("item").toElements()
            .map { item ->
                ManifestItem(
                    id = item.getAttribute("id").trim(),
                    href = item.getAttribute("href").trim(),
                    mediaType = item.getAttribute("media-type").trim(),
                    properties = item.getAttribute("properties").trim(),
                )
            }
            .filter { it.id.isNotEmpty() }
            .associateBy { it.id }
    }

    private fun parseSpineHrefs(spine: Element?, items: Map<String, ManifestItem>): List<String> {
        if (spine == null) return emptyList()
        return spine.getElementsByTagName("itemref").toElements()
            .mapNotNull { items[it.getAttribute("idref").trim()]?.href }
    }

    private fun firstElement(document: Document, tagName: String): Element? =
        document.getElementsByTagName(tagName).item(0) as? Element

    private fun metaElements(document: Document): List<Element> =
        firstElement(document, "metadata")
            ?.getElementsByTagName("meta")
            ?.toElements()
            .orEmpty()

    private fun firstText(document: Document, tagName: String): String? =
        firstElement(document, tagName)?.textContent?.trim()?.takeIf { it.isNotEmpty() }

    private fun NodeList.toElements(): List<Element> =
        (0 until length).mapNotNull { item(it) as? Element }
}
