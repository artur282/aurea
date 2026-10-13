package com.artur282.audilibros.data

import androidx.room.Entity
import androidx.room.PrimaryKey

/**
 * Una voz instalada en `filesDir/voices` (ARQUITECTURA.md §10).
 *
 * La fila es un índice de disco, no su dueña: la verdad es la carpeta, y la
 * pantalla de voces reconcilia ambas (fase 4, T6). `id` es el nombre del
 * directorio de la voz y `speakerId` sólo se usa en modelos multi-hablante.
 */
@Entity(tableName = "voices")
data class VoiceEntity(
    @PrimaryKey val id: String,
    val name: String,
    val language: String? = null,
    val sizeBytes: Long = 0,
    val speakerId: Int? = null,
    val installedAt: Long,
)
