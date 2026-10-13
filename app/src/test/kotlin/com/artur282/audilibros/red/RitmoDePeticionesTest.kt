package com.artur282.audilibros.red

import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * Contrato de [RitmoDePeticiones]: la primera petición pasa sin espera y cada
 * una siguiente respeta el intervalo desde la anterior, con un reloj falso que
 * evita dormir de verdad.
 */
class RitmoDePeticionesTest {

    @Test
    fun `la primera peticion no espera y las demas cumplen el intervalo`() = runTest {
        var reloj = 0L
        val esperas = mutableListOf<Long>()
        val ritmo = RitmoDePeticiones(
            intervaloMs = 350,
            ahora = { reloj },
            dormir = { espera ->
                esperas += espera
                reloj += espera
            },
        )

        ritmo.esperarTurno()
        assertEquals(emptyList<Long>(), esperas)

        ritmo.esperarTurno()
        assertEquals(listOf(350L), esperas)

        reloj += 100
        ritmo.esperarTurno()
        assertEquals(listOf(350L, 250L), esperas)

        reloj += 400
        ritmo.esperarTurno()
        assertEquals(listOf(350L, 250L), esperas)
    }

    @Test
    fun `el intervalo por defecto deja margen bajo 1 req s`() {
        assertEquals(350L, RitmoDePeticiones.INTERVALO_POR_DEFECTO_MS)
    }
}
