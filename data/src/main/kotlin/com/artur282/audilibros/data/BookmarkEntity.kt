package com.artur282.audilibros.data

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * Un marcador de un libro (ARQUITECTURA.md §10).
 *
 * Guarda la frase y el tiempo para volver exactamente al punto marcado; [note]
 * es opcional porque un marcador sin nota también es útil. `id` lo autogenera
 * SQLite y `createdAt` lo sella el repositorio.
 */
@Entity(
    tableName = "bookmarks",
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
data class BookmarkEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val bookId: String,
    val chapterIndex: Int,
    val sentenceIndex: Int,
    val positionMs: Long,
    val note: String? = null,
    val createdAt: Long,
)
