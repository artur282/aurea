package com.artur282.audilibros.data

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * Una sesión de escucha (ARQUITECTURA.md §10): libro, inicio, fin y
 * milisegundos escuchados. El historial y las estadísticas (fase 6) son
 * consultas sobre estas filas.
 *
 * @property endedAt `null` mientras la sesión sigue abierta.
 */
@Entity(
    tableName = "listening_sessions",
    foreignKeys = [
        ForeignKey(
            entity = BookEntity::class,
            parentColumns = ["id"],
            childColumns = ["bookId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [Index("bookId")],
)
data class ListeningSessionEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val bookId: String,
    val startedAt: Long,
    val endedAt: Long? = null,
    val listenedMs: Long = 0,
)
