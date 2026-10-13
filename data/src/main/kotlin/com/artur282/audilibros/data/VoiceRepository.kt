package com.artur282.audilibros.data

import kotlinx.coroutines.flow.Flow

/**
 * Fachada del catálogo de voces. La fila es un índice de disco: quien importa
 * o borra una voz es la pantalla (fase 4, T6), que reconcilia `filesDir/voices`
 * con esta tabla.
 */
class VoiceRepository(private val dao: VoiceDao) {

    fun observeAll(): Flow<List<VoiceEntity>> = dao.observeAll()

    suspend fun find(id: String): VoiceEntity? = dao.find(id)

    suspend fun upsert(voice: VoiceEntity) = dao.upsert(voice)

    suspend fun delete(id: String): Int = dao.delete(id)
}
