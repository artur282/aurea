package com.artur282.audilibros.data

/**
 * Mapeo de metadatos al fusionar un duplicado legacy con su fila canónica.
 *
 * Regla de oro: las preferencias y la historia del usuario (favorito, anclado,
 * voz, fechas, progreso) sobreviven; los metadatos que falten se rellenan desde
 * el otro lado; la portada y el origen apuntan al contenido canónico.
 */
object BookMerge {

    /** Fusiona una fila ya canónica con su duplicado legacy. */
    fun mergeRows(canonical: BookEntity, legacy: BookEntity): BookEntity = canonical.copy(
        title = canonical.title,
        author = canonical.author ?: legacy.author,
        series = canonical.series ?: legacy.series,
        seriesIndex = canonical.seriesIndex ?: legacy.seriesIndex,
        language = canonical.language ?: legacy.language,
        format = canonical.format ?: legacy.format,
        sourcePath = canonical.sourcePath.ifBlank { legacy.sourcePath },
        coverPath = canonical.coverPath ?: legacy.coverPath,
        status = preferredStatus(canonical.status, legacy.status),
        favorite = canonical.favorite || legacy.favorite,
        pinned = canonical.pinned || legacy.pinned,
        voiceId = canonical.voiceId ?: legacy.voiceId,
        addedAt = minOf(canonical.addedAt, legacy.addedAt),
        lastOpenedAt = laterOf(canonical.lastOpenedAt, legacy.lastOpenedAt),
    )

    /**
     * Absorbe una importación nueva en una fila legacy: el id pasa a ser el
     * canónico y los metadatos importados rellenan lo que la fila legacy no
     * tuviera. Con [preferImportedMetadata] (sobrescribir) mandan los nuevos.
     */
    fun absorbImported(
        legacy: BookEntity,
        imported: NewBook,
        preferImportedMetadata: Boolean,
    ): BookEntity = legacy.copy(
        id = imported.id,
        title = mergedTitle(legacy, imported, preferImportedMetadata),
        author = if (preferImportedMetadata) imported.author else legacy.author ?: imported.author,
        series = if (preferImportedMetadata) imported.series else legacy.series ?: imported.series,
        seriesIndex = if (preferImportedMetadata) {
            imported.seriesIndex
        } else {
            legacy.seriesIndex ?: imported.seriesIndex
        },
        language = if (preferImportedMetadata) {
            imported.language
        } else {
            legacy.language ?: imported.language
        },
        format = imported.format ?: legacy.format,
        sourcePath = imported.sourcePath,
        coverPath = imported.coverPath ?: legacy.coverPath,
        status = preferredStatus(imported.status, legacy.status),
    )

    private fun mergedTitle(
        legacy: BookEntity,
        imported: NewBook,
        preferImportedMetadata: Boolean,
    ): String {
        if (preferImportedMetadata) return imported.title
        val edited = legacy.title.isNotBlank() && legacy.title != legacy.id
        return if (edited) legacy.title else imported.title
    }

    /** Un libro listo no vuelve a "importado" por fusionar una fila. */
    private fun preferredStatus(primary: BookStatus, secondary: BookStatus): BookStatus =
        if (BookStatus.READY in listOf(primary, secondary)) BookStatus.READY else primary

    private fun laterOf(first: Long?, second: Long?): Long? = when {
        first == null -> second
        second == null -> first
        else -> maxOf(first, second)
    }
}
