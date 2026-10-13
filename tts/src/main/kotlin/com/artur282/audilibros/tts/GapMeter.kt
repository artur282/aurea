package com.artur282.audilibros.tts

/**
 * Contabilidad pura del silencio audible antes de una frase.
 *
 * El escritor del pipeline empieza a esperar la frase siguiente con
 * [beginWait], suma cada ventana de `poll` con [addWaitWindow] (incluidas las
 * que expiran sin audio) y, cuando el audio llega, [endWait] devuelve la
 * espera total menos el audio que ya cubría la espera: el silencio que
 * realmente se oye. Sin esa suma, un `poll` de timeout corto toparía el hueco
 * medido a su ventana aunque la síntesis tardara 800 ms.
 *
 * Es JVM puro: recibe los milisegundos ya medidos, sin reloj ni `android.*`.
 */
class GapMeter {

    private var waiting = false
    private var waitedMs = 0L
    private var bufferedAtStartMs = 0L

    /** Empieza a esperar con [bufferedAtStartMs] de audio aún por sonar. */
    fun beginWait(bufferedAtStartMs: Long) {
        waiting = true
        waitedMs = 0L
        this.bufferedAtStartMs = bufferedAtStartMs.coerceAtLeast(0L)
    }

    /** Suma [windowMs] de una ventana de espera; ninguna se descarta. */
    fun addWaitWindow(windowMs: Long) {
        check(waiting) { "addWaitWindow sin beginWait" }
        waitedMs += windowMs.coerceAtLeast(0L)
    }

    /** Cierra la espera y devuelve el silencio audible (nunca negativo). */
    fun endWait(): Long {
        check(waiting) { "endWait sin beginWait" }
        waiting = false
        return (waitedMs - bufferedAtStartMs).coerceAtLeast(0L)
    }
}
