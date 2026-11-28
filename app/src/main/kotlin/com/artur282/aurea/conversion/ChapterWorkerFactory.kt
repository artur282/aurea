package com.artur282.aurea.conversion

import android.content.Context
import androidx.work.ListenableWorker
import androidx.work.WorkerFactory
import androidx.work.WorkerParameters

/**
 * Factoría que construye [ChapterWorker] con sus dependencias; el resto de
 * Workers caen en la factoría por defecto de WorkManager.
 *
 * Se registra en `AureaApp.workManagerConfiguration`, la inicialización
 * bajo demanda que sustituye al arranque automático de WorkManager.
 */
class ChapterWorkerFactory(
    private val dependencies: ConversionDependencies,
) : WorkerFactory() {

    override fun createWorker(
        appContext: Context,
        workerClassName: String,
        workerParameters: WorkerParameters,
    ): ListenableWorker? =
        if (workerClassName == ChapterWorker::class.java.name) {
            ChapterWorker(appContext, workerParameters, dependencies)
        } else {
            null
        }
}
