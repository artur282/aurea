package com.artur282.audilibros.conversion

import androidx.work.OneTimeWorkRequest
import androidx.work.WorkInfo
import kotlinx.coroutines.flow.Flow

/**
 * Operaciones de WorkManager que necesita [ConversionQueue], tras un seam fino
 * que permite testear la cola con un doble determinista y deja el
 * comportamiento real en [WorkManagerScheduler].
 */
interface WorkScheduler {

    /** Encola [request] como trabajo único [name] con política KEEP. */
    suspend fun enqueueUnique(name: String, request: OneTimeWorkRequest)

    /** Cancela todos los trabajos con la etiqueta [tag]. */
    suspend fun cancelAllByTag(tag: String)

    /** Observa los trabajos que llevan alguna de las [tags]. */
    fun workInfosFlow(tags: List<String>): Flow<List<WorkInfo>>
}
