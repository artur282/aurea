package com.artur282.audilibros.tts

import android.content.Context
import android.os.Build
import android.os.SystemClock
import android.util.Log
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.artur282.audilibros.core.model.Utterance
import java.io.File
import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Prueba de integración de [SpeechPipeline] con la voz real: 20 frases
 * seguidas, prefetch de la N+1 mientras suena la N y log de huecos por frase.
 *
 * Criterio de esta tarea (emulador): todas las frases se sintetizan, el
 * `AudioTrack` no sufre underruns (señal autoritativa de corte) y ningún hueco
 * audible supera [MAX_GAP_MS]. El hueco se mide con [GapMeter] (toda la espera
 * menos el audio que ya cubría el buffer), no con la última ventana de `poll`.
 * La medición final en el S23 es la tarea 6.
 *
 * El log `index synth_ms ready_ahead_ms frames audio_start_ms audio_end_ms
 * gap_ms underruns` y el resumen (wall vs audio, RTF, hueco máximo, underruns,
 * síntesis total y frases prefabricadas) se vuelcan a Logcat y a
 * `getExternalFilesDir()/speech-pipeline-report.txt`.
 */
@RunWith(AndroidJUnit4::class)
class SpeechPipelineTest {

    private val context: Context = InstrumentationRegistry.getInstrumentation().targetContext
    private val voiceProvisioning = VoiceProvisioning()

    @Test
    fun leeVeinteFrasesSeguidasSinUnderrunsNiHuecos() {
        val voiceDir = voiceProvisioning.resolveOrSkip()
        val utterances = SENTENCES.mapIndexed(::utterance)

        TtsEngine(configIn(voiceDir)).use { engine ->
            val player = AudioPlayer(engine.sampleRate)
            val pipeline = SpeechPipeline(engine, player)
            try {
                val wallStartMs = SystemClock.elapsedRealtime()
                pipeline.play(utterances)
                val completed = pipeline.awaitCompletion(TIMEOUT_MS)
                val wallMs = SystemClock.elapsedRealtime() - wallStartMs

                val underruns = player.underrunCount
                val reports = pipeline.reports
                val audioMs = reports.sumOf { it.frames.toLong() } * 1000L / engine.sampleRate
                val maxGapMs = reports.maxOfOrNull { it.gapMs } ?: 0L
                val log = reportLines(engine, reports, wallMs, audioMs, maxGapMs, underruns)
                log.forEach { Log.i(TAG, it) }
                writeReport(REPORT_NAME, log)

                assertTrue("awaitCompletion agotó ${TIMEOUT_MS}ms sin terminar", completed)
                assertEquals("Frases sintetizadas distintas de las pedidas", utterances.size, reports.size)
                assertEquals("El AudioTrack sufrió underruns", 0, underruns)
                assertTrue(
                    "Hueco máximo ${maxGapMs}ms ≥ ${MAX_GAP_MS}ms (log: ${log.last()})",
                    maxGapMs < MAX_GAP_MS,
                )
                assertPrefetchOverlap(reports)
            } finally {
                pipeline.stop()
            }
        }
    }

    @Test
    fun stopDesbloqueaLaEscrituraYEsIdempotente() {
        val voiceDir = voiceProvisioning.resolveOrSkip()
        val utterances = STOP_SENTENCES.mapIndexed(::utterance)

        TtsEngine(configIn(voiceDir)).use { engine ->
            val player = AudioPlayer(engine.sampleRate)
            val pipeline = SpeechPipeline(engine, player)
            try {
                pipeline.play(utterances)
                assertTrue(
                    "La primera frase no se escribió en ${STOP_SETUP_TIMEOUT_MS}ms",
                    awaitReports(pipeline, count = 1),
                )
                assertNull("El pipeline falló antes del stop", pipeline.failureReason)
                assertTrue("La reproducción debía estar activa antes del stop", player.isPlaying)
                SystemClock.sleep(BLOCK_SETTLE_MS)
                assertEquals(
                    "El escritor terminó la 2ª frase: no estaba bloqueado en write",
                    1,
                    pipeline.reports.size,
                )

                val firstStopMs = elapsed { pipeline.stop() }
                val secondStopMs = elapsed { pipeline.stop() }

                Log.i(TAG, "stop_ms=$firstStopMs stop2_ms=$secondStopMs")
                assertTrue(
                    "stop tardó ${firstStopMs}ms con el write bloqueado",
                    firstStopMs < STOP_TIMEOUT_MS,
                )
                assertTrue(
                    "El segundo stop tardó ${secondStopMs}ms (no idempotente)",
                    secondStopMs < STOP_TIMEOUT_MS,
                )
                assertFalse(
                    "Quedaron hilos del pipeline vivos tras stop (join agotado)",
                    pipeline.hasLiveThreads,
                )
                assertFalse("Tras stop el AudioTrack no debe sonar", player.isPlaying)
                assertFalse(
                    "awaitCompletion tras stop debe ser false",
                    pipeline.awaitCompletion(0),
                )
                assertThrows(IllegalStateException::class.java) { pipeline.play(utterances) }
            } finally {
                pipeline.stop()
            }
        }
    }

    /**
     * Estrés opcional: la 1ª frase es tan corta que su audio no cubre la
     * síntesis de la 2ª (larga), así que el `AudioTrack` se queda seco y el
     * hueco real medido debe ser > 0. Es la comprobación in situ de que el
     * nuevo medidor ya no topa el hueco a la ventana de `poll`.
     *
     * La premisa depende del hardware: en un dispositivo más rápido la síntesis
     * de la frase larga puede terminar dentro del audio del arranque y el hueco
     * deja de ser observable. Por eso la aserción sólo se aplica cuando la
     * premisa se cumple ([assertGapIfPreconditionObservable]); si no, el
     * escenario queda registrado en el log. La aritmética del hueco ya está
     * cubierta de forma determinista por `GapMeterTest` (JVM).
     */
    @Test
    fun mideElHuecoRealDeUnArranqueCorto() {
        val voiceDir = voiceProvisioning.resolveOrSkip()
        val utterances = STRESS_SENTENCES.mapIndexed(::utterance)

        TtsEngine(configIn(voiceDir)).use { engine ->
            val player = AudioPlayer(engine.sampleRate)
            val pipeline = SpeechPipeline(engine, player)
            try {
                val wallStartMs = SystemClock.elapsedRealtime()
                pipeline.play(utterances)
                val completed = pipeline.awaitCompletion(TIMEOUT_MS)
                val wallMs = SystemClock.elapsedRealtime() - wallStartMs

                val underruns = player.underrunCount
                val reports = pipeline.reports
                val audioMs = reports.sumOf { it.frames.toLong() } * 1000L / engine.sampleRate
                val maxGapMs = reports.maxOfOrNull { it.gapMs } ?: 0L
                val log = reportLines(engine, reports, wallMs, audioMs, maxGapMs, underruns)
                log.forEach { Log.i(TAG, it) }
                writeReport(STRESS_REPORT_NAME, log)

                assertTrue("awaitCompletion agotó ${TIMEOUT_MS}ms sin terminar", completed)
                assertEquals("Frases sintetizadas distintas de las pedidas", utterances.size, reports.size)
                assertGapIfPreconditionObservable(engine, reports)
            } finally {
                pipeline.stop()
            }
        }
    }

    private fun configIn(voiceDir: File) = TtsConfig(
        modelPath = File(voiceDir, MODEL_NAME),
        tokensPath = File(voiceDir, TOKENS_NAME),
        espeakDataDir = File(voiceDir, ESPEAK_DIR),
    )

    private fun utterance(index: Int, text: String) = Utterance(
        text = text,
        chapterIndex = 0,
        paragraphIndex = index,
        charStart = 0,
        charEnd = text.length,
    )

    /**
     * El prefetch sólo es real si la frase siguiente ya estaba sintetizada
     * cuando el escritor la necesitó: una implementación secuencial (sintetizar
     * y escribir en el mismo hilo) tendría `readyAheadMs` ≈ 0 en todas.
     */
    private fun assertPrefetchOverlap(reports: List<UtteranceReport>) {
        val following = reports.drop(1)
        val prefetched = following.count { it.readyAheadMs >= PREFETCH_MIN_MS }
        assertTrue(
            "Sólo $prefetched/${following.size} frases estuvieron en cola " +
                "≥${PREFETCH_MIN_MS}ms (ready_ahead_ms=" +
                following.joinToString { it.readyAheadMs.toString() } + ")",
            prefetched >= following.size - PREFETCH_SLACK,
        )
    }

    /**
     * Sólo exige hueco si era físicamente observable: la síntesis de la frase
     * larga (2ª) tuvo que superar el audio del arranque corto (1ª) que cubría
     * el buffer. Si no, no hay defecto que detectar y se conserva el log ya
     * volcado por el escenario, sin fallar el test.
     */
    private fun assertGapIfPreconditionObservable(
        engine: TtsEngine,
        reports: List<UtteranceReport>,
    ) {
        val arranqueAudioMs = reports[0].frames.toLong() * 1000L / engine.sampleRate
        val sintesisLargaMs = reports[1].synthMs
        if (sintesisLargaMs <= arranqueAudioMs) {
            Log.i(
                TAG,
                "Hueco no exigible: síntesis=${sintesisLargaMs}ms ≤ " +
                    "audio de arranque=${arranqueAudioMs}ms; escenario sólo registrado",
            )
            return
        }
        assertTrue(
            "La síntesis de la frase larga (${sintesisLargaMs}ms) superó el audio " +
                "del arranque (${arranqueAudioMs}ms) y no se midió hueco: " +
                "gaps=${reports.map { it.gapMs }}",
            reports.drop(1).any { it.gapMs > 0 },
        )
        assertTrue(
            "Con el AudioTrack seco (síntesis=${sintesisLargaMs}ms > arranque=" +
                "${arranqueAudioMs}ms) debía registrarse al menos un underrun: " +
                "underruns=${reports.map { it.underruns }}",
            reports.any { it.underruns >= 1 },
        )
    }

    private fun awaitReports(pipeline: SpeechPipeline, count: Int): Boolean {
        val deadline = SystemClock.elapsedRealtime() + STOP_SETUP_TIMEOUT_MS
        while (pipeline.reports.size < count && SystemClock.elapsedRealtime() < deadline) {
            SystemClock.sleep(POLL_INTERVAL_MS)
        }
        return pipeline.reports.size >= count
    }

    private fun reportLines(
        engine: TtsEngine,
        reports: List<UtteranceReport>,
        wallMs: Long,
        audioMs: Long,
        maxGapMs: Long,
        underruns: Int,
    ): List<String> = buildList {
        add(
            "SpeechPipelineTest | dispositivo=${Build.MODEL} | " +
                "sampleRate=${engine.sampleRate} | frases=${reports.size}",
        )
        reports.forEach { add(it.logLine) }
        val following = reports.drop(1)
        add(
            String.format(
                Locale.US,
                "TOTAL wall_ms=%d audio_ms=%d rtf=%.3f max_gap_ms=%d underruns=%d " +
                    "synth_total_ms=%d max_synth_ms=%d prefetched=%d/%d",
                wallMs,
                audioMs,
                wallMs.toDouble() / audioMs,
                maxGapMs,
                underruns,
                reports.sumOf { it.synthMs },
                reports.maxOfOrNull { it.synthMs } ?: 0L,
                following.count { it.readyAheadMs >= PREFETCH_MIN_MS },
                following.size,
            ),
        )
    }

    private fun writeReport(name: String, lines: List<String>) {
        val dir = context.getExternalFilesDir(null) ?: context.filesDir
        val reportFile = File(dir, name)
        reportFile.parentFile?.mkdirs()
        reportFile.writeText(lines.joinToString("\n") + "\n")
        Log.i(TAG, "Informe del pipeline escrito en ${reportFile.absolutePath}")
    }

    private fun elapsed(block: () -> Unit): Long {
        val startMs = SystemClock.elapsedRealtime()
        block()
        return SystemClock.elapsedRealtime() - startMs
    }

    private companion object {
        const val TAG = "SpeechPipelineTest"
        const val REPORT_NAME = "speech-pipeline-report.txt"
        const val STRESS_REPORT_NAME = "speech-pipeline-stress-report.txt"
        const val TIMEOUT_MS = 180_000L
        const val STOP_TIMEOUT_MS = 2_000L
        const val STOP_SETUP_TIMEOUT_MS = 30_000L
        const val BLOCK_SETTLE_MS = 200L
        const val POLL_INTERVAL_MS = 10L
        const val MAX_GAP_MS = 250L
        const val PREFETCH_MIN_MS = 250L
        const val PREFETCH_SLACK = 1

        val SENTENCES = listOf(
            "En un lugar de la Mancha, de cuyo nombre no quiero acordarme, no ha mucho tiempo que vivía un hidalgo de los de lanza en astillero.",
            "La libertad, Sancho, es uno de los más preciosos dones que a los hombres dieron los cielos.",
            "El que lee mucho y anda mucho, ve mucho y sabe mucho.",
            "Confía en el tiempo, que suele dar dulces salidas a muchas amargas dificultades.",
            "Aún no sé si canto o cuento, pero siempre digo la verdad.",
            "Las cosas de palacio van despacio, y conviene tener paciencia.",
            "No hay mal que por bien no venga, decía mi abuela con mucha sabiduría.",
            "Caminante, no hay camino: se hace camino al andar.",
            "La primavera llegó temprano este año y los almendros florecieron en febrero.",
            "El ruido del agua del río acompañaba nuestras conversaciones al atardecer.",
            "Cuando el sol se pone tras la sierra, el valle se llena de una luz dorada.",
            "Los libros son espejos: sólo se ve en ellos lo que uno ya lleva dentro.",
            "Aprender a escuchar es más difícil que aprender a hablar con elocuencia.",
            "En mitad del camino, el viajero se detuvo a contemplar el horizonte.",
            "Las estrellas brillaban con fuerza aquella noche de verano sin luna.",
            "Un buen amigo vale más que todos los tesoros que puedas imaginar.",
            "La paciencia es un árbol de raíz amarga pero de frutos muy dulces.",
            "Recordar es volver a vivir, pero también es aceptar lo que ya pasó.",
            "El silencio de la biblioteca se rompió con el crujido de una página.",
            "Mañana será otro día y tendremos tiempo de arreglar lo que hoy quedó pendiente.",
        )

        val STOP_SENTENCES = SENTENCES.take(3)

        val STRESS_SENTENCES = listOf(
            "Sí.",
            "${SENTENCES[0]} ${SENTENCES[1]}",
        )
    }
}
