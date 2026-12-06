package com.artur282.aurea.voz.descarga

import android.content.Context
import android.util.Log
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.Data
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequest
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import com.artur282.aurea.red.DescargadorHttpUrlConnection
import com.artur282.aurea.voz.VoiceResolver
import com.artur282.aurea.voz.catalogo.FuenteDeVoz
import com.artur282.aurea.voz.catalogo.OrigenDeVoz
import com.artur282.aurea.voz.catalogo.VocesRemotas
import com.artur282.aurea.voz.catalogo.VozRemota
import java.io.File
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Descarga e instala la voz pedida en la entrada del trabajo, en segundo plano
 * y con [NetworkType.CONNECTED].
 *
 * Es la versión WorkManager de la provisión automática: el trabajo se persiste
 * en la base de WorkManager, así que sobrevive a la muerte del proceso; al
 * reejecutarse reanuda el `.part` de [DescargadorDeVocesHttp] (SHA-256 y
 * instalación atómica incluidos) y publica el progreso con `setProgress`.
 *
 * **Resultado:** `success` sólo si [VoiceResolver] encuentra la voz instalada;
 * si la descarga termina sin un paquete verificable devuelve `failure` con el
 * motivo en [KEY_ERROR]. Los errores de red o checksum también viajan ahí, para
 * que la UI muestre el mensaje y ofrezca reintentar. Cancelar propaga la
 * [CancellationException] y deja el staging limpio.
 *
 * **Sin duplicados:** [request] se encola con nombre único y
 * [androidx.work.ExistingWorkPolicy.KEEP], así que dos arranques de la app (o
 * un reintento mientras corre) no lanzan dos descargas. La entrada lleva la voz
 * y su fuente completas para que un trabajo encolado antes de actualizar el
 * catálogo siga siendo válido.
 *
 * **Una descarga a la vez:** comparte el mutex de proceso de
 * [DescargadorDeVocesHttp] con el flujo manual de `VocesViewModel`; el trabajo
 * automático y el manual nunca pisan el mismo `.part`.
 */
class VozWorker(
    appContext: Context,
    params: WorkerParameters,
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val vozId = inputData.getString(KEY_VOICE_ID)
            ?: return fallo("Falta $KEY_VOICE_ID en los datos del trabajo.")
        val voz = VocesRemotas.porId(vozId)
            ?: return fallo("La voz «$vozId» ya no está en el catálogo.")
        val fuente = fuenteDelTrabajo() ?: voz.fuentes.firstOrNull()
            ?: return fallo("No hay una fuente de descarga para «$vozId».")
        if (estaInstalada(voz.id)) {
            Log.i(TAG, "La voz $vozId ya está instalada: no se descarga")
            return Result.success()
        }
        return try {
            withContext(Dispatchers.IO) {
                var ultimaClave: Triple<FaseDeDescarga, Int, Int>? = null
                descargador().descargar(voz, fuente) { progreso ->
                    val porcentaje = if (progreso.totalBytes > 0L) {
                        ((progreso.bytes * 100) / progreso.totalBytes).toInt().coerceIn(0, 100)
                    } else {
                        -1
                    }
                    // Throttle por fase/porcentaje/archivo: el callback llega
                    // cada 64 KiB y escribir WorkManager en cada uno castiga
                    // SQLite sin aportar precisión visible.
                    val clave = Triple(progreso.fase, porcentaje, progreso.archivosHechos)
                    if (clave != ultimaClave) {
                        ultimaClave = clave
                        setProgressAsync(ProgresoDeTrabajoDeVoz.datosDe(progreso))
                    }
                }
            }
            if (estaInstalada(voz.id)) {
                Result.success()
            } else {
                fallo("La voz se descargó pero no se pudo verificar.")
            }
        } catch (cancelada: CancellationException) {
            throw cancelada
        } catch (error: Exception) {
            Log.w(TAG, "Falló la descarga de la voz $vozId", error)
            fallo(error.message?.takeIf { it.isNotBlank() } ?: MENSAJE_ERROR_GENERICO)
        }
    }

    private fun descargador(): DescargadorDeVoces = DescargadorDeVocesHttp(
        red = DescargadorHttpUrlConnection(),
        voicesRoot = File(applicationContext.filesDir, VoiceResolver.VOICES_DIR),
    )

    private fun estaInstalada(vozId: String): Boolean =
        VoiceResolver.findInstalled(VoiceResolver.roots(applicationContext), vozId) != null

    /**
     * Fuente persistida en la entrada. Si falta o está corrupta se cae a la
     * primera del catálogo: un trabajo antiguo sigue siendo utilizable.
     */
    private fun fuenteDelTrabajo(): FuenteDeVoz? {
        val origen = inputData.getString(KEY_SOURCE_ORIGIN)
            ?.let { nombre -> OrigenDeVoz.entries.firstOrNull { it.name == nombre } }
            ?: return null
        val url = inputData.getString(KEY_SOURCE_URL)?.takeIf { it.isNotBlank() } ?: return null
        return FuenteDeVoz(
            origen = origen,
            url = url,
            sha256 = inputData.getString(KEY_SOURCE_SHA256)?.takeIf { it.isNotBlank() },
            sizeBytes = inputData.getLong(KEY_SOURCE_SIZE, 0L),
        )
    }

    private fun fallo(mensaje: String): Result {
        Log.e(TAG, mensaje)
        return Result.failure(workDataOf(KEY_ERROR to mensaje))
    }

    companion object {

        /** Id de la voz a instalar (`paquete:sid`). */
        const val KEY_VOICE_ID = "voiceId"

        /** [OrigenDeVoz.name] de la fuente. */
        const val KEY_SOURCE_ORIGIN = "sourceOrigin"

        /** URL de descarga de la fuente. */
        const val KEY_SOURCE_URL = "sourceUrl"

        /** SHA-256 esperado del asset; ausente si la fuente no lo publica. */
        const val KEY_SOURCE_SHA256 = "sourceSha256"

        /** Tamaño publicado del asset, para el progreso y el chequeo de espacio. */
        const val KEY_SOURCE_SIZE = "sourceSizeBytes"

        /** Motivo legible en la salida de un trabajo fallido. */
        const val KEY_ERROR = "error"

        /** Etiqueta de los trabajos de voz. */
        const val TAG = "descarga-voz"

        /** Nombre único de la descarga automática: nunca se duplica. */
        const val UNIQUE_NAME = "descarga-voz-automatica"

        /** Mensaje por defecto si la excepción no trae uno propio. */
        const val MENSAJE_ERROR_GENERICO =
            "No se pudo descargar la voz. Revisá la conexión."

        /**
         * Petición de descarga de [voz] desde [fuente] con red obligatoria.
         * La voz y la fuente van en la entrada para que el trabajo persista
         * aunque el catálogo cambie entre versiones.
         */
        fun request(voz: VozRemota, fuente: FuenteDeVoz): OneTimeWorkRequest {
            val datos = Data.Builder()
                .putString(KEY_VOICE_ID, voz.id)
                .putString(KEY_SOURCE_ORIGIN, fuente.origen.name)
                .putString(KEY_SOURCE_URL, fuente.url)
                .putLong(KEY_SOURCE_SIZE, fuente.sizeBytes)
            if (fuente.sha256 != null) datos.putString(KEY_SOURCE_SHA256, fuente.sha256)
            return OneTimeWorkRequestBuilder<VozWorker>()
                .setConstraints(
                    Constraints.Builder()
                        .setRequiredNetworkType(NetworkType.CONNECTED)
                        .build(),
                )
                .setInputData(datos.build())
                .addTag(TAG)
                .build()
        }
    }
}
