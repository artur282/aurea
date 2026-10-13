package com.artur282.audilibros.core.epub

import java.io.ByteArrayInputStream
import java.io.StringReader
import javax.xml.parsers.DocumentBuilderFactory
import javax.xml.parsers.ParserConfigurationException
import org.w3c.dom.Document
import org.w3c.dom.Element
import org.xml.sax.InputSource

/**
 * Localiza el OPF del EPUB leyendo `META-INF/container.xml`.
 */
object ContainerParser {

    /** Devuelve el `full-path` del primer `rootfile` del container. */
    fun rootfilePath(containerXml: ByteArray): String {
        val rootfiles = parseSecureXml(containerXml).getElementsByTagName("rootfile")
        require(rootfiles.length > 0) { "container.xml sin rootfile" }
        val fullPath = (rootfiles.item(0) as Element).getAttribute("full-path").trim()
        require(fullPath.isNotEmpty()) { "rootfile sin full-path" }
        return fullPath
    }
}

private const val EXTERNAL_GENERAL_ENTITIES = "http://xml.org/sax/features/external-general-entities"
private const val EXTERNAL_PARAMETER_ENTITIES = "http://xml.org/sax/features/external-parameter-entities"
private const val LOAD_EXTERNAL_DTD = "http://apache.org/xml/features/nonvalidating/load-external-dtd"

/**
 * Parsea XML con las defensas XXE de un EPUB.
 *
 * Los NCX reales del corpus llevan `<!DOCTYPE ... DTD ...>`, así que no se
 * prohíbe el DOCTYPE; se desactivan las entidades externas y la carga de DTDs,
 * que son las vías para leer ficheros locales o hacer peticiones de red. Las
 * entidades predefinidas (`&amp;`, `&lt;`…) siguen decodificándose. Se parsea
 * sin namespaces para poder buscar por nombre literal (`dc:title`), como los
 * escribe el corpus.
 *
 * El endurecimiento por features se intenta pero no es obligatorio: en Android
 * solo se implementan `namespaces` y `validation`, y el resto lanza excepción.
 * La protección que sí es portable es el `EntityResolver` vacío: ninguna
 * entidad ni DTD externo se llega a leer del disco o de la red.
 */
internal fun parseSecureXml(bytes: ByteArray): Document {
    val factory = DocumentBuilderFactory.newInstance().apply {
        isNamespaceAware = false
        setFeatureIfSupported(EXTERNAL_GENERAL_ENTITIES, false)
        setFeatureIfSupported(EXTERNAL_PARAMETER_ENTITIES, false)
        setFeatureIfSupported(LOAD_EXTERNAL_DTD, false)
        applyIfSupported { isXIncludeAware = false }
        applyIfSupported { isExpandEntityReferences = false }
    }
    val builder = factory.newDocumentBuilder().apply {
        setEntityResolver { _, _ -> InputSource(StringReader("")) }
    }
    return builder.parse(ByteArrayInputStream(bytes))
}

/**
 * Intenta aplicar una feature SAX. Android solo admite `namespaces` y
 * `validation` en `DocumentBuilderFactory` y lanza `ParserConfigurationException`
 * para el resto; se ignora el fallo en vez de impedir la lectura del EPUB.
 */
private fun DocumentBuilderFactory.setFeatureIfSupported(feature: String, enabled: Boolean) {
    try {
        setFeature(feature, enabled)
    } catch (_: ParserConfigurationException) {
    }
}

/** Igual que [setFeatureIfSupported], pero para setters que Android no implementa. */
private fun DocumentBuilderFactory.applyIfSupported(block: DocumentBuilderFactory.() -> Unit) {
    try {
        block()
    } catch (_: UnsupportedOperationException) {
    }
}
