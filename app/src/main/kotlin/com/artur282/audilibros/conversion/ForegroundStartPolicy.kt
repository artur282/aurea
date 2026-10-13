package com.artur282.audilibros.conversion

import android.content.pm.ServiceInfo
import android.os.Build

/**
 * Degradación del arranque en primer plano del capítulo.
 *
 * Desde Android 12 el sistema puede negar el FGS de un Worker que intenta
 * arrancar con la app en segundo plano
 * (`ForegroundServiceStartNotAllowedException`) o porque el tipo de servicio
 * no esté declarado; ambas son `IllegalStateException`. En ese caso el capítulo
 * falla con un motivo accionable en vez de tumbar el proceso, y la UI ofrece
 * «Reintentar» (la cola no revive un `FAILED` sola).
 *
 * Puro a propósito: el mapeo de errores y el tipo de servicio se prueban en JVM
 * (`ForegroundStartPolicyTest`).
 */
internal object ForegroundStartPolicy {

    /**
     * Tipo con el que se declara el FGS de conversión según la API: desde
     * Android 10 (API 29) `mediaProcessing`, obligatorio desde Android 14 para
     * `SystemForegroundService`; antes no se declara tipo.
     */
    fun mediaProcessingType(apiLevel: Int): Int =
        if (apiLevel >= Build.VERSION_CODES.Q) {
            ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROCESSING
        } else {
            NO_SERVICE_TYPE
        }

    /** Tipo `none` (0) sin depender del constante deprecado de `ServiceInfo`. */
    const val NO_SERVICE_TYPE = 0

    /** `true` si el sistema bloqueó el FGS, aunque venga envuelto en otro error. */
    fun isBlocked(error: Throwable): Boolean =
        causeChain(error).any { it is IllegalStateException }

    /** Motivo para la fila `FAILED` del capítulo. */
    fun failureMessage(error: Throwable): String =
        if (isBlocked(error)) "$BLOCKED_MESSAGE: ${error.describe()}" else error.describe()

    private fun causeChain(error: Throwable): Sequence<Throwable> =
        generateSequence(error) { causa -> causa.cause?.takeIf { it !== causa } }
            .take(MAX_CAUSES)

    private fun Throwable.describe(): String =
        message?.takeIf { it.isNotBlank() } ?: this::class.java.simpleName

    private const val MAX_CAUSES = 16
    private const val BLOCKED_MESSAGE =
        "El sistema no permitió el servicio en primer plano (app en segundo plano " +
            "o tipo sin declarar); abre Audilibros y reintenta la conversión"
}
