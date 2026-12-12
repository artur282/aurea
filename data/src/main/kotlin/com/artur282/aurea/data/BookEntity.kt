package com.artur282.aurea.data

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * Ciclo de vida del libro en la biblioteca.
 *
 * El estado y las rutas de **conversión** no viven aquí: cada capítulo tiene su
 * fila en `conversion_jobs` (fase 3) y de ahí salen los badges
 * (`CONVERTING`/`READY` derivados). Este enum sólo distingue lo que el libro es
 * antes de convertirse.
 */
enum class BookStatus {
    /** Importado con metadatos; sus capítulos están o estarán encolados. */
    IMPORTED,

    /** PDF sin capa de texto: se avisa y no se encola (ARQUITECTURA.md §4). */
    NEEDS_OCR,

    /** Todo el libro tiene audio publicado. */
    READY,
}

/** Formato del fichero de origen copiado a `filesDir/sources`. */
enum class BookFormat {
    EPUB,
    PDF,

    /** Bundle ya convertido por Aurea Studio (audio + sidecars). */
    AUREA_STUDIO,
}

/**
 * Un libro de la biblioteca (ARQUITECTURA.md §10).
 *
 * `id` es el SHA-256 del contenido original (`BookId.of`), de modo que volver a
 * importar el mismo fichero reutiliza la fila. `sourcePath` apunta a la copia
 * en almacenamiento propio: el libro no depende del permiso SAF ni de la SD.
 *
 * `voiceId` es una FK a `voices` con `ON DELETE SET NULL`: borrar una voz
 * desasigna el libro en vez de borrarlo. Los índices de `status`, `author`,
 * `series` y `addedAt` cubren los filtros y órdenes de la biblioteca.
 */
@Entity(
    tableName = "books",
    foreignKeys = [
        ForeignKey(
            entity = VoiceEntity::class,
            parentColumns = ["id"],
            childColumns = ["voiceId"],
            onDelete = ForeignKey.SET_NULL,
        ),
    ],
    indices = [
        Index("status"),
        Index("author"),
        Index("series"),
        Index("addedAt"),
        Index("voiceId"),
    ],
)
data class BookEntity(
    @PrimaryKey val id: String,
    val title: String,
    val author: String? = null,
    val series: String? = null,
    val seriesIndex: Int? = null,
    val language: String? = null,
    val format: BookFormat? = null,
    val sourcePath: String,
    val coverPath: String? = null,
    val status: BookStatus = BookStatus.IMPORTED,
    val favorite: Boolean = false,
    val pinned: Boolean = false,
    val voiceId: String? = null,
    val addedAt: Long,
    val lastOpenedAt: Long? = null,
)
