package com.artur282.aurea.actualizaciones

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.artur282.aurea.AureaApp
import java.io.IOException

/** Revisa GitHub y, si hay versión nueva, descarga el APK y notifica. */
class UpdateCheckWorker(
    appContext: Context,
    params: WorkerParameters,
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val app = applicationContext as? AureaApp ?: return Result.failure()
        val repo = app.actualizaciones
        return try {
            val release = repo.ultimaRelease() ?: return Result.success()
            if (!repo.hayActualizacion(release)) return Result.success()
            val apk = repo.descargar(release) { _, _ -> }
            UpdateNotifier.notificar(applicationContext, release, apk)
            Result.success()
        } catch (error: IOException) {
            Result.retry()
        } catch (error: Exception) {
            Result.failure()
        }
    }
}
