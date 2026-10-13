package com.artur282.audilibros.biblioteca

import android.content.Context
import android.net.Uri
import androidx.documentfile.provider.DocumentFile

/**
 * [ListadorDeCarpeta] sobre SAF: abre el árbol elegido con `DocumentFile` y
 * lista sus hijos.
 *
 * No se pide `takePersistableUriPermission`: la importación copia cada fichero
 * al vuelo y no vuelve a tocar el árbol, como en el picker múltiple de la fase 4.
 *
 * [abrirArbol] es el único punto que toca SAF; los tests instrumentados lo
 * sustituyen por `DocumentFile.fromFile` para recorrer un árbol real.
 */
class ListadorDeCarpetaDocumentFile(
    context: Context,
    private val abrirArbol: (String) -> DocumentFile? = { ruta ->
        DocumentFile.fromTreeUri(context, Uri.parse(ruta))
    },
) : ListadorDeCarpeta {

    override fun entradasDe(uri: String): List<EntradaDeCarpeta> =
        abrirArbol(uri)?.listFiles().orEmpty().map { hijo ->
            val documento = hijo.uri.toString()
            EntradaDeCarpeta(
                nombre = hijo.name.orEmpty(),
                ruta = documento,
                esDirectorio = hijo.isDirectory,
                uri = documento,
            )
        }
}
