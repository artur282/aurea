package com.artur282.audilibros.data

import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

/**
 * Migración v1→v2 (fase 4): crea el esquema de biblioteca y añade a
 * `conversion_jobs` su FK a `books`.
 *
 * SQLite no permite añadir una FK con `ALTER TABLE` (la tabla se reescribe
 * entera), así que `conversion_jobs` se recrea: crear la tabla nueva, copiar
 * las filas con `INSERT…SELECT`, borrar la vieja y renombrar. Además se
 * siembran libros marcador por cada `bookId` que ya tuviera la cola de la fase
 * 3: sin esa fila padre la FK quedaría colgando y el `CASCADE` no podría
 * limpiar nada. El marcador usa el `bookId` como título (`addedAt = 0`,
 * `sourcePath = ''`); editando los metadatos (o reimportando con
 * sobrescritura) el libro recupera su identidad real.
 *
 * Las sentencias van en el orden en que Room valida el esquema final: primero
 * las tablas nuevas, después la copia/renombrado de `conversion_jobs`.
 */
val MIGRATION_1_2: Migration = object : Migration(1, 2) {

    override fun migrate(db: SupportSQLiteDatabase) {
        CREATE_TABLES.forEach(db::execSQL)
        // La FK no admite trabajos huérfanos: primero el libro padre de cada
        // bookId que ya tuviera la cola, después se recrea la propia cola.
        db.execSQL(SEED_PLACEHOLDER_BOOKS)
        RECREATE_CONVERSION_JOBS.forEach(db::execSQL)
    }

    private val CREATE_TABLES = listOf(
        """
        CREATE TABLE IF NOT EXISTS `books` (
            `id` TEXT NOT NULL, `title` TEXT NOT NULL, `author` TEXT, `series` TEXT,
            `seriesIndex` INTEGER, `language` TEXT, `format` TEXT, `sourcePath` TEXT NOT NULL,
            `coverPath` TEXT, `status` TEXT NOT NULL, `favorite` INTEGER NOT NULL,
            `pinned` INTEGER NOT NULL, `voiceId` TEXT, `addedAt` INTEGER NOT NULL,
            `lastOpenedAt` INTEGER, PRIMARY KEY(`id`),
            FOREIGN KEY(`voiceId`) REFERENCES `voices`(`id`)
                ON UPDATE NO ACTION ON DELETE SET NULL
        )
        """.trimIndent(),
        "CREATE INDEX IF NOT EXISTS `index_books_status` ON `books` (`status`)",
        "CREATE INDEX IF NOT EXISTS `index_books_author` ON `books` (`author`)",
        "CREATE INDEX IF NOT EXISTS `index_books_series` ON `books` (`series`)",
        "CREATE INDEX IF NOT EXISTS `index_books_addedAt` ON `books` (`addedAt`)",
        "CREATE INDEX IF NOT EXISTS `index_books_voiceId` ON `books` (`voiceId`)",
        """
        CREATE TABLE IF NOT EXISTS `chapters` (
            `bookId` TEXT NOT NULL, `index` INTEGER NOT NULL, `title` TEXT,
            `charCount` INTEGER NOT NULL, `durationMs` INTEGER,
            PRIMARY KEY(`bookId`, `index`),
            FOREIGN KEY(`bookId`) REFERENCES `books`(`id`)
                ON UPDATE NO ACTION ON DELETE CASCADE
        )
        """.trimIndent(),
        """
        CREATE TABLE IF NOT EXISTS `progress` (
            `bookId` TEXT NOT NULL, `chapterIndex` INTEGER NOT NULL,
            `sentenceIndex` INTEGER NOT NULL, `positionMs` INTEGER NOT NULL,
            `updatedAt` INTEGER NOT NULL, `completed` INTEGER NOT NULL,
            PRIMARY KEY(`bookId`),
            FOREIGN KEY(`bookId`) REFERENCES `books`(`id`)
                ON UPDATE NO ACTION ON DELETE CASCADE
        )
        """.trimIndent(),
        """
        CREATE TABLE IF NOT EXISTS `bookmarks` (
            `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `bookId` TEXT NOT NULL,
            `chapterIndex` INTEGER NOT NULL, `sentenceIndex` INTEGER NOT NULL,
            `positionMs` INTEGER NOT NULL, `note` TEXT, `createdAt` INTEGER NOT NULL,
            FOREIGN KEY(`bookId`) REFERENCES `books`(`id`)
                ON UPDATE NO ACTION ON DELETE CASCADE
        )
        """.trimIndent(),
        "CREATE INDEX IF NOT EXISTS `index_bookmarks_bookId` ON `bookmarks` (`bookId`)",
        """
        CREATE TABLE IF NOT EXISTS `collections` (
            `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `name` TEXT NOT NULL,
            `createdAt` INTEGER NOT NULL
        )
        """.trimIndent(),
        """
        CREATE TABLE IF NOT EXISTS `book_collections` (
            `bookId` TEXT NOT NULL, `collectionId` INTEGER NOT NULL,
            PRIMARY KEY(`bookId`, `collectionId`),
            FOREIGN KEY(`bookId`) REFERENCES `books`(`id`)
                ON UPDATE NO ACTION ON DELETE CASCADE,
            FOREIGN KEY(`collectionId`) REFERENCES `collections`(`id`)
                ON UPDATE NO ACTION ON DELETE CASCADE
        )
        """.trimIndent(),
        "CREATE INDEX IF NOT EXISTS `index_book_collections_collectionId` " +
            "ON `book_collections` (`collectionId`)",
        """
        CREATE TABLE IF NOT EXISTS `tags` (
            `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `name` TEXT NOT NULL
        )
        """.trimIndent(),
        """
        CREATE TABLE IF NOT EXISTS `book_tags` (
            `bookId` TEXT NOT NULL, `tagId` INTEGER NOT NULL,
            PRIMARY KEY(`bookId`, `tagId`),
            FOREIGN KEY(`bookId`) REFERENCES `books`(`id`)
                ON UPDATE NO ACTION ON DELETE CASCADE,
            FOREIGN KEY(`tagId`) REFERENCES `tags`(`id`)
                ON UPDATE NO ACTION ON DELETE CASCADE
        )
        """.trimIndent(),
        "CREATE INDEX IF NOT EXISTS `index_book_tags_tagId` ON `book_tags` (`tagId`)",
        """
        CREATE TABLE IF NOT EXISTS `voices` (
            `id` TEXT NOT NULL, `name` TEXT NOT NULL, `language` TEXT,
            `sizeBytes` INTEGER NOT NULL, `speakerId` INTEGER, `installedAt` INTEGER NOT NULL,
            PRIMARY KEY(`id`)
        )
        """.trimIndent(),
        """
        CREATE TABLE IF NOT EXISTS `listening_sessions` (
            `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `bookId` TEXT NOT NULL,
            `startedAt` INTEGER NOT NULL, `endedAt` INTEGER, `listenedMs` INTEGER NOT NULL,
            FOREIGN KEY(`bookId`) REFERENCES `books`(`id`)
                ON UPDATE NO ACTION ON DELETE CASCADE
        )
        """.trimIndent(),
        "CREATE INDEX IF NOT EXISTS `index_listening_sessions_bookId` " +
            "ON `listening_sessions` (`bookId`)",
    )

    private val SEED_PLACEHOLDER_BOOKS = """
        INSERT OR IGNORE INTO `books` (
            `id`, `title`, `author`, `series`, `seriesIndex`, `language`, `format`,
            `sourcePath`, `coverPath`, `status`, `favorite`, `pinned`, `voiceId`,
            `addedAt`, `lastOpenedAt`
        )
        SELECT DISTINCT `bookId`, `bookId`, NULL, NULL, NULL, NULL, NULL,
            '', NULL, 'IMPORTED', 0, 0, NULL, 0, NULL
        FROM `conversion_jobs`
    """.trimIndent()

    private val RECREATE_CONVERSION_JOBS = listOf(
        """
        CREATE TABLE IF NOT EXISTS `conversion_jobs_new` (
            `bookId` TEXT NOT NULL, `chapterIndex` INTEGER NOT NULL, `state` TEXT NOT NULL,
            `progress` INTEGER NOT NULL, `error` TEXT, `attempts` INTEGER NOT NULL,
            `audioPath` TEXT, `sidecarPath` TEXT, `updatedAt` INTEGER NOT NULL,
            PRIMARY KEY(`bookId`, `chapterIndex`),
            FOREIGN KEY(`bookId`) REFERENCES `books`(`id`)
                ON UPDATE NO ACTION ON DELETE CASCADE
        )
        """.trimIndent(),
        """
        INSERT INTO `conversion_jobs_new` (
            `bookId`, `chapterIndex`, `state`, `progress`, `error`, `attempts`,
            `audioPath`, `sidecarPath`, `updatedAt`
        )
        SELECT `bookId`, `chapterIndex`, `state`, `progress`, `error`, `attempts`,
            `audioPath`, `sidecarPath`, `updatedAt`
        FROM `conversion_jobs`
        """.trimIndent(),
        "DROP TABLE `conversion_jobs`",
        "ALTER TABLE `conversion_jobs_new` RENAME TO `conversion_jobs`",
    )
}
