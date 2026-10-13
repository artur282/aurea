package com.artur282.audilibros.ui.ajustes

import com.artur282.audilibros.data.settings.AjustesDeDiccionario
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/**
 * Doble en memoria de [AjustesDeDiccionario]: los tests controlan el JSON
 * publicado y comprueban qué se persiste, sin montar un DataStore.
 */
internal class FakeAjustesDeDiccionario(
    inicial: String = AjustesDeDiccionario.DICCIONARIO_VACIO,
) : AjustesDeDiccionario {

    private val state = MutableStateFlow(inicial)

    override val diccionarioPronunciacion: StateFlow<String> = state

    val guardados = mutableListOf<String>()

    override suspend fun setDiccionarioPronunciacion(json: String) {
        guardados += json
        state.value = json
    }
}
