package com.artur282.audilibros.tts

import android.content.Context
import android.os.Build
import android.os.SystemClock
import android.util.Log
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import java.io.File
import java.util.Locale
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Sintetiza frases reales (dominio público, estilo corpus) con la voz
 * `es_ES-davefx-medium` y mide el RTF (wallMs / audioMs) por frase.
 *
 * El informe completo queda en `filesDir/tts-rtf-report.txt` y en Logcat.
 *
 * La voz se resuelve/provisiona con [VoiceProvisioning]; sin voz el test se
 * **salta** con las instrucciones exactas de push.
 */
@RunWith(AndroidJUnit4::class)
class TtsEngineTest {

    private val context: Context = InstrumentationRegistry.getInstrumentation().targetContext
    private val voiceProvisioning = VoiceProvisioning()

    @Test
    fun sintetizaFrasesRealesYMideElRtf() {
        val voiceDir = voiceProvisioning.resolveOrSkip()
        val config = configIn(voiceDir)
        val report = mutableListOf(
            "TtsEngineTest | dispositivo=${Build.MODEL} | paquete=${context.packageName}",
            "voz=${voiceDir.absolutePath}",
        )
        val outcomes = mutableListOf<Outcome>()

        TtsEngine(config).use { engine ->
            report += "sampleRate=${engine.sampleRate}"
            Log.i(TAG, "sampleRate=${engine.sampleRate}")
            SENTENCES.forEachIndexed { index, sentence ->
                val outcome = synthesizeAndMeasure(engine, index + 1, sentence)
                outcomes += outcome
                Log.i(TAG, outcome.reportLine)
                report += outcome.reportLine
                assertTrue(
                    "La frase ${index + 1} no produjo muestras de audio",
                    outcome.samples > 0,
                )
                assertTrue(
                    "La frase ${index + 1} devolvió sampleRate=${outcome.sampleRate}",
                    outcome.sampleRate > 0,
                )
            }
        }

        val measured = outcomes.map { it.rtf }.filter { !it.isNaN() }
        if (measured.isNotEmpty()) {
            report += String.format(Locale.US, "rtf_medio=%.3f", measured.average())
        }
        val reportFile = File(context.filesDir, REPORT_NAME)
        reportFile.writeText(report.joinToString("\n") + "\n")
        Log.i(TAG, "Informe RTF escrito en ${reportFile.absolutePath}")
    }

    @Test
    fun cerrarElMotorEsIdempotenteYSintetizarDespuesFalla() {
        val voiceDir = voiceProvisioning.resolveOrSkip()
        val engine = TtsEngine(configIn(voiceDir))

        engine.close()
        engine.close()

        assertThrows(IllegalStateException::class.java) { engine.synthesize("Hola") }
    }

    private fun configIn(voiceDir: File) = TtsConfig(
        modelPath = File(voiceDir, MODEL_NAME),
        tokensPath = File(voiceDir, TOKENS_NAME),
        espeakDataDir = File(voiceDir, ESPEAK_DIR),
    )

    private fun synthesizeAndMeasure(engine: TtsEngine, index: Int, sentence: String): Outcome {
        val startMs = SystemClock.elapsedRealtime()
        val audio = engine.synthesize(sentence)
        val wallMs = SystemClock.elapsedRealtime() - startMs
        val audioMs = if (audio.sampleRate > 0) {
            audio.samples.size * 1000L / audio.sampleRate
        } else {
            0L
        }
        val rtf = if (audioMs > 0) wallMs.toDouble() / audioMs else Double.NaN
        val line = String.format(
            Locale.US,
            "frase=%d | chars=%d | muestras=%d | sampleRate=%d | audioMs=%d | wallMs=%d | rtf=%.3f",
            index,
            sentence.length,
            audio.samples.size,
            audio.sampleRate,
            audioMs,
            wallMs,
            rtf,
        )
        return Outcome(
            samples = audio.samples.size,
            sampleRate = audio.sampleRate,
            rtf = rtf,
            reportLine = line,
        )
    }

    private data class Outcome(
        val samples: Int,
        val sampleRate: Int,
        val rtf: Double,
        val reportLine: String,
    )

    private companion object {
        const val TAG = "TtsEngineTest"
        const val REPORT_NAME = "tts-rtf-report.txt"

        val SENTENCES = listOf(
            "En un lugar de la Mancha, de cuyo nombre no quiero acordarme, " +
                "no ha mucho tiempo que vivía un hidalgo de los de lanza en astillero, " +
                "adarga antigua, rocín flaco y galgo corredor.",
            "La libertad, Sancho, es uno de los más preciosos dones que a los " +
                "hombres dieron los cielos.",
            "El que lee mucho y anda mucho, ve mucho y sabe mucho.",
        )
    }
}
