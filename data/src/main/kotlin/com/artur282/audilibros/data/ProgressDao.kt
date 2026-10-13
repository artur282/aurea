package com.artur282.audilibros.data

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

/**
 * Acceso al punto de reanudación por libro (ARQUITECTURA.md §10). El
 * repositorio sella `updatedAt`; aquí sólo se lee y se escribe la fila.
 */
@Dao
interface ProgressDao {

    @Query("SELECT * FROM progress WHERE bookId = :bookId")
    fun observe(bookId: String): Flow<ProgressEntity?>

    @Query("SELECT * FROM progress WHERE bookId = :bookId")
    suspend fun find(bookId: String): ProgressEntity?

    /** Una fila por libro: guardar reemplaza el punto anterior. */
    @Upsert
    suspend fun upsert(progress: ProgressEntity)
}
