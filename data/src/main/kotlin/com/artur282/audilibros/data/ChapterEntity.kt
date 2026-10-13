package com.artur282.audilibros.data

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.PrimaryKey

/**
 * Un capítulo de un libro (ARQUITECTURA.md §10).
 *
 * La clave es `(bookId, index)` y el orden de lectura es `index`. Aquí sólo
 * vive lo estable del capítulo; el estado de conversión, las rutas de audio y
 * el sidecar siguen **sólo** en `ConversionJobEntity` para que no haya dos
 * verdades que puedan divergir.
 *
 * @property charCount caracteres del texto del capítulo, `0` hasta que el
 *   importador lo conozca.
 * @property durationMs duración del audio publicado, `null` mientras no exista.
 */
@Entity(
    tableName = "chapters",
    primaryKeys = ["bookId", "index"],
    foreignKeys = [
        ForeignKey(
            entity = BookEntity::class,
            parentColumns = ["id"],
            childColumns = ["bookId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
)
data class ChapterEntity(
    val bookId: String,
    val index: Int,
    val title: String? = null,
    val charCount: Int = 0,
    val durationMs: Long? = null,
)
