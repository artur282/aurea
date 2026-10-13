package com.artur282.audilibros.red

import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import kotlin.coroutines.coroutineContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext

/**
 * [DescargadorHttp] sobre `HttpURLConnection` (sin OkHttp): HTTPS, `Range`
 * para reanudar, stream directo a fichero con progreso y verificación del
 * tamaño final.
 *
 * Detalles que importan:
 * - Si el destino ya tiene bytes se pide `Range: bytes=<n>-`; un 206 continúa,
 *   un 200 reinicia el fichero (el servidor ignoró el rango) y un 416 se
 *   acepta como «ya estaba completo».
 * - Cancelar no borra el `.part`: la corrutina se detiene y el fichero queda
 *   reanudable en el siguiente intento.
 * - Al terminar, si el servidor declaró tamaño, se comprueba que el fichero
 *   tenga exactamente esos bytes; si no, la descarga se da por incompleta.
 */
class DescargadorHttpUrlConnection(
    private val userAgent: String = USER_AGENT_AUDILIBROS,
) : DescargadorHttp {

    override suspend fun descargar(
        url: String,
        destino: File,
        onProgress: (Long, Long) -> Unit,
    ): RespuestaDeDescarga = withContext(Dispatchers.IO) {
        destino.parentFile?.mkdirs()
        val previos = if (destino.isFile) destino.length() else 0L
        val conexion = abrir(url)
        try {
            prepararPeticion(conexion, previos)
            val codigo = conexion.responseCode
            when (codigo) {
                HTTP_SIN_RANGO -> return@withContext RespuestaDeDescarga(
                    codigoHttp = codigo,
                    bytesTotales = previos,
                    reanudada = true,
                )

                HTTP_OK, HTTP_PARCIAL -> Unit
                else -> throw ErrorHttp(codigo, url)
            }
            val reanudada = codigo == HTTP_PARCIAL && previos > 0
            val total = totalEsperado(conexion, previos, reanudada)
            escribir(conexion, destino, append = reanudada, total = total, onProgress = onProgress)
            val descargado = destino.length()
            if (total >= 0 && descargado != total) {
                throw IOException(
                    "La descarga quedó incompleta: $descargado de $total bytes ($url)",
                )
            }
            RespuestaDeDescarga(
                codigoHttp = codigo,
                bytesTotales = if (total >= 0) total else descargado,
                reanudada = reanudada,
            )
        } finally {
            conexion.disconnect()
        }
    }

    override suspend fun getTexto(url: String): String = withContext(Dispatchers.IO) {
        val conexion = abrir(url)
        try {
            conexion.setRequestProperty("User-Agent", userAgent)
            conexion.setRequestProperty("Accept", "application/json")
            val codigo = conexion.responseCode
            if (codigo != HTTP_OK) throw ErrorHttp(codigo, url)
            conexion.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
        } finally {
            conexion.disconnect()
        }
    }

    private fun abrir(url: String): HttpURLConnection {
        val conexion = URL(url).openConnection() as HttpURLConnection
        conexion.requestMethod = "GET"
        conexion.connectTimeout = TIEMPO_CONEXION_MS
        conexion.readTimeout = TIEMPO_LECTURA_MS
        conexion.useCaches = false
        conexion.instanceFollowRedirects = true
        return conexion
    }

    private fun prepararPeticion(conexion: HttpURLConnection, previos: Long) {
        conexion.setRequestProperty("User-Agent", userAgent)
        conexion.setRequestProperty("Accept", "*/*")
        if (previos > 0) conexion.setRequestProperty("Range", "bytes=$previos-")
    }

    /**
     * Tamaño total esperado del fichero: del `Content-Range` si lo trae, o de
     * `Content-Length` sumando lo ya descargado cuando se reanuda. `-1` cuando
     * el servidor no lo declara.
     */
    private fun totalEsperado(
        conexion: HttpURLConnection,
        previos: Long,
        reanudada: Boolean,
    ): Long {
        val totalDeclarado = conexion.getHeaderField("Content-Range")
            ?.substringAfterLast('/')
            ?.trim()
            ?.toLongOrNull()
        if (totalDeclarado != null && totalDeclarado >= 0) return totalDeclarado
        val contenido = conexion.contentLengthLong
        if (contenido < 0) return -1
        return if (reanudada) previos + contenido else contenido
    }

    private suspend fun escribir(
        conexion: HttpURLConnection,
        destino: File,
        append: Boolean,
        total: Long,
        onProgress: (Long, Long) -> Unit,
    ) {
        var escritos = if (append) destino.length() else 0L
        conexion.inputStream.use { origen ->
            FileOutputStream(destino, append).use { salida ->
                val buffer = ByteArray(BUFFER_BYTES)
                while (true) {
                    coroutineContext.ensureActive()
                    val leidos = origen.read(buffer)
                    if (leidos == -1) break
                    salida.write(buffer, 0, leidos)
                    escritos += leidos
                    onProgress(escritos, total)
                }
            }
        }
    }

    private companion object {
        const val TIEMPO_CONEXION_MS = 15_000
        const val TIEMPO_LECTURA_MS = 30_000
        const val BUFFER_BYTES = 64 * 1024
        const val HTTP_OK = 200
        const val HTTP_PARCIAL = 206
        const val HTTP_SIN_RANGO = 416
    }
}
