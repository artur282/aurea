package com.artur282.aurea.conversion

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.os.Build
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.work.CoroutineWorker
import androidx.work.ForegroundInfo
import androidx.work.OneTimeWorkRequest
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import com.artur282.aurea.R
import com.artur282.aurea.core.metrics.BenchmarkCalculator
import com.artur282.aurea.core.metrics.ConversionMetric
import com.artur282.aurea.diagnostico.ConversionMetricsRepository
import com.artur282.aurea.tts.ChapterConverter
import com.artur282.aurea.tts.ChapterPublishPolicy
import com.artur282.aurea.voz.VoiceResolver
import com.artur282.aurea.voz.VoiceSelection
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.withContext

/**
 * Convierte un capítulo entero a audio + sidecar en primer plano
 * (`mediaProcessing`), con notificación de progreso real y acción de cancelar.
 *
 * **Un capítulo por Worker** (`book-<id>-ch-<n>`): el estado vive en Room y la
 * cola ([ConversionQueue]) encola PENDING de uno en uno.
 *
 * **Guardias de reanudación:** antes de sintetizar marca el capítulo `RUNNING`
 * con [com.artur282.aurea.data.ConversionJobDao.markRunning], que sólo
 * acepta `PENDING`/`FAILED`; si devuelve 0 (ya está en curso o terminado) el
 * Worker no hace nada. Al cancelarse o agotarse el tiempo del servicio devuelve
 * el capítulo a `PENDING` (`markPending`), y el `.part` lo limpia
 * [ChapterConverter]: reintentar reconvierte el capítulo entero, nunca el libro.
 *
 * **Primer plano primero:** justo después de la guardia entra en primer plano
 * con una notificación mínima, antes de leer la fuente o crear el motor: así el
 * proceso no queda congelable en ventanas largas sin FGS. Si el sistema lo
 * bloquea (app en segundo plano en Android 12+), el capítulo falla con un
 * motivo accionable en lugar de propagar la excepción. WorkManager mantiene y
 * retira el primer plano por su cuenta al terminar, fallar o cancelarse el
 * trabajo.
 *
 * **Métricas:** al publicar un capítulo escribe una línea en
 * `filesDir/metrics/conversion.jsonl` (pared, audio, RTF, picos de memoria y
 * voz). Es best-effort: un fallo de telemetría se loguea y no altera la cola ni
 * el resultado de la conversión.
 *
 * @param dependencies fachada de la cola, fuente de frases y storage de rutas;
 *   la inyecta [ChapterWorkerFactory].
 */
class ChapterWorker(
    appContext: Context,
    params: WorkerParameters,
    private val dependencies: ConversionDependencies,
) : CoroutineWorker(appContext, params) {

    @Volatile
    private var lastNotifiedPercent: Int = INITIAL_PERCENT

    override suspend fun doWork(): Result {
        val bookId = inputData.getString(KEY_BOOK_ID)
            ?: return failure("Falta $KEY_BOOK_ID en los datos del trabajo")
        val chapterIndex = inputData.getInt(KEY_CHAPTER_INDEX, MISSING_CHAPTER)
        if (chapterIndex < 0) {
            return failure("Falta $KEY_CHAPTER_INDEX en los datos del trabajo")
        }

        if (dependencies.jobs.markRunning(bookId, chapterIndex) == 0) {
            val actual = runCatching {
                dependencies.jobs.find(bookId, chapterIndex)?.state?.name
            }.getOrNull() ?: "desconocido"
            Log.i(
                TAG,
                "El capítulo $bookId/$chapterIndex ya no está pendiente " +
                    "(estado=$actual): no se convierte",
            )
            return Result.success()
        }

        return try {
            if (!enterForeground(bookId, chapterIndex)) return Result.failure()
            withContext(Dispatchers.IO) { convertChapter(bookId, chapterIndex) }
            Result.success()
        } catch (cancellation: CancellationException) {
            // WorkManager detiene el Worker (cancelación de la app, cuota de
            // JobScheduler, timeout del servicio en primer plano, standby del
            // equipo). El motivo queda en logcat: sin él, un reporte de «la
            // conversión se detiene» no se puede atribuir a ninguna causa.
            Log.w(
                TAG,
                "Conversión detenida $bookId/$chapterIndex: " +
                    "motivo=${StopReason.describe(stopReason)} ($stopReason), " +
                    "intento=$runAttemptCount",
            )
            withContext(NonCancellable) { dependencies.jobs.markPending(bookId, chapterIndex) }
            throw cancellation
        } catch (error: Exception) {
            dependencies.jobs.markFailed(bookId, chapterIndex, error.readableMessage())
            Log.w(TAG, "Falló la conversión de $bookId/$chapterIndex", error)
            Result.failure()
        }
    }

    override suspend fun getForegroundInfo(): ForegroundInfo = foregroundInfo(done = 0, total = 0)

    /**
     * Entra en primer plano con la notificación mínima; si el sistema lo
     * bloquea, deja el capítulo `FAILED` con un motivo accionable y devuelve
     * `false` para que el trabajo termine limpio (nunca propaga el error).
     *
     * El canal se crea aquí, fuera del hilo principal (el Worker corre en
     * `Dispatchers.Default`/`IO`). Sin `POST_NOTIFICATIONS` el sistema oculta la
     * notificación pero el FGS sigue: no se consulta el permiso a propósito.
     */
    private suspend fun enterForeground(bookId: String, chapterIndex: Int): Boolean =
        try {
            setForeground(foregroundInfo(done = 0, total = 0))
            true
        } catch (cancellation: CancellationException) {
            throw cancellation
        } catch (error: Exception) {
            val message = ForegroundStartPolicy.failureMessage(error)
            dependencies.jobs.markFailed(bookId, chapterIndex, message)
            Log.w(TAG, "No se pudo arrancar el primer plano de $bookId/$chapterIndex: $message", error)
            false
        }

    private suspend fun convertChapter(bookId: String, chapterIndex: Int) {
        Log.i(TAG, "Memoria al arrancar $bookId/$chapterIndex: ${MemoryProbe.summary()}")
        val utterances = dependencies.chapters.utterancesOf(bookId, chapterIndex)
        ChapterPublishPolicy.requireUtterances(chapterIndex, utterances.size)
        val config = VoiceSelection(
            roots = VoiceResolver.roots(applicationContext),
            voiceIdForBook = dependencies.voiceIdForBook,
            defaultVoiceId = dependencies.defaultVoiceId,
        ).select(bookId)
            ?: error("No hay voz provisionada en filesDir/voices ni en getExternalMediaDirs()/voices")
        setForeground(foregroundInfo(done = 0, total = utterances.size))
        val pool = dependencies.enginePool
        val engineStartNs = System.nanoTime()
        val sampleRate = pool.prepare(config)
        val engineMs = (System.nanoTime() - engineStartNs) / NANOS_PER_MS
        val audioPath = dependencies.storage.audioFile(bookId, chapterIndex, sampleRate)
        val voiceName = config.modelPath.parentFile?.name ?: FALLBACK_VOICE_NAME
        // Pico aproximado: se muestrea al arrancar y tras cada frase, sin
        // sumar un hilo al proceso (el pico fino durante una síntesis no
        // es observable desde fuera del motor nativo).
        var peaks = MemoryPeaks().track(MemoryProbe.read())
        val startedNs = System.nanoTime()
        val result = ChapterConverter().convert(
            chapterIndex = chapterIndex,
            utterances = utterances,
            voiceName = voiceName,
            audioPath = audioPath,
            sampleRate = sampleRate,
            parallelism = dependencies.parallelism,
            pool = pool,
        ) { done, total ->
            peaks = peaks.track(MemoryProbe.read())
            reportProgress(bookId, chapterIndex, done, total)
        }
        val wallMs = (System.nanoTime() - startedNs) / NANOS_PER_MS
        peaks = peaks.track(MemoryProbe.read())
        val published = dependencies.jobs.markDone(
            bookId = bookId,
            chapterIndex = chapterIndex,
            audioPath = result.audioPath.absolutePath,
            sidecarPath = result.sidecarPath.absolutePath,
        )
        if (published > 0) {
            dependencies.recordDuration(bookId, chapterIndex, result.durationMs)
            recordMetric(
                bookId = bookId,
                chapterIndex = chapterIndex,
                wallMs = wallMs,
                audioMs = result.durationMs,
                peaks = peaks,
                voice = voiceName,
                synthMs = result.synthMs,
                encodeMs = result.encodeMs,
                engineMs = engineMs,
            )
        }
    }

    /**
     * Registra la métrica del capítulo en `filesDir/metrics/conversion.jsonl`.
     * Es best-effort: un fallo de telemetría se loguea y nunca cambia el
     * resultado de la conversión ni el estado de la cola.
     */
    private fun recordMetric(
        bookId: String,
        chapterIndex: Int,
        wallMs: Long,
        audioMs: Long,
        peaks: MemoryPeaks,
        voice: String,
        synthMs: Long,
        encodeMs: Long,
        engineMs: Long,
    ) {
        val metric = ConversionMetric(
            bookId = bookId,
            chapterIndex = chapterIndex,
            timestampMs = System.currentTimeMillis(),
            wallMs = wallMs,
            audioMs = audioMs,
            rtf = BenchmarkCalculator.rtf(wallMs, audioMs) ?: 0.0,
            heapPeakBytes = peaks.heapPeakBytes,
            nativePeakBytes = peaks.nativePeakBytes,
            voice = voice,
            synthMs = synthMs,
            encodeMs = encodeMs,
            engineMs = engineMs,
        )
        runCatching {
            ConversionMetricsRepository.forContext(applicationContext).append(metric)
        }.onFailure { error ->
            Log.w(TAG, "No se pudo registrar la métrica de $bookId/$chapterIndex", error)
        }
    }

    /**
     * Persiste el progreso real y actualiza la notificación. Se salta los
     * porcentajes repetidos para no empezar el servicio en primer plano una vez
     * por frase.
     */
    private suspend fun reportProgress(bookId: String, chapterIndex: Int, done: Int, total: Int) {
        val percent = done * PERCENT / total
        if (percent == lastNotifiedPercent) return
        lastNotifiedPercent = percent
        dependencies.jobs.markProgress(bookId, chapterIndex, percent)
        setProgress(workDataOf(KEY_DONE to done, KEY_TOTAL to total))
        setForeground(foregroundInfo(done, total))
    }

    private fun foregroundInfo(done: Int, total: Int): ForegroundInfo {
        ensureChannel()
        val preparando = total <= 0
        val percent = if (preparando) 0 else done * PERCENT / total
        val text = if (preparando) {
            applicationContext.getString(R.string.conversion_preparing)
        } else {
            applicationContext.getString(R.string.conversion_progress, done, total)
        }
        val notification = NotificationCompat.Builder(applicationContext, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_launcher_monochrome)
            .setContentTitle(applicationContext.getString(R.string.conversion_title))
            .setContentText(text)
            .setProgress(PERCENT, percent, preparando)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .addAction(
                NO_ICON,
                applicationContext.getString(R.string.conversion_cancel),
                WorkManager.getInstance(applicationContext).createCancelPendingIntent(id),
            )
            .build()
        return buildForegroundInfo(NOTIFICATION_ID, notification)
    }

    /**
     * Construye el aviso con el tipo `mediaProcessing` desde Android 10: sin él,
     * `SystemForegroundService` no arranca en Android 14+ (targetSdk 36). En
     * APIs anteriores no se declara tipo.
     */
    private fun buildForegroundInfo(
        notificationId: Int,
        notification: Notification,
    ): ForegroundInfo {
        val serviceType = ForegroundStartPolicy.mediaProcessingType(Build.VERSION.SDK_INT)
        return if (serviceType == ForegroundStartPolicy.NO_SERVICE_TYPE) {
            ForegroundInfo(notificationId, notification)
        } else {
            ForegroundInfo(notificationId, notification, serviceType)
        }
    }

    /**
     * Crea el canal si falta. Es best-effort: si el sistema no deja (o el
     * permiso de notificaciones está denegado), el FGS debe seguir arrancando;
     * una notificación invisible es aceptable, un crash no.
     */
    private fun ensureChannel() {
        runCatching {
            val manager = applicationContext.getSystemService(NotificationManager::class.java)
            manager.createNotificationChannel(
                NotificationChannel(
                    CHANNEL_ID,
                    applicationContext.getString(R.string.conversion_channel),
                    NotificationManager.IMPORTANCE_LOW,
                ),
            )
        }.onFailure { error ->
            Log.w(TAG, "No se pudo asegurar el canal de notificación de conversión", error)
        }
    }

    private fun failure(message: String): Result {
        Log.e(TAG, message)
        return Result.failure()
    }

    private fun Throwable.readableMessage(): String =
        message?.takeIf { it.isNotBlank() } ?: this::class.java.simpleName

    companion object {
        /** Clave del libro en la entrada del trabajo. */
        const val KEY_BOOK_ID = "bookId"

        /** Clave del índice de capítulo (0-based) en la entrada del trabajo. */
        const val KEY_CHAPTER_INDEX = "chapterIndex"

        /** Frases hechas en el progreso publicado (`setProgress`). */
        const val KEY_DONE = "done"

        /** Frases totales en el progreso publicado (`setProgress`). */
        const val KEY_TOTAL = "total"

        /** Etiqueta común a todos los trabajos de conversión. */
        const val TAG = "conversion"

        /** Nombre de trabajo único por capítulo: `book-<id>-ch-<n>`. */
        fun uniqueName(bookId: String, chapterIndex: Int): String =
            "book-$bookId-ch-$chapterIndex"

        /** Etiqueta de todos los trabajos de un libro, para cancelarlos en bloque. */
        fun bookTag(bookId: String): String = "conversion-book-$bookId"

        /** Petición de conversión de un capítulo, con sus etiquetas. */
        fun request(bookId: String, chapterIndex: Int): OneTimeWorkRequest =
            OneTimeWorkRequestBuilder<ChapterWorker>()
                .setInputData(
                    workDataOf(
                        KEY_BOOK_ID to bookId,
                        KEY_CHAPTER_INDEX to chapterIndex,
                    ),
                )
                .addTag(TAG)
                .addTag(bookTag(bookId))
                .build()

        private const val MISSING_CHAPTER = -1
        private const val FALLBACK_VOICE_NAME = "voz"
        private const val NANOS_PER_MS = 1_000_000L
        private const val PERCENT = 100
        private const val INITIAL_PERCENT = -1
        private const val NOTIFICATION_ID = 0x0C0E
        private const val NO_ICON = 0
        private const val CHANNEL_ID = "conversion"
    }
}
