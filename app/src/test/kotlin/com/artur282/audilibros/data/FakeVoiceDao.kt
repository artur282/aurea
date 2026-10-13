package com.artur282.audilibros.data

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow

/**
 * Doble en memoria de [VoiceDao]: el catálogo es una lista observable y el
 * `upsert` reemplaza por `id`, como el real.
 */
internal class FakeVoiceDao : VoiceDao {

    private val stored = MutableStateFlow<List<VoiceEntity>>(emptyList())

    val voices: List<VoiceEntity> get() = stored.value

    override fun observeAll(): Flow<List<VoiceEntity>> = stored

    override suspend fun find(id: String): VoiceEntity? = stored.value.firstOrNull { it.id == id }

    override suspend fun upsert(voice: VoiceEntity) {
        stored.value = stored.value.filterNot { it.id == voice.id } + voice
    }

    override suspend fun delete(id: String): Int {
        if (stored.value.none { it.id == id }) return 0
        stored.value = stored.value.filterNot { it.id == id }
        return 1
    }
}
