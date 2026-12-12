package com.artur282.aurea.biblioteca

import android.net.Uri

/**
 * Puerta de importación que consume la Biblioteca: el ViewModel no conoce SAF
 * ni el barrido de carpetas, sólo pide «importa estas URIs» o «escanea esta
 * carpeta». La implementación real es [ImportadorDeApp]; los tests la sustituyen.
 */
interface ImportadorBiblioteca {

    /** Importa las URIs elegidas en el picker múltiple, informando el avance. */
    suspend fun importar(
        uris: List<Uri>,
        onProgress: (ImportProgress) -> Unit,
    ): ImportReport

    /** Escanea el árbol elegido con `OPEN_DOCUMENT_TREE` e importa sus EPUB/PDF. */
    suspend fun importarCarpeta(
        treeUri: Uri,
        onProgress: (ImportProgress) -> Unit,
    ): ImportReport

    /** Importa un ZIP ya convertido por Aurea Studio. */
    suspend fun importarAurea(
        uri: Uri,
        onProgress: (ImportProgress) -> Unit,
    ): ImportReport = ImportReport(
        imported = emptyList(),
        duplicates = emptyList(),
        failed = listOf(ImportFailure("Áurea Studio", "este importador no acepta bundles")),
    )
}

/**
 * Adaptador sobre [BookImporter]: las URIs van directas a `import` y el árbol
 * elegido se barre con [CarpetaScanner].
 */
class ImportadorDeApp(
    private val importer: BookImporter,
    private val listador: ListadorDeCarpeta,
    private val bundleImporter: AureaBundleImporter,
) : ImportadorBiblioteca {

    override suspend fun importar(
        uris: List<Uri>,
        onProgress: (ImportProgress) -> Unit,
    ): ImportReport = importer.import(uris, onProgress = onProgress)

    /**
     * Barre [treeUri] y entrega a [BookImporter.import] las URIs de los
     * EPUB/PDF encontrados: el SHA-256 de cada fichero descarta repetidos
     * dentro de la carpeta y contra la biblioteca, y un fallo por fichero no
     * detiene el resto (queda en `ImportReport.failed`).
     */
    override suspend fun importarCarpeta(
        treeUri: Uri,
        onProgress: (ImportProgress) -> Unit,
    ): ImportReport {
        val documentos = CarpetaScanner.documentosDe(treeUri.toString(), listador)
        return importer.import(
            uris = documentos.map { Uri.parse(it.uri) },
            policy = DuplicatePolicy.CONSERVAR,
            onProgress = onProgress,
        )
    }

    override suspend fun importarAurea(
        uri: Uri,
        onProgress: (ImportProgress) -> Unit,
    ): ImportReport = when (val outcome = bundleImporter.import(uri, onProgress)) {
        is BundleImportOutcome.Imported -> ImportReport(
            imported = listOf(outcome.title),
            duplicates = emptyList(),
            failed = emptyList(),
        )
        is BundleImportOutcome.Duplicate -> ImportReport(
            imported = emptyList(),
            duplicates = listOf(outcome.title),
            failed = emptyList(),
        )
        is BundleImportOutcome.Failed -> ImportReport(
            imported = emptyList(),
            duplicates = emptyList(),
            failed = listOf(ImportFailure(outcome.title, outcome.reason)),
        )
    }
}
