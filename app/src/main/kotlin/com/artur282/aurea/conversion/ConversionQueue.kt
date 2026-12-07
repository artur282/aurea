package com.artur282.aurea.conversion

import com.artur282.aurea.data.ConversionJobRepository
import java.util.concurrent.atomic.AtomicBoolean
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * Planificador de la cola de conversión: mantiene **un solo capítulo a la vez**
 * en WorkManager y encadena el siguiente pendiente cuando el actual termina.
 *
 * - **Arranque** ([start]): recupera los capítulos que quedaron `RUNNING` al
 *   morir el proceso ([ConversionJobRepository.recoverInterruptedJobs]) y
 *   arranca la observación.
 * - **Continuidad** ([observeCompletions]): cuando no queda ningún trabajo de
 *   conversión activo, encola el PENDING más antiguo. Así un fallo no bloquea al
 *   resto del libro y una muerte entre capítulos no deja la cola parada.
 * - **Huérfanos** ([enqueueNext]): si no hay trabajo activo, un capítulo
 *   `RUNNING` no puede estar convirtiéndose; se recupera a `PENDING` antes de
 *   elegir el siguiente. Cubre la carrera entre `CANCELLED` y `markPending`
 *   del Worker, que antes dejaba la cola esperando un botón del usuario.
 * - **Cancelación** ([cancelBook]): pausa el libro (los observadores dejan de
 *   reencolarlo) y cancela todos sus trabajos por etiqueta. Los capítulos
 *   siguen PENDING, así que reabrir el libro con [enqueueBook] los retoma.
 * - **Reintento** ([retryBook]): devuelve los `FAILED` del libro a `PENDING` y
 *   encola el más antiguo; sin él un fallo quedaría inalcanzable para la cola.
 *
 * [enqueueNext] serializa sus decisiones con un [Mutex] y el DAO guarda las
 * transiciones: aunque dos llamadas se crucen, un capítulo no puede convertirse
 * dos veces (`markRunning` sólo acepta `PENDING`/`FAILED`).
 *
 * **Cerrojo de primer plano:** ningún camino encola con la app en segundo
 * plano ([isAppForeground]); en Android 12+ el FGS `mediaProcessing` no puede
 * arrancar desde ahí y el capítulo fallaría sin necesidad. Al volver a primer
 * plano, `MainActivity.onStart` llama a [onAppForegrounded] y la cola reanuda.
 *
 * @param isAppForeground estado real de la app; los tests de la cola lo fijan
 *   a `true` por defecto y [AureaApp] le pasa el tracker del proceso.
 * @param vozDisponible puerta de voz: sin una voz instalada no se encola ni se
 *   arranca ningún capítulo. [AureaApp] la cablea a [VoiceResolver.resolve].
 */
class ConversionQueue(
    private val repository: ConversionJobRepository,
    private val scheduler: WorkScheduler,
    private val scope: CoroutineScope,
    private val isAppForeground: () -> Boolean = { true },
    private val vozDisponible: () -> Boolean = { true },
    private val onIdle: () -> Unit = {},
) {

    private val mutex = Mutex()
    private val pausedBooks = MutableStateFlow<Set<String>>(emptySet())
    private val started = AtomicBoolean(false)

    /** Libros pausados por [cancelBook]; la cola global los muestra reanudables. */
    val pausados: StateFlow<Set<String>> = pausedBooks.asStateFlow()

    /** Arranque de la app: recupera interrumpidos, reanuda y observa la cola. */
    fun start() {
        if (!started.compareAndSet(false, true)) return
        scope.launch { resume() }
        scope.launch { observeCompletions() }
    }

    /**
     * Reanuda la cola al volver la app a primer plano (`MainActivity.onStart`):
     * encola el siguiente pendiente si la cola está parada y, si no hay trabajo
     * activo, recupera antes cualquier capítulo `RUNNING` huérfano.
     *
     * @return el trabajo lanzado; los tests esperan su efecto con `join()`.
     */
    fun onAppForegrounded(): Job = scope.launch { enqueueNext() }

    /**
     * Recupera los capítulos `RUNNING` interrumpidos y encola el siguiente.
     * Mantiene el contrato de arranque explícito; [enqueueNext] ya recupera por
     * su cuenta cuando no hay trabajo activo.
     *
     * @return nombre del trabajo encolado, o `null` si no había nada pendiente.
     */
    suspend fun resume(): String? {
        repository.recoverInterruptedJobs()
        return enqueueNext()
    }

    /**
     * Da de alta los capítulos de un libro (los ya terminados no se tocan),
     * despierta su cola si estaba cancelada y encola el más antiguo.
     *
     * @return nombre del trabajo encolado, o `null` si no procedía encolar.
     */
    suspend fun enqueueBook(bookId: String, chapterIndices: List<Int>): String? {
        if (!vozDisponible()) return null
        mutex.withLock { pausedBooks.update { it - bookId } }
        repository.enqueueAll(bookId, chapterIndices)
        return enqueueNext()
    }

    /**
     * Reactiva un libro pausado: levanta la pausa y encola su pendiente más
     * antiguo. No reencola capítulos —los `PENDING` ya están en la fila—, así
     * que no necesita conocer sus índices.
     *
     * @return nombre del trabajo encolado, o `null` si no procedía encolar.
     */
    suspend fun resumeBook(bookId: String): String? {
        mutex.withLock { pausedBooks.update { it - bookId } }
        return enqueueNext()
    }

    /**
     * Cancela los trabajos del libro y pausa su reencolado automático.
     */
    suspend fun cancelBook(bookId: String) {
        mutex.withLock { pausedBooks.update { it + bookId } }
        scheduler.cancelAllByTag(ChapterWorker.bookTag(bookId))
    }

    /**
     * Reintenta un libro: devuelve sus capítulos `FAILED` a `PENDING`, lo
     * despausa si estaba cancelado y encola el más antiguo.
     *
     * Es el único camino que revive un `FAILED`: [enqueueBook] no pisa los
     * trabajos existentes y [enqueueNext] sólo mira `PENDING`.
     *
     * @return nombre del trabajo encolado, o `null` si no procedía encolar.
     */
    suspend fun retryBook(bookId: String): String? {
        mutex.withLock { pausedBooks.update { it - bookId } }
        repository.retryFailed(bookId)
        return enqueueNext()
    }

    /**
     * Reintenta los capítulos que la caché liberó: los devuelve a `PENDING` y
     * encola el más antiguo. Es el camino del detalle para «Reconvertir
     * capítulos liberados»; un capítulo `DONE` conserva su audio.
     *
     * @return nombre del trabajo encolado, o `null` si no procedía encolar.
     */
    suspend fun retryEvicted(bookId: String): String? {
        mutex.withLock { pausedBooks.update { it - bookId } }
        repository.requeueEvicted(bookId)
        return enqueueNext()
    }

    /**
     * Encola el PENDING más antiguo si no hay ningún trabajo de conversión
     * activo y la app está en primer plano; el trabajo es único por capítulo
     * con KEEP, así que reencolarlo no lo duplica.
     *
     * **Recuperación de huérfanos:** WorkManager puede emitir `CANCELLED`
     * antes de que el Worker alcance a escribir `markPending` (o morir el
     * proceso sin dejar trabajo activo). Como sin trabajo activo nadie puede
     * estar convirtiendo, cualquier fila `RUNNING` es huérfana y se devuelve a
     * `PENDING` aquí mismo: así la cola se reanuda sola en vez de esperar a
     * que el usuario pulse Convertir. Con trabajo activo no se toca nada.
     *
     * @return nombre del trabajo encolado, o `null` si no procedía encolar.
     */
    suspend fun enqueueNext(): String? = mutex.withLock {
        if (!vozDisponible()) return@withLock null
        if (!isAppForeground()) return@withLock null
        if (hasActiveWork()) return@withLock null
        repository.recoverInterruptedJobs()
        val next = repository.pendingJobs().firstOrNull { it.bookId !in pausedBooks.value }
            ?: return@withLock null
        val name = ChapterWorker.uniqueName(next.bookId, next.chapterIndex)
        scheduler.enqueueUnique(name, ChapterWorker.request(next.bookId, next.chapterIndex))
        name
    }

    private suspend fun hasActiveWork(): Boolean =
        scheduler.workInfosFlow(listOf(ChapterWorker.TAG)).first()
            .any { !it.state.isFinished }

    private suspend fun observeCompletions() {
        scheduler.workInfosFlow(listOf(ChapterWorker.TAG)).collect { infos ->
            if (infos.none { !it.state.isFinished }) {
                val encolado = enqueueNext()
                if (encolado == null) onIdle()
            }
        }
    }
}
