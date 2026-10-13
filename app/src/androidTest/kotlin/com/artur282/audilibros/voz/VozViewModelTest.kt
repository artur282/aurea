package com.artur282.audilibros.voz

import android.app.Application
import android.util.Log
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.artur282.audilibros.tts.VoiceFiles
import java.io.File
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Prueba instrumentada del flujo real de la pantalla: resolver la voz de
 * desarrollo, cargar el motor, leer el párrafo del Quijote con el pipeline de
 * la fase 1 y comprobar el resumen (frases, huecos y underruns).
 *
 * La voz se provisiona en el media dir propio (legible sin permisos, sin
 * `adb root`); si no está, el test se salta con la receta exacta:
 *
 * ```bash
 * export MSYS_NO_PATHCONV=1
 * adb shell mkdir -p /sdcard/Android/media/com.artur282.audilibros/voices
 * adb push "<carpeta-local-de-la-voz>" \
 *   /sdcard/Android/media/com.artur282.audilibros/voices/
 * ```
 */
@RunWith(AndroidJUnit4::class)
class VozViewModelTest {

    private val application: Application =
        InstrumentationRegistry.getInstrumentation().targetContext.applicationContext as Application

    private val viewModelStore = ViewModelStore()

    @After
    fun cerrarMotor() {
        viewModelStore.clear()
    }

    @Test
    fun cargaLaVozYLeeElParrafoSinUnderrunsNiErrores() {
        asumirVozProvisionada()

        val viewModel = ViewModelProvider(
            viewModelStore,
            viewModelFactory { initializer { VozViewModel(application) } },
        )[VozViewModel::class.java]
        val listo = esperarEstado(viewModel, MOTOR_TIMEOUT_MS) { it is UiState.Listo }
        assertTrue("No se llegó a «voz lista»: $listo", listo is UiState.Listo)

        viewModel.leer()

        val terminado = esperarEstado(viewModel, LECTURA_TIMEOUT_MS) {
            it is UiState.Terminado || it is UiState.Error
        }
        assertTrue("La lectura no terminó bien: $terminado", terminado is UiState.Terminado)
        terminado as UiState.Terminado
        assertTrue(
            "Se esperaban al menos $MIN_FRASES frases sintetizadas y hubo ${terminado.frases}",
            terminado.frases >= MIN_FRASES,
        )
        assertTrue(
            "La lectura produjo ${terminado.audioMs} ms de audio; el criterio exige " +
                "al menos $MIN_AUDIO_MS ms",
            terminado.audioMs >= MIN_AUDIO_MS,
        )
        assertTrue(
            "Hueco máximo ${terminado.maxGapMs} ms ≥ $MAX_GAP_MS ms",
            terminado.maxGapMs < MAX_GAP_MS,
        )
        assertEquals("Underruns detectados durante la lectura", 0, terminado.underruns)
        Log.i(
            TAG,
            "Voz OK: frases=${terminado.frases} audio_ms=${terminado.audioMs} " +
                "max_gap_ms=${terminado.maxGapMs} underruns=${terminado.underruns}",
        )
    }

    private fun asumirVozProvisionada() {
        val roots = buildList {
            add(File(application.filesDir, VOICES_DIR))
            application.getExternalMediaDirs().forEach { add(File(it, VOICES_DIR)) }
        }
        assumeTrue(recetaDeProvision(roots), roots.any { VoiceFiles.findIn(it) != null })
    }

    private fun recetaDeProvision(roots: List<File>): String =
        "No hay ninguna voz con las 3 piezas (.onnx + tokens.txt + espeak-ng-data/) " +
            "en ninguna de estas raíces:\n${roots.joinToString("\n") { it.absolutePath }}\n" +
            "Provisiona desde el PC:\n" +
            "  export MSYS_NO_PATHCONV=1\n" +
            "  adb shell mkdir -p /sdcard/Android/media/${application.packageName}/$VOICES_DIR\n" +
            "  adb push \"<carpeta-local-de-la-voz>\" " +
            "/sdcard/Android/media/${application.packageName}/$VOICES_DIR/"

    private fun esperarEstado(
        viewModel: VozViewModel,
        timeoutMs: Long,
        predicado: (UiState) -> Boolean,
    ): UiState {
        val deadline = System.currentTimeMillis() + timeoutMs
        while (System.currentTimeMillis() < deadline) {
            val estado = viewModel.estado.value.takeIf { predicado(it) }
            if (estado != null) return estado
            Thread.sleep(POLL_MS)
        }
        throw AssertionError("Tiempo agotado esperando estado; actual: ${viewModel.estado.value}")
    }

    private companion object {
        const val TAG = "VozViewModelTest"
        const val VOICES_DIR = "voices"

        /** El párrafo produce 10 frases; el test exige al menos 8. */
        const val MIN_FRASES = 8

        /** Criterio de la fase 2: una pulsación de «Leer» > 60 s de audio. */
        const val MIN_AUDIO_MS = 60_000L
        const val MAX_GAP_MS = 250L
        const val MOTOR_TIMEOUT_MS = 180_000L
        const val LECTURA_TIMEOUT_MS = 300_000L
        const val POLL_MS = 250L
    }
}
