package com.artur282.audilibros.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

/**
 * Fila del ranking de escucha: milisegundos acumulados de un libro. El título
 * llega del JOIN con `books` para que la pantalla no tenga que cruzar nada.
 */
data class BookListeningRow(
    val bookId: String,
    val title: String,
    val totalMs: Long,
)

/** Fila de la serie diaria: `day` es `YYYY-MM-DD` en hora local del dispositivo. */
data class DailyListeningRow(
    val day: String,
    val totalMs: Long,
)

/**
 * Acceso a las sesiones de escucha (ARQUITECTURA.md §10). El repositorio abre
 * la sesión al empezar y la cierra al terminar sellando `endedAt`.
 *
 * Las estadísticas de la fase 6 son consultas agregadas sobre estas filas: sólo
 * cuentan las sesiones **cerradas** (`endedAt IS NOT NULL`), para no sumar una
 * sesión en curso que todavía no tiene total.
 *
 * La serie diaria usa la zona horaria local del dispositivo en el momento de
 * la consulta (la misma que reporta `ZoneId.systemDefault()` en Kotlin), no
 * UTC: SQLite convierte con `date(startedAt / 1000, 'unixepoch', 'localtime')`,
 * que aplica las reglas de la zona para el instante de cada fila (incluido el
 * horario de verano). El día es el de `startedAt`: una sesión que cruza la
 * medianoche cuenta entera en el día en que empezó, y [observePerDay] filtra
 * por `startedAt >= :sinceMs`.
 */
@Dao
interface ListeningSessionDao {

    @Query("SELECT * FROM listening_sessions WHERE bookId = :bookId ORDER BY startedAt DESC")
    fun observeForBook(bookId: String): Flow<List<ListeningSessionEntity>>

    /** Tiempo total escuchado en todas las sesiones cerradas. */
    @Query(
        "SELECT COALESCE(SUM(listenedMs), 0) FROM listening_sessions WHERE endedAt IS NOT NULL",
    )
    fun observeTotalMs(): Flow<Long>

    /** Historial completo, lo más reciente primero; sólo sesiones cerradas. */
    @Query(
        "SELECT * FROM listening_sessions WHERE endedAt IS NOT NULL ORDER BY startedAt DESC",
    )
    fun observeHistory(): Flow<List<ListeningSessionEntity>>

    /** Milisegundos por libro, de mayor a menor, con el título de `books`. */
    @Query(
        """
        SELECT s.bookId AS bookId, b.title AS title, SUM(s.listenedMs) AS totalMs
        FROM listening_sessions s
        JOIN books b ON b.id = s.bookId
        WHERE s.endedAt IS NOT NULL
        GROUP BY s.bookId
        ORDER BY totalMs DESC, b.title ASC
        """,
    )
    fun observePerBook(): Flow<List<BookListeningRow>>

    /** Serie diaria en hora local desde [sinceMs]; sólo sesiones cerradas. */
    @Query(
        """
        SELECT date(startedAt / 1000, 'unixepoch', 'localtime') AS day,
               SUM(listenedMs) AS totalMs
        FROM listening_sessions
        WHERE endedAt IS NOT NULL AND startedAt >= :sinceMs
        GROUP BY day
        ORDER BY day
        """,
    )
    fun observePerDay(sinceMs: Long): Flow<List<DailyListeningRow>>

    @Insert
    suspend fun insert(session: ListeningSessionEntity): Long

    @Query(
        "UPDATE listening_sessions SET endedAt = :endedAt, listenedMs = :listenedMs WHERE id = :id",
    )
    suspend fun finish(id: Long, endedAt: Long, listenedMs: Long): Int
}
