package com.artur282.audilibros.data

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

/**
 * Acceso al catálogo de voces instaladas (ARQUITECTURA.md §10). La fila es un
 * índice de `filesDir/voices`: la pantalla de voces reconcilia disco y tabla
 * (fase 4, T6).
 */
@Dao
interface VoiceDao {

    @Query("SELECT * FROM voices ORDER BY name COLLATE NOCASE ASC")
    fun observeAll(): Flow<List<VoiceEntity>>

    @Query("SELECT * FROM voices WHERE id = :id")
    suspend fun find(id: String): VoiceEntity?

    @Upsert
    suspend fun upsert(voice: VoiceEntity)

    @Query("DELETE FROM voices WHERE id = :id")
    suspend fun delete(id: String): Int
}
