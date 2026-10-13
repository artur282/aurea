package com.artur282.audilibros.data

import java.time.Instant
import java.time.ZoneId
import kotlinx.coroutines.flow.Flow

/**
 * Fachada de las sesiones de escucha: abre la sesión al empezar, la cierra
 * sellando `endedAt` con los milisegundos realmente escuchados (fase 6) y
 * expone los agregados que alimentan la pantalla de estadísticas.
 *
 * @param clock fuente de milisegundos epoch; inyectable para los tests.
 */
class ListeningSessionRepository(
    private val dao: ListeningSessionDao,
    private val clock: () -> Long = System::currentTimeMillis,
) {

    fun observeForBook(bookId: String): Flow<List<ListeningSessionEntity>> =
        dao.observeForBook(bookId)

    /** Tiempo total escuchado (sólo sesiones cerradas). */
    fun observeTotalMs(): Flow<Long> = dao.observeTotalMs()

    /** Historial de sesiones cerradas, lo más reciente primero. */
    fun observeHistory(): Flow<List<ListeningSessionEntity>> = dao.observeHistory()

    /** Milisegundos por libro con su título, de mayor a menor. */
    fun observePerBook(): Flow<List<BookListeningRow>> = dao.observePerBook()

    /**
     * Serie diaria de los últimos [days] días naturales locales, con los días
     * sin escucha ausentes (el ViewModel rellena los huecos).
     */
    fun observePerDay(days: Int): Flow<List<DailyListeningRow>> {
        require(days > 0) { "days debe ser positivo, no $days" }
        return dao.observePerDay(inicioDeLaVentana(clock(), days))
    }

    /** Abre una sesión y devuelve su id para cerrarla al terminar. */
    suspend fun start(bookId: String): Long =
        dao.insert(ListeningSessionEntity(bookId = bookId, startedAt = clock()))

    suspend fun finish(id: Long, listenedMs: Long): Int = dao.finish(id, clock(), listenedMs)
}

/**
 * Primer milisegundo del día local que abre una ventana de [days] días que
 * termina hoy. Se calcula en Kotlin (no en SQL) para que el mismo reloj
 * inyectable gobierne la ventana y su test.
 */
internal fun inicioDeLaVentana(
    nowMs: Long,
    days: Int,
    zona: ZoneId = ZoneId.systemDefault(),
): Long =
    Instant.ofEpochMilli(nowMs)
        .atZone(zona)
        .toLocalDate()
        .minusDays((days - 1).toLong())
        .atStartOfDay(zona)
        .toInstant()
        .toEpochMilli()
