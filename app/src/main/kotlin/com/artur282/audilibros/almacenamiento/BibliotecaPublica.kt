package com.artur282.audilibros.almacenamiento

import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Copia pública de un fichero descargado, visible en la app Archivos. En
 * producción la implementa [BibliotecaPublicaMediaStore]; los tests la
 * sustituyen por dobles.
 */
interface BibliotecaPublica {

    /**
     * Escribe [bytes] como [nombre] con [mime] en la carpeta pública por
     * defecto. Devuelve el `Uri` del fichero publicado o `null` si la versión
     * de Android no lo permite (API 26–28).
     */
    suspend fun guardar(nombre: String, mime: String, bytes: ByteArray): Uri?
}

/**
 * Copia pública con `MediaStore.Downloads` en `Download/Audilibros/` (API 29+),
 * que es la única carpeta que la plataforma admite para EPUB/PDF: `Audiobooks/`
 * sólo vale para audio y para los EPUB/PDF la UI ofrece «Guardar en…» (SAF).
 *
 * Se escribe con `IS_PENDING=1` y se publica con `IS_PENDING=0`; si algo falla
 * a mitad, se borra la fila para no dejar un fichero fantasma. En API 26–28
 * devuelve `null` en vez de fallar: la pantalla ofrece entonces el guardado
 * manual con `ACTION_CREATE_DOCUMENT`.
 */
class BibliotecaPublicaMediaStore(private val context: Context) : BibliotecaPublica {

    override suspend fun guardar(nombre: String, mime: String, bytes: ByteArray): Uri? =
        withContext(Dispatchers.IO) {
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return@withContext null
            val resolver = context.contentResolver
            val coleccion = MediaStore.Downloads.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
            val valores = ContentValues().apply {
                put(MediaStore.MediaColumns.DISPLAY_NAME, nombreSeguroParaMediaStore(nombre))
                put(MediaStore.MediaColumns.MIME_TYPE, mime)
                put(MediaStore.MediaColumns.RELATIVE_PATH, AUDILIBROS_PUBLIC_DIR)
                put(MediaStore.MediaColumns.IS_PENDING, 1)
            }
            val uri = resolver.insert(coleccion, valores) ?: return@withContext null
            try {
                resolver.openOutputStream(uri)?.use { salida -> salida.write(bytes) }
                    ?: error("No se pudo abrir el destino público: $uri")
                valores.clear()
                valores.put(MediaStore.MediaColumns.IS_PENDING, 0)
                resolver.update(uri, valores, null, null)
                uri
            } catch (error: Exception) {
                resolver.delete(uri, null, null)
                throw error
            }
        }

    companion object {
        /** Carpeta pública por defecto, visible en Archivos → Descargas. */
        const val AUDILIBROS_PUBLIC_DIR = "Download/Audilibros"
    }
}

/**
 * Nombre de fichero seguro para `DISPLAY_NAME`: sin rutas, sin caracteres
 * prohibidos y nunca vacío ni `.`/`..`. Conserva la extensión.
 */
internal fun nombreSeguroParaMediaStore(nombre: String): String {
    val sinRutas = nombre.substringAfterLast('/').substringAfterLast('\\').trim()
    val saneado = sinRutas.replace(Regex("[\\\\/:*?\"<>|\\u0000-\\u001F]"), "_")
    return saneado.takeIf { it.isNotEmpty() && it != "." && it != ".." } ?: "libro"
}
