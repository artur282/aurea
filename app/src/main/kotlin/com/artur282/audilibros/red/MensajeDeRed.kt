package com.artur282.audilibros.red

import com.artur282.audilibros.descargas.SinEpubException
import com.artur282.audilibros.voz.descarga.ChecksumInvalidoException
import java.net.ConnectException
import java.net.SocketTimeoutException
import java.net.UnknownHostException

/**
 * Traducción única de los fallos de las descargas manuales a avisos en
 * español, compartida por Gutenberg y el catálogo de voces: sin conexión,
 * HTTP 4xx/5xx, libro sin EPUB, checksum corrupto y disco lleno se distinguen
 * para que el aviso sea accionable (reintentar, hacer sitio o elegir otro
 * libro), nunca un volcado técnico.
 */
object MensajeDeRed {

    /** Sin red: en modo avión la app entera funciona salvo estas descargas. */
    const val SIN_CONEXION =
        "Sin conexión. Las descargas son manuales: vuelve a intentarlo cuando tengas red."

    /** El libro no ofrece EPUB en el catálogo. */
    const val SIN_EPUB = "Este libro no ofrece EPUB"

    /** El checksum publicado no cuadró: el fichero se descartó. */
    const val DESCARGA_CORRUPTA = "La descarga llegó corrupta; se descartó"

    /** Traduce [error] al aviso que pinta la pantalla. */
    fun desde(error: Throwable): String = when (error) {
        is UnknownHostException, is ConnectException, is SocketTimeoutException -> SIN_CONEXION
        is ErrorHttp -> mensajeDeHttp(error.codigo)
        is SinEpubException -> error.message ?: SIN_EPUB
        is ChecksumInvalidoException -> DESCARGA_CORRUPTA
        is EspacioInsuficienteException -> error.message ?: "No hay espacio suficiente en disco"
        else -> error.message?.takeIf { it.isNotBlank() } ?: error::class.java.simpleName
    }

    private fun mensajeDeHttp(codigo: Int): String = when {
        codigo == 408 || codigo == 429 ->
            "El servidor está ocupado (HTTP $codigo). Vuelve a intentarlo."
        codigo in 500..599 ->
            "El servidor falló (HTTP $codigo). Vuelve a intentarlo."
        else -> "El servidor respondió HTTP $codigo. Vuelve a intentarlo."
    }
}
