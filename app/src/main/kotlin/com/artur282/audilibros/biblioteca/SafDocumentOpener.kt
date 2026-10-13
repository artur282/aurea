package com.artur282.audilibros.biblioteca

import android.content.ContentResolver
import android.net.Uri
import android.provider.OpenableColumns
import java.io.IOException

/**
 * Lee el documento apuntado por un `Uri` de SAF: nombre visible y bytes.
 *
 * **No** se pide `takePersistableUriPermission`: la importación copia el
 * fichero a `filesDir/sources/<bookId>.<ext>`, así que el libro deja de
 * depender del permiso de SAF. Pedirlo sería superficie de permiso inútil y,
 * además, falla con proveedores que no conceden permisos persistibles.
 */
class SafDocumentOpener(private val resolver: ContentResolver) : DocumentOpener {

    override fun open(uri: Uri): ImportedDocument {
        val name = displayName(uri) ?: uri.lastPathSegment.orEmpty()
        val bytes = resolver.openInputStream(uri)?.use { it.readBytes() }
            ?: throw IOException("No se pudo abrir el documento: $uri")
        return ImportedDocument(name = name, bytes = bytes)
    }

    private fun displayName(uri: Uri): String? =
        resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
            val column = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
            if (column < 0 || !cursor.moveToFirst()) return@use null
            cursor.getString(column)
        }
}
