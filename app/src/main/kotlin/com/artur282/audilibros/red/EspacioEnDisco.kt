package com.artur282.audilibros.red

import android.os.StatFs
import java.io.File
import java.io.IOException

/**
 * Espacio libre del volumen que alberga [destino]. La implementación real usa
 * `StatFs`; los tests JVM la doblan para no tocar el sistema de ficheros.
 */
fun interface EspacioEnDisco {
    fun libreEn(destino: File): Long
}

/** [EspacioEnDisco] sobre `StatFs` del directorio de descargas. */
class EspacioEnDiscoStatFs : EspacioEnDisco {

    override fun libreEn(destino: File): Long =
        StatFs(destino.absolutePath).availableBytes
}

/**
 * La descarga no cabe en disco; el mensaje dice lo necesario y lo que queda
 * para que el usuario pueda hacer sitio antes de reintentar.
 */
class EspacioInsuficienteException(necesarios: Long, libres: Long) : IOException(
    "No hay espacio suficiente en disco: se necesitan ${enMegas(necesarios)} " +
        "y quedan ${enMegas(libres)}",
)

private fun enMegas(bytes: Long): String = "${bytes / (1024 * 1024)} MB"
