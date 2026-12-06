package com.artur282.aurea.voz

import android.content.Context
import com.artur282.aurea.voz.catalogo.VozRemota
import com.artur282.aurea.voz.catalogo.VocesRemotas
import com.artur282.aurea.voz.descarga.DescargadorDeVoces
import com.artur282.aurea.voz.descarga.ProgresoDeDescarga
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Mensaje común cuando se intenta convertir sin una voz instalada. */
const val MENSAJE_VOZ_EN_PREPARACION =
    "La voz todavía se está preparando. Esperá a que termine la descarga."

/** Estado de la provisión automática de la voz por defecto. */
sealed interface EstadoProvisionalVoz {
    data object Comprobando : EstadoProvisionalVoz
    data class Descargando(val progreso: ProgresoDeDescarga) : EstadoProvisionalVoz
    data object Instalada : EstadoProvisionalVoz
    data class Error(val mensaje: String) : EstadoProvisionalVoz
}

/**
 * Instala automáticamente la primera voz española del catálogo cuando la app
 * arranca sin ninguna voz provisionada. La descarga es reanudable (se conserva
 * el archivo .part) y publica su progreso para que la biblioteca lo muestre.
 * La conversión queda bloqueada hasta que el estado sea Instalada.
 */
class ProvisionamientoDeVoz(
    private val context: Context,
    private val descargador: DescargadorDeVoces,
    private val scope: CoroutineScope,
    private val catalogo: List<VozRemota> = VocesRemotas.TODAS,
) {

    private val _estado = MutableStateFlow<EstadoProvisionalVoz>(
        if (VoiceResolver.resolve(context) != null) {
            EstadoProvisionalVoz.Instalada
        } else {
            EstadoProvisionalVoz.Comprobando
        },
    )

    val estado: StateFlow<EstadoProvisionalVoz> = _estado.asStateFlow()

    private var trabajo: Job? = null

    /** Arranca la descarga si aún no hay voz; es idempotente. */
    fun asegurar() {
        if (VoiceResolver.resolve(context) != null) {
            _estado.value = EstadoProvisionalVoz.Instalada
            return
        }
        if (trabajo?.isActive == true) return
        val voz = catalogo.firstOrNull()
        val fuente = voz?.fuentes?.firstOrNull()
        if (voz == null || fuente == null) {
            _estado.value = EstadoProvisionalVoz.Error("No hay una voz disponible para instalar.")
            return
        }
        _estado.value = EstadoProvisionalVoz.Comprobando
        trabajo = scope.launch {
            try {
                withContext(Dispatchers.IO) {
                    descargador.descargar(voz, fuente) { progreso ->
                        _estado.value = EstadoProvisionalVoz.Descargando(progreso)
                    }
                }
                _estado.value = if (VoiceResolver.resolve(context) != null) {
                    EstadoProvisionalVoz.Instalada
                } else {
                    EstadoProvisionalVoz.Error("La voz se descargó pero no se pudo verificar.")
                }
            } catch (cancelada: CancellationException) {
                throw cancelada
            } catch (error: Exception) {
                _estado.value = EstadoProvisionalVoz.Error(
                    error.message?.takeIf { it.isNotBlank() }
                        ?: "No se pudo descargar la voz. Revisá la conexión.",
                )
            }
        }
    }

    /** Botón «Reintentar»: vuelve a arrancar tras un error. */
    fun reintentar() {
        trabajo = null
        asegurar()
    }
}
