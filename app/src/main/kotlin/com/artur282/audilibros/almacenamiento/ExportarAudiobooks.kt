package com.artur282.audilibros.almacenamiento

import android.content.ContentValues
import android.content.Context
import android.os.Build
import android.provider.MediaStore
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Resumen de una exportación; [soportado] distingue API 26–28. */
data class ResultadoDeExportacion(
    val soportado: Boolean,
    val exportados: Int,
    val fallidos: Int,
)

/** Puerta de exportación que consume el detalle; en tests se dobla. */
fun interface ExportadorDeAudio {
    suspend fun exportar(bookId: String, titulo: String): ResultadoDeExportacion
}

/**
 * Exporta los capítulos ya convertidos de un libro a la carpeta pública
 * `Audiobooks/` con `MediaStore.Audio` e `IS_PENDING`.
 *
 * `Audiobooks/` sí es una carpeta válida para audio en MediaStore (a
 * diferencia de EPUB/PDF, que sólo permiten `Download/` o `Documents/`), así
 * que esta es la vía honesta de cumplir el destino «Audiobooks» para el audio
 * convertido. En API 26–28 no hay `RELATIVE_PATH`: se informa de que no está
 * soportado en vez de escribir en una ruta incierta.
 */
class ExportarAudiobooks(
    private val context: Context,
    private val audioRoot: File,
) : ExportadorDeAudio {

    override suspend fun exportar(bookId: String, titulo: String): ResultadoDeExportacion =
        withContext(Dispatchers.IO) {
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
                return@withContext ResultadoDeExportacion(
                    soportado = false,
                    exportados = 0,
                    fallidos = 0,
                )
            }
            val capitulos = File(audioRoot, bookId).listFiles().orEmpty()
                .filter { it.isFile && it.extension.lowercase() in EXTENSIONES }
                .sortedBy { it.name }
            var exportados = 0
            var fallidos = 0
            capitulos.forEach { archivo ->
                if (exportarCapitulo(archivo, titulo)) exportados++ else fallidos++
            }
            ResultadoDeExportacion(soportado = true, exportados = exportados, fallidos = fallidos)
        }

    private fun exportarCapitulo(archivo: File, titulo: String): Boolean {
        val extension = archivo.extension.lowercase()
        val valores = ContentValues().apply {
            put(
                MediaStore.MediaColumns.DISPLAY_NAME,
                nombreSeguroParaMediaStore(nombreVisible(archivo, titulo)),
            )
            put(MediaStore.MediaColumns.MIME_TYPE, mimeDe(extension))
            put(MediaStore.MediaColumns.RELATIVE_PATH, AUDIOBOOKS_DIR)
            put(MediaStore.MediaColumns.IS_PENDING, 1)
        }
        val resolver = context.contentResolver
        val coleccion = MediaStore.Audio.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
        val uri = resolver.insert(coleccion, valores) ?: return false
        return try {
            resolver.openOutputStream(uri)?.use { salida ->
                archivo.inputStream().use { origen -> origen.copyTo(salida) }
            } ?: error("El destino de audio no tiene salida: $uri")
            valores.clear()
            valores.put(MediaStore.MediaColumns.IS_PENDING, 0)
            resolver.update(uri, valores, null, null)
            true
        } catch (error: Exception) {
            resolver.delete(uri, null, null)
            false
        }
    }

    /** «Título - capítulo N.ext» cuando el fichero es `<índice>.<ext>`. */
    private fun nombreVisible(archivo: File, titulo: String): String {
        val base = titulo.trim().ifEmpty { "Audiolibro" }
        val numero = archivo.nameWithoutExtension.toIntOrNull()?.plus(1)
        val sufijo = numero?.let { " - capítulo $it" }.orEmpty()
        return "$base$sufijo.${archivo.extension}"
    }

    private fun mimeDe(extension: String): String = when (extension) {
        "m4a", "mp4" -> "audio/mp4"
        "ogg", "opus" -> "audio/ogg"
        "mp3" -> "audio/mpeg"
        "aac" -> "audio/aac"
        "wav" -> "audio/wav"
        else -> "audio/*"
    }

    private companion object {
        /** Carpeta pública de audiolibros: sí está permitida para audio. */
        const val AUDIOBOOKS_DIR = "Audiobooks"
        val EXTENSIONES = setOf("ogg", "m4a", "mp3", "aac", "opus", "wav")
    }
}

/**
 * Nombre de fichero seguro para `DISPLAY_NAME`: sin rutas, sin caracteres
 * prohibidos y nunca vacío ni `.`/`..`. Conserva la extensión.
 */
internal fun nombreSeguroParaMediaStore(nombre: String): String {
    val sinRutas = nombre.substringAfterLast('/').substringAfterLast('\\').trim()
    val saneado = sinRutas.replace(Regex("[\\\\/:*?\"<>|\\u0000-\\u001F]"), "_")
    return saneado.takeIf { it.isNotEmpty() && it != "." && it != ".." } ?: "audio"
}
