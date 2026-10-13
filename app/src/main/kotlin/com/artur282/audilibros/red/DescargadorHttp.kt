package com.artur282.audilibros.red

import java.io.File
import java.io.IOException

/** User-Agent identificable que piden las APIs (Gutendex, Gutenberg, voces). */
const val USER_AGENT_AUDILIBROS = "Audilibros/0.1 (Android; https://github.com/artur282)"

/** Resultado de una descarga: código HTTP, bytes esperados y si se reanudó. */
data class RespuestaDeDescarga(
    val codigoHttp: Int,
    val bytesTotales: Long,
    val reanudada: Boolean,
)

/** Respuesta HTTP inesperada (4xx/5xx); el código viaja para mensajes honestos. */
class ErrorHttp(val codigo: Int, val url: String) :
    IOException("El servidor respondió HTTP $codigo en $url")

/**
 * Descarga HTTPS cancelable por `Range`. En producción la implementa
 * [DescargadorHttpUrlConnection]; los tests JVM la sustituyen por dobles.
 */
interface DescargadorHttp {

    /**
     * Descarga [url] a [destino] reanudando si ya hay bytes: pide `Range` desde
     * el tamaño actual, respeta el 206 (continúa), el 200 (reinicia) y el 416
     * (ya estaba completo). [onProgress] recibe `(bytesDescargados, bytesTotales)`
     * con `bytesTotales = -1` cuando el servidor no declara tamaño.
     */
    suspend fun descargar(
        url: String,
        destino: File,
        onProgress: (bytesDescargados: Long, bytesTotales: Long) -> Unit,
    ): RespuestaDeDescarga

    /** Cuerpo de texto de [url]; falla con [ErrorHttp] si no es 200. */
    suspend fun getTexto(url: String): String
}
