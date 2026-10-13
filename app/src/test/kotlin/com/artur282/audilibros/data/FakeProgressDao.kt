package com.artur282.audilibros.data

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update

/**
 * Doble en memoria de [ProgressDao]: una fila por libro, guardar reemplaza la
 * anterior y `observe` republica el mapa de progreso.
 */
internal class FakeProgressDao : ProgressDao {

    private val stored = MutableStateFlow<Map<String, ProgressEntity>>(emptyMap())

    val progress: Map<String, ProgressEntity> get() = stored.value

    override fun observe(bookId: String): Flow<ProgressEntity?> = stored.map { it[bookId] }

    override suspend fun find(bookId: String): ProgressEntity? = stored.value[bookId]

    override suspend fun upsert(progress: ProgressEntity) {
        stored.update { it + (progress.bookId to progress) }
    }
}
