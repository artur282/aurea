package com.artur282.audilibros.playback

import com.artur282.audilibros.data.ListeningSessionRepository
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * Recorder de las sesiones de escucha (fase 6): abre una fila de
 * `listening_sessions` cuando el reproductor empieza a sonar un libro, sólo
 * acumula milisegundos mientras suena (la pausa no cuenta) y la cierra con
 * `endedAt` y el total escuchado al parar o al cambiar de libro.
 *
 * El estado vive en memoria y se muta de forma síncrona desde el hilo del
 * reproductor; las escrituras a Room van al [scope] con un [Mutex] para que el
 * `INSERT` de apertura nunca se adelante al `UPDATE` de cierre.
 *
 * @param clock fuente de milisegundos epoch; inyectable para los tests.
 */
class ListeningSessionRecorder(
    private val sessions: ListeningSessionRepository,
    private val scope: CoroutineScope,
    private val dispatcher: CoroutineDispatcher = Dispatchers.IO,
    private val clock: () -> Long = System::currentTimeMillis,
) {

    private var actual: SesionAbierta? = null
    private val escritura = Mutex()

    /** El reproductor empezó (o retomó) a sonar [bookId]. */
    fun onPlaybackStarted(bookId: String) {
        val ahora = clock()
        val sesion = actual
        if (sesion != null && sesion.bookId == bookId) {
            if (sesion.sonandoDesdeMs == null) sesion.sonandoDesdeMs = ahora
            return
        }
        sesion?.let(::cerrar)
        val nueva = SesionAbierta(bookId = bookId, startedAt = ahora, sonandoDesdeMs = ahora)
        actual = nueva
        enCola { asegurarAlta(nueva) }
    }

    /** El reproductor se pausó o perdió el audio: la sesión sigue abierta. */
    fun onPlaybackPaused() {
        acumularHastaAhora()
    }

    /** La reproducción se detuvo (servicio cerrado, cola acabada). */
    fun onPlaybackStopped() {
        val sesion = actual ?: return
        acumularHastaAhora()
        actual = null
        enCola { cerrarSesion(sesion) }
    }

    /**
     * Cierre bloqueante para `onDestroy`: cancela el scope del servicio
     * después, así que el `UPDATE` no puede quedar lanzado y perderse.
     *
     * Si el `INSERT` de apertura aún no había aterrizado, lo ejecuta aquí
     * dentro del mismo lock: nunca se cierra un `id=0` ni queda una sesión
     * abierta cuya alta llegue después.
     */
    suspend fun stopNow() {
        val sesion = actual ?: return
        acumularHastaAhora()
        actual = null
        escritura.withLock { cerrarSesion(sesion) }
    }

    private fun acumularHastaAhora() {
        val sesion = actual ?: return
        val desde = sesion.sonandoDesdeMs ?: return
        sesion.escuchadoMs += (clock() - desde).coerceAtLeast(0)
        sesion.sonandoDesdeMs = null
    }

    private fun cerrar(sesion: SesionAbierta) {
        acumularHastaAhora()
        actual = null
        enCola { cerrarSesion(sesion) }
    }

    private suspend fun cerrarSesion(sesion: SesionAbierta) {
        asegurarAlta(sesion)
        sessions.finish(sesion.id, sesion.escuchadoMs)
    }

    /** Da de alta la sesión una sola vez: idempotente entre alta y cierre. */
    private suspend fun asegurarAlta(sesion: SesionAbierta) {
        if (sesion.id == 0L) sesion.id = sessions.start(sesion.bookId)
    }

    private fun enCola(bloque: suspend () -> Unit) {
        scope.launch(dispatcher) { escritura.withLock { bloque() } }
    }

    /** Sesión de un libro mientras el usuario la escucha. */
    private data class SesionAbierta(
        val bookId: String,
        val startedAt: Long,
        var id: Long = 0,
        var escuchadoMs: Long = 0,
        var sonandoDesdeMs: Long? = null,
    )
}
