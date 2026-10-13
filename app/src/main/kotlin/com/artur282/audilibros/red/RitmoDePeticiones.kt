package com.artur282.audilibros.red

import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * Ritmo mínimo entre peticiones a una API pública de buena voluntad (Gutendex
 * o cualquier catálogo similar). El cliente llama a [esperarTurno] antes de
 * cada petición; la primera pasa sin espera y las siguientes respetan
 * [intervaloMs] desde la anterior.
 *
 * [ahora] y [dormir] son inyectables para el test JVM: con un reloj falso y un
 * `dormir` que avanza ese reloj, la espera se comprueba sin dormir de verdad.
 */
class RitmoDePeticiones(
    private val intervaloMs: Long = INTERVALO_POR_DEFECTO_MS,
    private val ahora: () -> Long = { System.nanoTime() / 1_000_000 },
    private val dormir: suspend (Long) -> Unit = { delay(it) },
) {

    private val mutex = Mutex()
    private var ultimaPeticionMs: Long? = null

    /** Espera lo que falte para cumplir el intervalo desde la petición anterior. */
    suspend fun esperarTurno() = mutex.withLock {
        val anterior = ultimaPeticionMs
        if (anterior != null) {
            val falta = intervaloMs - (ahora() - anterior)
            if (falta > 0) dormir(falta)
        }
        ultimaPeticionMs = ahora()
    }

    companion object {
        /** 350 ms entre peticiones: margen bajo el ~1 req/s razonable. */
        const val INTERVALO_POR_DEFECTO_MS = 350L
    }
}
