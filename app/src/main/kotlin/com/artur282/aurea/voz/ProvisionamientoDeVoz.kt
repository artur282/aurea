package com.artur282.aurea.voz

import android.content.Context
import androidx.work.ExistingWorkPolicy
import androidx.work.WorkInfo
import androidx.work.WorkManager
import androidx.work.await
import com.artur282.aurea.voz.catalogo.VozRemota
import com.artur282.aurea.voz.catalogo.VocesRemotas
import com.artur282.aurea.voz.descarga.ProgresoDeDescarga
import com.artur282.aurea.voz.descarga.ProgresoDeTrabajoDeVoz
import com.artur282.aurea.voz.descarga.VozWorker
import java.util.concurrent.atomic.AtomicBoolean
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.launch

/** Mensaje común cuando se intenta convertir sin una voz instalada. */
const val MENSAJE_VOZ_EN_PREPARACION =
    "No hay una voz instalada. Descargala desde el aviso de la Biblioteca y volvé a intentar."

/** Estado de la provisión automática de la voz por defecto. */
sealed interface EstadoProvisionalVoz {
    data object Comprobando : EstadoProvisionalVoz

    /** No hay voz y todavía no se pidió descargarla (requiere consentimiento). */
    data object SinInstalar : EstadoProvisionalVoz
    data class Descargando(val progreso: ProgresoDeDescarga) : EstadoProvisionalVoz
    data object Instalada : EstadoProvisionalVoz
    data class Error(val mensaje: String) : EstadoProvisionalVoz
}

/**
 * Instala la primera voz española del catálogo cuando el usuario lo pide
 * explícitamente (la app ya no descarga el paquete por su cuenta al
 * arrancar; el aviso de la biblioteca muestra su tamaño real).
 *
 * El trabajo real lo ejecuta [VozWorker] en WorkManager: trabajo único con
 * [androidx.work.NetworkType.CONNECTED], política KEEP (nunca duplica la
 * descarga) y progreso persistido. Como WorkManager guarda el trabajo en disco,
 * la descarga **sobrevive a la muerte del proceso**: al volver, [asegurar]
 * reconstruye el estado desde el trabajo existente si sigue en curso y desde
 * [VoiceResolver] si ya terminó. La descarga sigue siendo la existente
 * ([com.artur282.aurea.voz.descarga.DescargadorDeVocesHttp]): SHA-256,
 * reanudación del `.part` e instalación atómica en `filesDir/voices`.
 *
 * [estado] publica [EstadoProvisionalVoz] con el mismo contrato de siempre y la
 * conversión queda bloqueada hasta que sea [EstadoProvisionalVoz.Instalada].
 *
 * **Flujo manual:** la descarga a demanda del catálogo (elegir otra voz,
 * cancelar, probar el mirror de Hugging Face) sigue en `VocesViewModel` con
 * [com.artur282.aurea.voz.descarga.DescargadorDeVocesHttp] y no pasa por este
 * proceso; el mutex de proceso del descargador serializa ambas descargas.
 */
class ProvisionamientoDeVoz(
    private val context: Context,
    private val workManager: WorkManager,
    private val scope: CoroutineScope,
    private val catalogo: List<VozRemota> = VocesRemotas.TODAS,
) {

    private val _estado = MutableStateFlow<EstadoProvisionalVoz>(
        if (VoiceResolver.resolve(context) != null) {
            EstadoProvisionalVoz.Instalada
        } else {
            EstadoProvisionalVoz.SinInstalar
        },
    )

    val estado: StateFlow<EstadoProvisionalVoz> = _estado.asStateFlow()

    private val observando = AtomicBoolean(false)

    /** Arranca el trabajo si aún no hay voz; es idempotente (KEEP). */
    fun asegurar() {
        if (VoiceResolver.resolve(context) != null) {
            _estado.value = EstadoProvisionalVoz.Instalada
            return
        }
        // Un reintento vuelve a «Comprobando», pero un progreso en curso no se pisa.
        if (_estado.value is EstadoProvisionalVoz.Error) {
            _estado.value = EstadoProvisionalVoz.Comprobando
        }
        val voz = catalogo.firstOrNull()
        val fuente = voz?.fuentes?.firstOrNull()
        if (voz == null || fuente == null) {
            _estado.value = EstadoProvisionalVoz.Error("No hay una voz disponible para instalar.")
            return
        }
        observar()
        scope.launch {
            runCatching {
                workManager.enqueueUniqueWork(
                    VozWorker.UNIQUE_NAME,
                    ExistingWorkPolicy.KEEP,
                    VozWorker.request(voz, fuente),
                ).await()
            }.onFailure { error ->
                _estado.value = EstadoProvisionalVoz.Error(
                    error.message?.takeIf { it.isNotBlank() }
                        ?: "No se pudo programar la descarga de la voz.",
                )
            }
        }
    }

    /** Botón «Reintentar»: vuelve a arrancar tras un error. */
    fun reintentar() {
        asegurar()
    }

    /**
     * Observa la única descarga automática: su progreso y su desenlace. Se
     * engancha una sola vez; el flujo por nombre único también ve el trabajo
     * recuperado tras una muerte del proceso.
     */
    private fun observar() {
        if (!observando.compareAndSet(false, true)) return
        scope.launch {
            workManager.getWorkInfosForUniqueWorkFlow(VozWorker.UNIQUE_NAME).collect { infos ->
                _estado.value = EstadoDeTrabajoDeVoz.desde(
                    instalada = VoiceResolver.resolve(context) != null,
                    infos = infos,
                )
            }
        }
    }
}

/**
 * Traducción pura del estado de WorkManager al estado observable de la voz.
 *
 * Si la voz ya está en disco manda [EstadoProvisionalVoz.Instalada]; un trabajo
 * activo (ENQUEUED/RUNNING/BLOCKED) con progreso muestra
 * [EstadoProvisionalVoz.Descargando] y sin progreso [EstadoProvisionalVoz.Comprobando].
 * Al terminar, un fallo conserva el mensaje que dejó [VozWorker] en `KEY_ERROR`
 * y un éxito sin voz verificable es un error honesto (nunca un falso
 * «Instalada»). Un reintento en curso gana al fallo anterior.
 */
internal object EstadoDeTrabajoDeVoz {

    /** Mensaje de un éxito que no se puede verificar contra el disco. */
    const val MENSAJE_SIN_VERIFICAR = "La voz se descargó pero no se pudo verificar."

    /** Mensaje de un trabajo cancelado explícitamente. */
    const val MENSAJE_CANCELADA = "La descarga de la voz se canceló."

    fun desde(instalada: Boolean, infos: List<WorkInfo>): EstadoProvisionalVoz {
        if (instalada) return EstadoProvisionalVoz.Instalada
        val activo = infos.firstOrNull { !it.state.isFinished }
        if (activo != null) {
            val progreso = ProgresoDeTrabajoDeVoz.desdeDatos(activo.progress)
            return if (progreso != null) {
                EstadoProvisionalVoz.Descargando(progreso)
            } else {
                EstadoProvisionalVoz.Comprobando
            }
        }
        val fallido = infos.firstOrNull { it.state == WorkInfo.State.FAILED }
        if (fallido != null) {
            return EstadoProvisionalVoz.Error(mensajeDe(fallido))
        }
        if (infos.any { it.state == WorkInfo.State.CANCELLED }) {
            return EstadoProvisionalVoz.Error(MENSAJE_CANCELADA)
        }
        if (infos.any { it.state == WorkInfo.State.SUCCEEDED }) {
            return EstadoProvisionalVoz.Error(MENSAJE_SIN_VERIFICAR)
        }
        return EstadoProvisionalVoz.Comprobando
    }

    private fun mensajeDe(info: WorkInfo): String =
        info.outputData.getString(VozWorker.KEY_ERROR)?.takeIf { it.isNotBlank() }
            ?: VozWorker.MENSAJE_ERROR_GENERICO
}
