package com.artur282.aurea.playback

/**
 * Detector puro del doble toque de las teclas multimedia de un auricular
 * Bluetooth, sin dependencias de Android ni de Media3: el servicio le pasa el
 * botón y un reloj monótono, y decide con el resultado si programa el salto de
 * capítulo con retardo, si lo cancela para buscar 15/30 s o si debe ejecutar ya
 * una pulsación que quedó pendiente.
 *
 * El detector no vence solo: cuando el retardo del servicio expira, el
 * servicio debe llamar a [reset] para que una pulsación posterior no se
 * confunda con un doble toque.
 *
 * La verificación física con un auricular real queda pendiente; los tests JVM
 * cubren el detector y el clampeo del salto, no la ruta del sistema
 * operativo.
 */
class DoubleTapDetector(
    private val windowMs: Long = WINDOW_MS,
) {

    private var pendingButton: Button? = null
    private var pendingAtMs: Long = 0L

    /**
     * Registra una pulsación de [button] en [timestampMs] y devuelve qué hacer:
     * [Tap.First] deja la acción pendiente del retardo, [Tap.DoubleTap]
     * confirma el doble toque y [Tap.Flush] avisa que había una pulsación
     * anterior que debe ejecutarse de inmediato antes de esperar la nueva.
     */
    fun onTap(button: Button, timestampMs: Long): Tap {
        val pending = pendingButton
        val withinWindow = pending != null &&
            timestampMs >= pendingAtMs &&
            timestampMs - pendingAtMs <= windowMs
        if (withinWindow && pending == button) {
            reset()
            return Tap.DoubleTap(button)
        }
        reset()
        pendingButton = button
        pendingAtMs = timestampMs
        return if (pending != null) {
            Tap.Flush(pending = pending, button = button)
        } else {
            Tap.First(button)
        }
    }

    /** Botón cuya acción sigue esperando a un posible segundo toque, o `null`. */
    fun pending(): Button? = pendingButton

    /** Olvida la pulsación pendiente (lo llama el servicio al vencer el retardo). */
    fun reset() {
        pendingButton = null
        pendingAtMs = 0L
    }

    /** Botones multimedia que participan del doble toque. */
    enum class Button {
        NEXT,
        PREVIOUS,
    }

    /** Resultado de una pulsación para el dueño del detector. */
    sealed interface Tap {

        /** Primer toque: programar la acción normal dentro de [WINDOW_MS]. */
        data class First(val button: Button) : Tap

        /** Segundo toque dentro de la ventana: cancelar el retardo y buscar. */
        data class DoubleTap(val button: Button) : Tap

        /** Había otra pulsación pendiente: ejecutar [pending] ya y esperar [button]. */
        data class Flush(val pending: Button, val button: Button) : Tap
    }

    companion object {
        /**
         * Ventana del doble toque. Los auriculares suelen mandar el segundo
         * evento en menos de 300 ms; 350 ms deja margen sin sentirse lento.
         */
        const val WINDOW_MS = 350L
    }
}

/**
 * Traduce el doble toque al salto de tiempo: la tecla siguiente avanza 30 s y
 * la anterior retrocede 15 s. El retroceso se recorta a 0 para no pedir una
 * posición negativa y el avance queda a cargo del reproductor, que lo recorta
 * contra la duración real del capítulo.
 */
internal object DoubleTapSeek {

    /** Milisegundos que retrocede el doble toque de la tecla anterior. */
    const val REWIND_MS = 15_000L

    /** Milisegundos que avanza el doble toque de la tecla siguiente. */
    const val FORWARD_MS = 30_000L

    /** Posición destino del doble toque desde [positionMs], nunca menor que 0. */
    fun targetFrom(positionMs: Long, button: DoubleTapDetector.Button): Long =
        when (button) {
            DoubleTapDetector.Button.NEXT -> positionMs + FORWARD_MS
            DoubleTapDetector.Button.PREVIOUS -> (positionMs - REWIND_MS).coerceAtLeast(0L)
        }
}
