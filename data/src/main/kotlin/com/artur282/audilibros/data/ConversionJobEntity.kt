package com.artur282.audilibros.data

import androidx.room.Entity
import androidx.room.ForeignKey

/**
 * Un capítulo en la cola de conversión (ARQUITECTURA.md §7.2).
 *
 * La clave primaria es `(bookId, chapterIndex)`: un capítulo no puede tener dos
 * trabajos vivos a la vez. Reencolar un libro entero usa
 * `OnConflictStrategy.IGNORE`, así que los capítulos ya hechos no se pisan y el
 * Worker sólo convierte lo que sigue pendiente.
 *
 * `bookId` es una FK a `books` con `ON DELETE CASCADE`: borrar un libro borra
 * su audio pendiente y su cola, y no puede quedar un trabajo huérfano.
 *
 * @property progress porcentaje honesto 0..100 basado en frases completadas,
 *   no en una barra animada.
 * @property attempts intentos de conversión; [ConversionJobDao.markRunning] lo
 *   incrementa en cada arranque.
 * @property audioPath fichero final publicado (`.ogg`/`.m4a`), `null` si aún no
 *   terminó.
 * @property sidecarPath JSON de frases del capítulo, `null` si aún no terminó.
 * @property updatedAt milisegundos epoch de la última transición; ordena la
 *   cola de pendientes (el más antiguo primero).
 */
@Entity(
    tableName = "conversion_jobs",
    primaryKeys = ["bookId", "chapterIndex"],
    foreignKeys = [
        ForeignKey(
            entity = BookEntity::class,
            parentColumns = ["id"],
            childColumns = ["bookId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
)
data class ConversionJobEntity(
    val bookId: String,
    val chapterIndex: Int,
    val state: JobState = JobState.PENDING,
    val progress: Int = 0,
    val error: String? = null,
    val attempts: Int = 0,
    val audioPath: String? = null,
    val sidecarPath: String? = null,
    val updatedAt: Long,
)
