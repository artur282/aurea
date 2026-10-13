package com.artur282.audilibros.conversion

import androidx.work.OneTimeWorkRequest
import androidx.work.WorkInfo
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow

/**
 * Doble de [WorkScheduler] que recuerda los trabajos encolados (con `KEEP`, sin
 * duplicar nombres) y los tags cancelados, y publica una cola siempre vacía.
 */
internal class RecordingScheduler : WorkScheduler {

    val enqueuedNames = mutableListOf<String>()
    val cancelledTags = mutableListOf<String>()

    override suspend fun enqueueUnique(name: String, request: OneTimeWorkRequest) {
        if (name !in enqueuedNames) enqueuedNames += name
    }

    override suspend fun cancelAllByTag(tag: String) {
        cancelledTags += tag
    }

    override fun workInfosFlow(tags: List<String>): Flow<List<WorkInfo>> =
        MutableStateFlow<List<WorkInfo>>(emptyList())
}
