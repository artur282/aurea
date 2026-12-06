package com.artur282.aurea.player

/** Motivo por el que el rebobinado inteligente decide retroceder. */
enum class SmartRewindTrigger {

    /** La pausa superó [SmartRewindPolicy.LONG_PAUSE_MS]. */
    LONG_PAUSE,

    /** Los auriculares volvieron y el audio se reanuda. */
    HEADPHONES_RECONNECTED,
}

/**
 * Rebobinado decidido al reanudar: [targetMs] es la posición destino,
 * [rewindMs] cuánto se retrocede desde la posición de reanudación y
 * [trigger] por qué se decidió.
 */
data class SmartRewind(
    val targetMs: Long,
    val rewindMs: Long,
    val trigger: SmartRewindTrigger,
)

/**
 * Política pura del rebobinado inteligente (S5): al reanudar tras más de
 * [LONG_PAUSE_MS] de pausa —o cuando los auriculares vuelven a conectarse—
 * retrocede al inicio de la frase activa o, si no se conoce, [DEFAULT_REWIND_MS]
 * segundos, nunca por debajo de cero. Una pausa corta no rebobina.
 *
 * El reloj se inyecta para probar pausas sin esperas reales. La política
 * guarda una única marca de pausa: [onPaused] al detenerse, [onResumed] al
 * volver a sonar y [cancel] cuando el usuario reposiciona a mano, para que el
 * rebobinado manual mande sobre el inteligente.
 */
class SmartRewindPolicy(
    private val clock: () -> Long = System::currentTimeMillis,
) {

    private var pausedAtMs: Long? = null

    /** El reproductor se detuvo: arranca la cuenta de la pausa. */
    fun onPaused() {
        pausedAtMs = clock()
    }

    /**
     * El reproductor vuelve a sonar en [positionMs]; [sentenceStartMs] es el
     * inicio de la frase activa del read-along, si se conoce. Devuelve el
     * rebobinado a aplicar o `null` si la pausa fue corta y no hubo
     * reconexión. Consume la pausa: una segunda llamada no vuelve a rebobinar.
     */
    fun onResumed(
        positionMs: Long,
        sentenceStartMs: Long? = null,
        headphonesReconnected: Boolean = false,
    ): SmartRewind? {
        val pausedForMs = pausedAtMs?.let { (clock() - it).coerceAtLeast(0L) }
        pausedAtMs = null
        val trigger = when {
            headphonesReconnected -> SmartRewindTrigger.HEADPHONES_RECONNECTED
            pausedForMs != null && pausedForMs > LONG_PAUSE_MS -> SmartRewindTrigger.LONG_PAUSE
            else -> return null
        }
        val sentenceStart = sentenceStartMs?.takeIf { it < positionMs }
        val targetMs = (sentenceStart ?: (positionMs - DEFAULT_REWIND_MS)).coerceAtLeast(0L)
        if (targetMs >= positionMs) return null
        return SmartRewind(
            targetMs = targetMs,
            rewindMs = positionMs - targetMs,
            trigger = trigger,
        )
    }

    /** El usuario reposicionó a mano: se olvida la pausa pendiente. */
    fun cancel() {
        pausedAtMs = null
    }

    companion object {

        /** Duración de pausa a partir de la cual se rebobina. */
        const val LONG_PAUSE_MS = 10L * 60L * 1_000L

        /** Retroceso por defecto cuando no hay frase activa (dentro de 3–5 s). */
        const val DEFAULT_REWIND_MS = 4_000L
    }
}
