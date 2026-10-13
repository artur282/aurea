package com.artur282.audilibros

/**
 * Cuenta actividades arrancadas: con al menos una, la app está en primer plano
 * y la cola de conversión puede encolar el siguiente capítulo. Puro para
 * poder probarlo en JVM; [AppForegroundState] le enchufa los callbacks del
 * ciclo de vida.
 */
internal class ForegroundCounter {

    private var started = 0

    val isInForeground: Boolean get() = started > 0

    fun onStarted() {
        started++
    }

    fun onStopped() {
        started = (started - 1).coerceAtLeast(0)
    }
}
