package com.artur282.audilibros.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

/**
 * Base de datos de la app (ARQUITECTURA.md §10).
 *
 * La v1 sólo tenía la cola de conversión; la v2 añade el árbol de biblioteca
 * (libros, capítulos, progreso, marcadores, colecciones/etiquetas, voces y
 * sesiones de escucha) y la FK de `conversion_jobs` a `books`. La migración es
 * manual y estándar en [MIGRATION_1_2]: actualizar **no puede** borrar la cola
 * de la fase 3. `exportSchema` sigue activo y los JSON quedan versionados en
 * `data/schemas/` como referencia y para los tests instrumentados de
 * migración.
 */
@Database(
    entities = [
        BookEntity::class,
        ChapterEntity::class,
        ConversionJobEntity::class,
        ProgressEntity::class,
        BookmarkEntity::class,
        CollectionEntity::class,
        BookCollectionCrossRef::class,
        TagEntity::class,
        BookTagCrossRef::class,
        VoiceEntity::class,
        ListeningSessionEntity::class,
    ],
    version = 2,
    exportSchema = true,
)
abstract class AudilibrosDatabase : RoomDatabase() {

    abstract fun bookDao(): BookDao

    abstract fun chapterDao(): ChapterDao

    abstract fun conversionJobDao(): ConversionJobDao

    abstract fun progressDao(): ProgressDao

    abstract fun bookmarkDao(): BookmarkDao

    abstract fun collectionDao(): CollectionDao

    abstract fun voiceDao(): VoiceDao

    abstract fun listeningSessionDao(): ListeningSessionDao

    companion object {
        const val NAME = "audilibros.db"

        fun create(context: Context): AudilibrosDatabase =
            Room.databaseBuilder(context, AudilibrosDatabase::class.java, NAME)
                .addMigrations(MIGRATION_1_2)
                .build()
    }
}
