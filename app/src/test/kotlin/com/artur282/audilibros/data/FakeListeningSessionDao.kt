package com.artur282.audilibros.data

import java.time.Instant
import java.time.ZoneId
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update

/**
 * Doble en memoria de [ListeningSessionDao]: `insert` reparte ids y `finish`
 * sella la sesión abierta, como el UPDATE real; las sesiones ya cerradas no se
 * tocan dos veces.
 *
 * Los agregados de la fase 6 reproducen la semántica del SQL: sólo cuentan
 * sesiones cerradas, el ranking suma por libro ([titulos] simula el JOIN con
 * `books`) y la serie diaria agrupa por fecha local.
 */
internal class FakeListeningSessionDao : ListeningSessionDao {

    private val stored = MutableStateFlow<List<ListeningSessionEntity>>(emptyList())
    private var siguienteId = 1L

    /** Títulos que devuelve [observePerBook] en lugar del id sin JOIN. */
    var titulos: Map<String, String> = emptyMap()

    val sessions: List<ListeningSessionEntity> get() = stored.value

    override fun observeForBook(bookId: String): Flow<List<ListeningSessionEntity>> =
        stored.map { todas -> todas.filter { it.bookId == bookId }.sortedByDescending { it.startedAt } }

    override fun observeTotalMs(): Flow<Long> =
        stored.map { todas -> todas.filter { it.endedAt != null }.sumOf { it.listenedMs } }

    override fun observeHistory(): Flow<List<ListeningSessionEntity>> =
        stored.map { todas ->
            todas.filter { it.endedAt != null }.sortedByDescending { it.startedAt }
        }

    override fun observePerBook(): Flow<List<BookListeningRow>> =
        stored.map { todas ->
            todas.filter { it.endedAt != null }
                .groupBy { it.bookId }
                .map { (bookId, sesiones) ->
                    BookListeningRow(
                        bookId = bookId,
                        title = titulos[bookId] ?: bookId,
                        totalMs = sesiones.sumOf { it.listenedMs },
                    )
                }
                .sortedWith(
                    compareByDescending<BookListeningRow> { it.totalMs }.thenBy { it.title },
                )
        }

    override fun observePerDay(sinceMs: Long): Flow<List<DailyListeningRow>> =
        stored.map { todas ->
            todas.filter { it.endedAt != null && it.startedAt >= sinceMs }
                .groupBy { diaLocal(it.startedAt) }
                .map { (day, sesiones) -> DailyListeningRow(day = day, totalMs = sesiones.sumOf { it.listenedMs }) }
                .sortedBy { it.day }
        }

    override suspend fun insert(session: ListeningSessionEntity): Long {
        val id = siguienteId++
        stored.update { it + session.copy(id = id) }
        return id
    }

    override suspend fun finish(id: Long, endedAt: Long, listenedMs: Long): Int {
        var actualizadas = 0
        stored.update { todas ->
            todas.map { session ->
                if (session.id == id && session.endedAt == null) {
                    actualizadas++
                    session.copy(endedAt = endedAt, listenedMs = listenedMs)
                } else {
                    session
                }
            }
        }
        return actualizadas
    }

    private fun diaLocal(startedAt: Long): String =
        Instant.ofEpochMilli(startedAt).atZone(ZoneId.systemDefault()).toLocalDate().toString()
}
