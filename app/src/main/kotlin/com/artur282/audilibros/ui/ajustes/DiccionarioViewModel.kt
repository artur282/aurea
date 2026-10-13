package com.artur282.audilibros.ui.ajustes

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.artur282.audilibros.AudilibrosApp
import com.artur282.audilibros.core.text.PronunciationDictionary
import com.artur282.audilibros.core.text.PronunciationDictionaryJson
import com.artur282.audilibros.core.text.PronunciationRule
import com.artur282.audilibros.core.text.TextNormalizer
import com.artur282.audilibros.data.settings.AjustesDeDiccionario
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** Una fila editable del diccionario, con el error de su patrón si lo tiene. */
data class ReglaEditable(
    val patron: String = "",
    val reemplazo: String = "",
    val errorPatron: String? = null,
)

/** Estado de la pantalla del diccionario de pronunciación. */
data class DiccionarioUiState(
    val cargando: Boolean = true,
    val reglas: List<ReglaEditable> = emptyList(),
    val hayCambios: Boolean = false,
    val guardando: Boolean = false,
    val probarEntrada: String = "",
    val probarSalida: String? = null,
    val error: String? = null,
) {
    /** Alguna regla tiene el patrón vacío o no compila: no se puede guardar. */
    val hayErroresDePatron: Boolean get() = reglas.any { it.errorPatron != null }
}

/**
 * Dueño de la pantalla «Diccionario de pronunciación»: carga las reglas
 * guardadas, valida cada patrón mientras se teclea, guarda sólo si todas son
 * válidas y prueba la normalización completa con el diccionario resultante.
 *
 * El guardado avisa en la propia pantalla de que las reglas se aplican al
 * reconvertir un capítulo: los capítulos ya convertidos conservan su audio.
 */
class DiccionarioViewModel(
    private val ajustes: AjustesDeDiccionario,
) : ViewModel() {

    private val _uiState = MutableStateFlow(DiccionarioUiState())
    val uiState: StateFlow<DiccionarioUiState> = _uiState.asStateFlow()

    init {
        cargarDiccionario()
    }

    /** Añade una regla vacía (nace con el error de patrón a la vista). */
    fun onAgregarRegla() {
        _uiState.update { state ->
            state.copyConReglas(
                state.reglas + ReglaEditable(
                    errorPatron = PronunciationDictionaryJson.patternError(""),
                ),
            )
        }
    }

    /** Actualiza el patrón y revalida esa regla en el momento. */
    fun onCambiarPatron(indice: Int, valor: String) {
        cambiarRegla(indice) { regla ->
            regla.copy(
                patron = valor,
                errorPatron = PronunciationDictionaryJson.patternError(valor),
            )
        }
    }

    fun onCambiarReemplazo(indice: Int, valor: String) {
        cambiarRegla(indice) { regla -> regla.copy(reemplazo = valor) }
    }

    /** Borra la regla [indice]; el resto conserva su orden. */
    fun onEliminarRegla(indice: Int) {
        _uiState.update { state ->
            state.copyConReglas(
                state.reglas.filterIndexed { posicion, _ -> posicion != indice },
            )
        }
    }

    fun onCambiarProbarEntrada(texto: String) {
        _uiState.update { it.copy(probarEntrada = texto, probarSalida = null) }
    }

    /** Normaliza la entrada con las reglas válidas; las inválidas se ignoran. */
    fun onProbar() {
        val state = _uiState.value
        val dictionary = PronunciationDictionary.of(
            state.reglas.filter { it.errorPatron == null }.map { it.aRule() },
        )
        _uiState.update {
            it.copy(
                probarSalida = TextNormalizer.normalize(it.probarEntrada, dictionary),
                error = null,
            )
        }
    }

    /** Serializa y persiste las reglas; con algún patrón inválido no escribe. */
    fun onGuardar() {
        val state = _uiState.value
        if (state.hayErroresDePatron) {
            _uiState.update { it.copy(error = ERROR_PATRONES) }
            return
        }
        val json = PronunciationDictionaryJson.toJson(state.reglas.map { it.aRule() })
        _uiState.update { it.copy(guardando = true, error = null) }
        viewModelScope.launch {
            try {
                ajustes.setDiccionarioPronunciacion(json)
                _uiState.update { it.copy(guardando = false, hayCambios = false) }
            } catch (cancelada: CancellationException) {
                throw cancelada
            } catch (error: Exception) {
                _uiState.update { it.copy(guardando = false, error = error.readableMessage()) }
            }
        }
    }

    private fun cargarDiccionario() {
        viewModelScope.launch {
            try {
                val reglas = PronunciationDictionaryJson.parse(
                    ajustes.diccionarioPronunciacion.first(),
                ).map { rule ->
                    ReglaEditable(patron = rule.pattern, reemplazo = rule.replacement)
                }
                _uiState.update {
                    it.copy(cargando = false, reglas = reglas, hayCambios = false)
                }
            } catch (cancelada: CancellationException) {
                throw cancelada
            } catch (error: Exception) {
                _uiState.update {
                    it.copy(cargando = false, error = error.readableMessage())
                }
            }
        }
    }

    private fun cambiarRegla(indice: Int, cambio: (ReglaEditable) -> ReglaEditable) {
        _uiState.update { state ->
            state.copyConReglas(
                state.reglas.mapIndexed { posicion, regla ->
                    if (posicion == indice) cambio(regla) else regla
                },
            )
        }
    }

    private fun DiccionarioUiState.copyConReglas(reglas: List<ReglaEditable>) =
        copy(reglas = reglas, hayCambios = true, probarSalida = null)

    companion object {
        const val ERROR_PATRONES = "Corrige las reglas con el patrón en rojo antes de guardar"

        /** Cablea la pantalla con el contenedor de la app (producción). */
        fun factory(app: AudilibrosApp): ViewModelProvider.Factory = viewModelFactory {
            initializer { DiccionarioViewModel(app.settings) }
        }
    }
}

private fun ReglaEditable.aRule() = PronunciationRule(patron, reemplazo)

private fun Throwable.readableMessage(): String =
    message?.takeIf { it.isNotBlank() } ?: this::class.java.simpleName
