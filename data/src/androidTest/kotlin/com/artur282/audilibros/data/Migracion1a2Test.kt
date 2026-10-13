package com.artur282.audilibros.data

import android.database.Cursor
import android.database.sqlite.SQLiteConstraintException
import androidx.room.testing.MigrationTestHelper
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Migración v1→v2 con datos reales de la fase 3: la cola que ya existía sigue
 * ahí después de recrear `conversion_jobs` para darle su FK a `books`, y cada
 * trabajo tiene su libro padre (sembrado por la propia migración) para que la
 * FK sea íntegra y el `CASCADE` funcione.
 *
 * `MigrationTestHelper` abre la v1 con el esquema exportado en
 * `data/schemas/` y valida la v2 contra el esquema generado por Room.
 */
@RunWith(AndroidJUnit4::class)
class Migracion1a2Test {

    @get:Rule
    val helper = MigrationTestHelper(
        InstrumentationRegistry.getInstrumentation(),
        AudilibrosDatabase::class.java,
    )

    @Test
    fun laColaDeLaFase3SigueAhiConSuLibroPadreYLaFkEsIntegra() {
        helper.createDatabase(COLA_DB, 1).use { v1 ->
            v1.execSQL(
                """
                INSERT INTO conversion_jobs
                    (bookId, chapterIndex, state, progress, error, attempts,
                     audioPath, sidecarPath, updatedAt)
                VALUES ('libro-a', 0, 'DONE', 100, NULL, 1,
                        '/audio/libro-a/0.ogg', '/audio/libro-a/0.json', 30)
                """.trimIndent(),
            )
            v1.execSQL(
                """
                INSERT INTO conversion_jobs
                    (bookId, chapterIndex, state, progress, error, attempts,
                     audioPath, sidecarPath, updatedAt)
                VALUES ('libro-a', 1, 'RUNNING', 37, NULL, 2, NULL, NULL, 40)
                """.trimIndent(),
            )
            v1.execSQL(
                """
                INSERT INTO conversion_jobs
                    (bookId, chapterIndex, state, progress, error, attempts,
                     audioPath, sidecarPath, updatedAt)
                VALUES ('libro-b', 0, 'FAILED', 0, 'sin voz', 3, NULL, NULL, 50)
                """.trimIndent(),
            )
        }

        val v2 = helper.runMigrationsAndValidate(COLA_DB, 2, true, MIGRATION_1_2)

        val jobs = v2.readJobs()
        assertEquals(3, jobs.size)
        assertEquals(
            JobRow("libro-a", 0, "DONE", 100, "/audio/libro-a/0.ogg", "/audio/libro-a/0.json"),
            jobs[0],
        )
        assertEquals(JobRow("libro-a", 1, "RUNNING", 37, null, null), jobs[1])
        assertEquals(JobRow("libro-b", 0, "FAILED", 0, null, null), jobs[2])
        assertEquals("sin voz", v2.readJobError("libro-b", 0))

        val books = v2.readBookIds()
        assertEquals(listOf("libro-a", "libro-b"), books)
        assertEquals("libro-a", v2.readBookTitle("libro-a"))

        assertEquals(listOf("books"), v2.readConversionJobForeignTables())
        assertFalse("La FK no puede quedar colgando: $jobs", v2.hasForeignKeyViolations())
        v2.close()
    }

    @Test
    fun laFkDeConversionJobsRechazaUnTrabajoSinLibroYAdmiteSuLibro() {
        helper.createDatabase(FK_DB, 1).close()

        val v2 = helper.runMigrationsAndValidate(FK_DB, 2, true, MIGRATION_1_2)
        v2.execSQL("PRAGMA foreign_keys = ON")

        assertThrows(SQLiteConstraintException::class.java) {
            v2.execSQL(
                """
                INSERT INTO conversion_jobs
                    (bookId, chapterIndex, state, progress, error, attempts,
                     audioPath, sidecarPath, updatedAt)
                VALUES ('sin-libro', 0, 'PENDING', 0, NULL, 0, NULL, NULL, 1)
                """.trimIndent(),
            )
        }

        v2.execSQL(
            """
            INSERT INTO books
                (id, title, sourcePath, status, favorite, pinned, addedAt)
            VALUES ('libro-a', 'Alfa', '', 'IMPORTED', 0, 0, 0)
            """.trimIndent(),
        )
        v2.execSQL(
            """
            INSERT INTO conversion_jobs
                (bookId, chapterIndex, state, progress, error, attempts,
                 audioPath, sidecarPath, updatedAt)
            VALUES ('libro-a', 0, 'PENDING', 0, NULL, 0, NULL, NULL, 1)
            """.trimIndent(),
        )

        assertNotNull(v2.readJobs().singleOrNull())
        v2.close()
    }

    private fun SupportSQLiteDatabase.readJobs(): List<JobRow> =
        query(
            """
            SELECT bookId, chapterIndex, state, progress, audioPath, sidecarPath
            FROM conversion_jobs ORDER BY bookId ASC, chapterIndex ASC
            """.trimIndent(),
        ).use { cursor ->
            buildList {
                while (cursor.moveToNext()) {
                    add(
                        JobRow(
                            bookId = cursor.getString(0),
                            chapterIndex = cursor.getInt(1),
                            state = cursor.getString(2),
                            progress = cursor.getInt(3),
                            audioPath = cursor.stringOrNull(4),
                            sidecarPath = cursor.stringOrNull(5),
                        ),
                    )
                }
            }
        }

    private fun SupportSQLiteDatabase.readJobError(bookId: String, chapterIndex: Int): String? =
        query(
            "SELECT error FROM conversion_jobs WHERE bookId = '$bookId' AND chapterIndex = $chapterIndex",
        ).use { cursor ->
            cursor.moveToFirst()
            cursor.stringOrNull(0)
        }

    private fun SupportSQLiteDatabase.readBookIds(): List<String> =
        query("SELECT id FROM books ORDER BY id ASC").use { cursor ->
            buildList {
                while (cursor.moveToNext()) add(cursor.getString(0))
            }
        }

    private fun SupportSQLiteDatabase.readBookTitle(bookId: String): String? =
        query("SELECT title FROM books WHERE id = '$bookId'").use { cursor ->
            cursor.moveToFirst()
            cursor.stringOrNull(0)
        }

    private fun SupportSQLiteDatabase.readConversionJobForeignTables(): List<String> =
        query("PRAGMA foreign_key_list(`conversion_jobs`)").use { cursor ->
            buildList {
                while (cursor.moveToNext()) add(cursor.getString(2))
            }
        }

    private fun SupportSQLiteDatabase.hasForeignKeyViolations(): Boolean =
        query("PRAGMA foreign_key_check").use { cursor -> cursor.moveToFirst() }

    private fun Cursor.stringOrNull(column: Int): String? =
        if (isNull(column)) null else getString(column)

    private data class JobRow(
        val bookId: String,
        val chapterIndex: Int,
        val state: String,
        val progress: Int,
        val audioPath: String?,
        val sidecarPath: String?,
    )

    private companion object {
        const val COLA_DB = "migracion-cola.db"
        const val FK_DB = "migracion-fk.db"
    }
}
