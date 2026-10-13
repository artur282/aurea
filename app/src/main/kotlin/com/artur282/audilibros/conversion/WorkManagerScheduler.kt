package com.artur282.audilibros.conversion

import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequest
import androidx.work.WorkInfo
import androidx.work.WorkManager
import androidx.work.WorkQuery
import androidx.work.await
import kotlinx.coroutines.flow.Flow

/**
 * [WorkScheduler] real sobre WorkManager.
 *
 * `enqueueUniqueWork` con [ExistingWorkPolicy.KEEP] y un nombre distinto por
 * capítulo hacen imposible duplicar un capítulo ya encolado; `cancelAllWorkByTag`
 * cancela todos los capítulos de un libro; y `getWorkInfosFlow` es el
 * observador que usa la cola para encadenar el siguiente pendiente.
 */
class WorkManagerScheduler(private val workManager: WorkManager) : WorkScheduler {

    override suspend fun enqueueUnique(name: String, request: OneTimeWorkRequest) {
        workManager.enqueueUniqueWork(name, ExistingWorkPolicy.KEEP, request).await()
    }

    override suspend fun cancelAllByTag(tag: String) {
        workManager.cancelAllWorkByTag(tag).await()
    }

    override fun workInfosFlow(tags: List<String>): Flow<List<WorkInfo>> =
        workManager.getWorkInfosFlow(WorkQuery.Builder.fromTags(tags).build())
}
