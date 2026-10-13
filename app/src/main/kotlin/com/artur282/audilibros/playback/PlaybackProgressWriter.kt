package com.artur282.audilibros.playback

import com.artur282.audilibros.core.model.SidecarJson
import com.artur282.audilibros.core.readalong.ReadAlongIndex
import com.artur282.audilibros.data.ProgressRepository
import java.io.File
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/**
 * Escribe el punto de reanudación en Room a partir de la posición del
 * reproductor: resuelve la frase del capítulo con su sidecar (cacheado por
 * ruta) y aplica la cadencia de [ProgressTracker].
 *
 * El servicio lo usa desde su hilo principal: [record] no bloquea (la escritura
 * va al [scope]) y [saveNow] suspende hasta completar el upsert, que es lo que
 * quieren la pausa, el cambio de capítulo y la parada.
 *
 * **Escrituras en cola:** cada guardado espera al anterior antes de tocar la
 * fila, de modo que un [record] ya encolado no puede aterrizar después de un
 * [saveNow] y resucitar una posición vieja.
 */
class PlaybackProgressWriter(
    private val progress: ProgressRepository,
    private val scope: CoroutineScope,
    private val dispatcher: CoroutineDispatcher = Dispatchers.IO,
    private val tracker: ProgressTracker = ProgressTracker(),
    private val clock: () -> Long = System::currentTimeMillis,
) {

    private var lastSavedAtMs: Long? = null
    private val indexCache = mutableMapOf<String, ReadAlongIndex?>()
    private val indexLock = Mutex()
    private var ultimaEscritura: Job? = null

    /** Guarda sólo si toca; no bloquea al reproductor. */
    fun record(bookId: String, chapterIndex: Int, sidecarPath: String?, positionMs: Long) {
        val now = clock()
        if (!tracker.isDue(lastSavedAtMs, now)) return
        lastSavedAtMs = now
        encolar { write(bookId, chapterIndex, sidecarPath, positionMs) }
    }

    /**
     * Guardado forzado (pausa, cambio de capítulo, parada, fin de libro):
     * suspende hasta escribir, después de cualquier [record] ya encolado.
     * [completed] marca el libro como terminado de escuchar (fin de la cola).
     */
    suspend fun saveNow(
        bookId: String,
        chapterIndex: Int,
        sidecarPath: String?,
        positionMs: Long,
        completed: Boolean = false,
    ) {
        lastSavedAtMs = clock()
        encolar { write(bookId, chapterIndex, sidecarPath, positionMs, completed) }.join()
    }

    /** Encola [bloque] detrás de la última escritura, en orden de llamada. */
    private fun encolar(bloque: suspend () -> Unit): Job {
        val anterior = ultimaEscritura
        val nueva = scope.launch(dispatcher) {
            anterior?.join()
            bloque()
        }
        ultimaEscritura = nueva
        return nueva
    }

    private suspend fun write(
        bookId: String,
        chapterIndex: Int,
        sidecarPath: String?,
        positionMs: Long,
        completed: Boolean = false,
    ) {
        val position = positionMs.coerceAtLeast(0)
        val index = sidecarIndex(sidecarPath)
        progress.save(
            bookId = bookId,
            chapterIndex = chapterIndex,
            sentenceIndex = tracker.sentenceIndexAt(index, position),
            positionMs = position,
            completed = completed,
        )
    }

    /**
     * Índice del sidecar cacheado por ruta. Un sidecar ausente o corrupto se
     * cachea como `null`: el guardado sigue con la frase 0, nunca revienta.
     */
    private suspend fun sidecarIndex(path: String?): ReadAlongIndex? {
        if (path == null) return null
        return indexLock.withLock {
            if (indexCache.containsKey(path)) return@withLock indexCache[path]
            val loaded = withContext(dispatcher) {
                runCatching {
                    ReadAlongIndex.of(SidecarJson.parse(File(path).readText()))
                }.getOrNull()
            }
            indexCache[path] = loaded
            loaded
        }
    }
}
