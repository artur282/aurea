package com.artur282.audilibros.player

import com.artur282.audilibros.data.settings.AjustesDeReproduccion
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/**
 * Doble en memoria de [AjustesDeReproduccion]: los tests controlan el valor
 * publicado y comprueban qué se persiste, sin montar un DataStore.
 */
internal class FakeAjustesDeReproduccion(
    velocidadInicial: Float = AjustesDeReproduccion.VELOCIDAD_POR_DEFECTO,
    rebobinadoInicial: Int = AjustesDeReproduccion.REBOBINADO_POR_DEFECTO,
) : AjustesDeReproduccion {

    private val _velocidad = MutableStateFlow(velocidadInicial)
    private val _rebobinado = MutableStateFlow(rebobinadoInicial)

    override val velocidadPorDefecto: StateFlow<Float> = _velocidad
    override val rebobinadoSegundos: StateFlow<Int> = _rebobinado

    val velocidadesGuardadas = mutableListOf<Float>()
    val rebobinadosGuardados = mutableListOf<Int>()

    override suspend fun setVelocidadPorDefecto(velocidad: Float) {
        velocidadesGuardadas += velocidad
        _velocidad.value = velocidad
    }

    override suspend fun setRebobinadoSegundos(segundos: Int) {
        rebobinadosGuardados += segundos
        _rebobinado.value = segundos
    }
}
