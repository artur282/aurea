package com.artur282.audilibros.data

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.PrimaryKey

/**
 * Punto de reanudación de un libro: una fila por libro (ARQUITECTURA.md §10).
 *
 * `chapterIndex`/`sentenceIndex` son la frase exacta por la que seguir y
 * `positionMs` su milisegundo dentro del capítulo. Es la verdad que lee el
 * reproductor para «Reanudar» y el carrusel «Continuar escuchando»; el
 * `updatedAt` ordena ese carrusel.
 *
 * @property completed `true` cuando el libro se terminó de escuchar.
 */
@Entity(
    tableName = "progress",
    foreignKeys = [
        ForeignKey(
            entity = BookEntity::class,
            parentColumns = ["id"],
            childColumns = ["bookId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
)
data class ProgressEntity(
    @PrimaryKey val bookId: String,
    val chapterIndex: Int,
    val sentenceIndex: Int,
    val positionMs: Long,
    val updatedAt: Long,
    val completed: Boolean = false,
)
