package com.artur282.audilibros.tts

import android.util.Log
import com.artur282.audilibros.core.model.Utterance
import java.util.concurrent.ArrayBlockingQueue
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong

/**
 * Lectura continua de frases: el hilo productor sintetiza la frase N+1
 * **mientras** el hilo escritor alimenta la N al [AudioPlayer].
 *
 * El producto es un `List<Utterance>` ya segmentado y normalizado (de `:core`);
 * el pipeline no conoce el libro, sólo frases. La cola tiene capacidad
 * [QUEUE_CAPACITY], así que la memoria está acotada a un puñado de frases por
 * delante: nunca crece con el libro.
 *
 * **Hilos:** [play] no hace trabajo síntesis/escritura en el hilo que la llama
 * (apto para UI): arranca los dos hilos y vuelve. [awaitCompletion] sí bloquea
 * al llamador hasta que el audio suena. **Un solo uso por instancia** (crear
 * otra para otra lectura).
 *
 * **Huecos:** el escritor contabiliza **toda** la espera a la siguiente frase
 * (las ventanas de `poll` agotadas no se descartan) y le resta el audio que ya
 * cubría el buffer al empezar a esperar; el exceso es silencio audible real y
 * se registra en [UtteranceReport.gapMs] junto con [UtteranceReport.readyAheadMs]
 * (evidencia del prefetch: el audio ya estaba listo antes de necesitarse). La
 * señal autoritativa de corte es [AudioPlayer.underrunCount].
 *
 * @param engine motor de síntesis; su `sampleRate` fija el timeline.
 * @param player reproductor **ya creado con ese mismo `sampleRate`**; el
 *   llamador conserva su propiedad para leer underruns/head tras la lectura.
 */
class SpeechPipeline(
    private val engine: TtsEngine,
    private val player: AudioPlayer,
) : AutoCloseable {

    private val timeline = PipelineTimeline(engine.sampleRate)
    private val gapMeter = GapMeter()
    private val workQueue = ArrayBlockingQueue<Work>(QUEUE_CAPACITY)
    private val started = AtomicBoolean(false)
    private val stopRequested = AtomicBoolean(false)
    private val writtenFrames = AtomicLong(0L)
    private val reportsLock = Any()
    private val reportList = mutableListOf<UtteranceReport>()

    @Volatile
    private var failure: Throwable? = null

    @Volatile
    private var finished = false

    @Volatile
    private var producerThread: Thread? = null

    @Volatile
    private var writerThread: Thread? = null

    /** Copia de los resultados por frase en orden de reproducción. */
    val reports: List<UtteranceReport>
        get() = synchronized(reportsLock) { reportList.toList() }

    /** Excepción que abortó la lectura, si la hubo (motor, escritura, etc.). */
    val failureReason: Throwable?
        get() = failure

    /** Diagnóstico: `true` mientras algún hilo del pipeline siga vivo. */
    val hasLiveThreads: Boolean
        get() = producerThread?.isAlive == true || writerThread?.isAlive == true

    /**
     * Arranca la lectura en segundo plano. Devuelve de inmediato.
     *
     * @throws IllegalStateException si este pipeline ya se usó o se detuvo.
     */
    fun play(utterances: List<Utterance>) {
        check(!stopRequested.get() && started.compareAndSet(false, true)) {
            "SpeechPipeline es de un solo uso: crea otra instancia para cada lectura"
        }
        producerThread = Thread({ produce(utterances) }, PRODUCER_THREAD_NAME).apply { start() }
        writerThread = Thread({ consume() }, WRITER_THREAD_NAME).apply { start() }
    }

    /**
     * Espera hasta [timeoutMs] a que todas las frases se sinteticen y suenen.
     *
     * @return `true` si toda la lectura terminó (hilos y altavoz) sin fallo;
     *   `false` si venció el plazo, hubo fallo o se llamó a [stop].
     */
    fun awaitCompletion(timeoutMs: Long): Boolean = try {
        awaitCompletionOrThrow(timeoutMs)
    } catch (error: InterruptedException) {
        Thread.currentThread().interrupt()
        false
    }

    /**
     * Cancela la síntesis, descarta el audio, une los hilos y libera el
     * reproductor. Idempotente y seguro aunque [play] no se haya llamado.
     *
     * El `write` bloqueado se desbloquea parando el `AudioTrack`, no con la
     * interrupción: una síntesis nativa en curso no es interrumpible y puede
     * sobrevivir al `stop` hasta [JOIN_TIMEOUT_MS], sin volver a tocar el
     * reproductor jamás.
     */
    fun stop() {
        if (stopRequested.compareAndSet(false, true)) {
            player.stop()
            producerThread?.interrupt()
            writerThread?.interrupt()
        }
        joinQuietly(producerThread)
        joinQuietly(writerThread)
        finished = true
        player.release()
    }

    override fun close() = stop()

    private fun awaitCompletionOrThrow(timeoutMs: Long): Boolean {
        if (!started.get() || stopRequested.get()) return false
        val deadlineNs = System.nanoTime() + TimeUnit.MILLISECONDS.toNanos(timeoutMs)
        while (!finished && System.nanoTime() < deadlineNs) {
            Thread.sleep(POLL_INTERVAL_MS)
        }
        if (!finished || failure != null) return false
        while (!stopRequested.get() &&
            player.playbackHeadFrames.toLong() < timeline.frames &&
            System.nanoTime() < deadlineNs
        ) {
            Thread.sleep(POLL_INTERVAL_MS)
        }
        return !stopRequested.get() && player.playbackHeadFrames.toLong() >= timeline.frames
    }

    /** Sintetiza todas las frases y las encola; bloquea si la cola está llena. */
    private fun produce(utterances: List<Utterance>) {
        try {
            utterances.forEachIndexed { index, utterance ->
                if (isAborted()) return
                val startNs = System.nanoTime()
                val audio = engine.synthesize(utterance.text)
                val synthMs = millisSince(startNs)
                if (isAborted()) return
                enqueue(
                    Work.Audio(
                        index = index,
                        samples = audio.samples,
                        sampleRate = audio.sampleRate,
                        synthMs = synthMs,
                        readyNs = System.nanoTime(),
                    ),
                )
            }
            enqueue(Work.End)
        } catch (error: InterruptedException) {
            // stop(): la interrupción es la señal de salida, no un fallo.
        } catch (error: Throwable) {
            failure = error
        }
    }

    /** Consume frases y las escribe al `AudioTrack`; mide espera y huecos. */
    private fun consume() {
        var playbackStarted = false
        try {
            while (!isAborted()) {
                val waited = awaitNextAudio() ?: break
                val audio = waited.audio
                val gapMs = if (audio.index == 0) 0L else waited.gapMs
                timeline.addGap(gapMs)
                val segment = timeline.addFrames(audio.samples.size, audio.sampleRate)
                val outcome = writeAll(audio.samples, playbackStarted)
                playbackStarted = outcome.playbackStarted
                if (!outcome.completed) {
                    if (!isAborted()) {
                        failure = IllegalStateException(
                            "El AudioTrack rechazó frames de la frase ${audio.index}",
                        )
                    }
                    break
                }
                recordReport(audio, segment, gapMs, waited.readyAheadMs)
            }
            if (!isAborted() && playbackStarted) {
                writeTailSilence()
            }
        } catch (error: InterruptedException) {
            // stop(): la interrupción es la señal de salida, no un fallo.
        } catch (error: Throwable) {
            failure = error
        } finally {
            finished = true
        }
    }

    /**
     * Espera a la siguiente frase contabilizando **toda** la espera: cada
     * ventana de `poll` se suma, expirada o no, y el audio que ya cubría el
     * buffer se descuenta al cerrar. `null` = fin de cola o aborto.
     */
    private fun awaitNextAudio(): WaitedAudio? {
        gapMeter.beginWait(timeline.toMs(bufferedFramesAhead()))
        var item: Work? = null
        while (item == null && !isAborted()) {
            val windowStartNs = System.nanoTime()
            item = workQueue.poll(POLL_TIMEOUT_MS, TimeUnit.MILLISECONDS)
            gapMeter.addWaitWindow(millisSince(windowStartNs))
        }
        val audio = item as? Work.Audio ?: return null
        return WaitedAudio(
            audio = audio,
            gapMs = gapMeter.endWait(),
            readyAheadMs = millisSince(audio.readyNs),
        )
    }

    /** Frames aceptados por el `AudioTrack` que aún no han sonado. */
    private fun bufferedFramesAhead(): Long =
        (writtenFrames.get() - player.playbackHeadFrames.toLong()).coerceAtLeast(0L)

    private fun writeAll(samples: FloatArray, playbackStarted: Boolean): WriteOutcome {
        var offset = 0
        var started = playbackStarted
        if (!started) {
            offset = prime(samples)
            if (writtenFrames.get() > 0 && !isAborted()) {
                player.play()
                started = true
            }
        }
        while (offset < samples.size && !isAborted()) {
            val accepted = writeChunk(samples, offset)
            if (accepted <= 0) break
            offset += accepted
        }
        return WriteOutcome(playbackStarted = started, completed = offset == samples.size)
    }

    /**
     * Escribe lo que quepa **antes** de arrancar el `AudioTrack`: arrancarlo con
     * el buffer vacío cuenta un underrun de cortesía que no es del pipeline.
     */
    private fun prime(samples: FloatArray): Int {
        var offset = 0
        while (offset < samples.size && !isAborted()) {
            val accepted = writeChunk(samples, offset)
            if (accepted <= 0) break
            offset += accepted
        }
        return offset
    }

    /**
     * Cola de silencio al final: el drenaje del último frame real dejaría al
     * `AudioTrack` pidiendo audio (underrun de fin de stream). El
     * `awaitCompletion` espera sólo al audio real, así que esta cola sigue
     * sonando cuando la lectura ya se da por completada.
     */
    private fun writeTailSilence() {
        val tailFrames = (engine.sampleRate * TAIL_SILENCE_MS / 1000L).toInt()
        writeAll(FloatArray(tailFrames), playbackStarted = true)
    }

    private fun writeChunk(samples: FloatArray, offset: Int): Int {
        val end = minOf(offset + WRITE_CHUNK_FRAMES, samples.size)
        val accepted = player.write(samples.copyOfRange(offset, end))
        if (accepted > 0) {
            writtenFrames.addAndGet(accepted.toLong())
        }
        return accepted
    }

    private fun recordReport(
        audio: Work.Audio,
        segment: PipelineTimeline.Segment,
        gapMs: Long,
        readyAheadMs: Long,
    ) {
        val report = UtteranceReport(
            index = audio.index,
            synthMs = audio.synthMs,
            readyAheadMs = readyAheadMs,
            frames = audio.samples.size,
            audioStartMs = segment.startMs,
            audioEndMs = segment.endMs,
            gapMs = gapMs,
            underruns = player.underrunCount,
        )
        synchronized(reportsLock) { reportList += report }
        Log.i(TAG, report.logLine)
    }

    private fun enqueue(item: Work) {
        while (!isAborted() &&
            !workQueue.offer(item, OFFER_TIMEOUT_MS, TimeUnit.MILLISECONDS)
        ) {
            // La cola está llena: el escritor la va vaciando o stop/failure aborta.
        }
    }

    private fun joinQuietly(thread: Thread?) {
        if (thread == null) return
        try {
            thread.join(JOIN_TIMEOUT_MS)
        } catch (error: InterruptedException) {
            Thread.currentThread().interrupt()
        }
        if (thread.isAlive) {
            Log.w(
                TAG,
                "El hilo ${thread.name} no terminó en ${JOIN_TIMEOUT_MS}ms " +
                    "(la síntesis nativa no es interrumpible)",
            )
        }
    }

    private fun isAborted(): Boolean = stopRequested.get() || failure != null

    private fun millisSince(startNs: Long): Long =
        TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - startNs)

    private sealed interface Work {
        data class Audio(
            val index: Int,
            val samples: FloatArray,
            val sampleRate: Int,
            val synthMs: Long,
            val readyNs: Long,
        ) : Work

        data object End : Work
    }

    private data class WaitedAudio(
        val audio: Work.Audio,
        val gapMs: Long,
        val readyAheadMs: Long,
    )

    private data class WriteOutcome(
        val playbackStarted: Boolean,
        val completed: Boolean,
    )

    private companion object {
        const val TAG = "SpeechPipeline"
        const val PRODUCER_THREAD_NAME = "tts-pipeline-producer"
        const val WRITER_THREAD_NAME = "tts-pipeline-writer"

        /** Frases sintetizadas de antemano: prefetch sin crecer con el libro. */
        const val QUEUE_CAPACITY = 2

        /** Frames por `AudioTrack.write`: permite ver `stop` con prontitud. */
        const val WRITE_CHUNK_FRAMES = 4_096

        const val POLL_TIMEOUT_MS = 50L
        const val OFFER_TIMEOUT_MS = 50L
        const val POLL_INTERVAL_MS = 10L
        const val JOIN_TIMEOUT_MS = 2_000L
        const val TAIL_SILENCE_MS = 1_000L
    }
}

/**
 * Resultado de una frase en el timeline audible.
 *
 * [audioStartMs]/[audioEndMs] son la posición real (frames acumulados + huecos);
 * [gapMs] es el silencio audible insertado justo antes; [readyAheadMs] es lo
 * que el audio esperó en la cola antes de escribirse (evidencia de prefetch);
 * [underruns] es el contador del `AudioTrack` al terminar de escribirla (señal
 * autoritativa de corte).
 */
data class UtteranceReport(
    val index: Int,
    val synthMs: Long,
    val readyAheadMs: Long,
    val frames: Int,
    val audioStartMs: Long,
    val audioEndMs: Long,
    val gapMs: Long,
    val underruns: Int,
) {
    /** Línea de log estable para el volcado en emulador/S23. */
    val logLine: String
        get() = "index=$index synth_ms=$synthMs ready_ahead_ms=$readyAheadMs " +
            "frames=$frames audio_start_ms=$audioStartMs audio_end_ms=$audioEndMs " +
            "gap_ms=$gapMs underruns=$underruns"
}
