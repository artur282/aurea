package com.artur282.audilibros.crash

import android.content.Context
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import java.io.File
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Cierre real en un hilo de prueba: el informe acaba en
 * `filesDir/crashes/crash-<timestamp>.txt` **y** en la misma ruta relativa de
 * `getExternalFilesDir("crashes")`, con el hilo, la marca y la versión, y el
 * manejador anterior se ejecuta (la excepción no se traga).
 *
 * El fichero externo se queda a propósito para poder extraerlo de un release
 * no depurable con
 * `adb pull /sdcard/Android/data/com.artur282.audilibros/files/crashes/<fichero>`.
 */
@RunWith(AndroidJUnit4::class)
class CrashRecorderDeviceTest {

    private val context: Context = InstrumentationRegistry.getInstrumentation().targetContext

    @Test
    fun unHiloQueRevientaDejaElInformeEnLaCarpetaInternaYEnLaExterna() {
        val crashes = File(context.filesDir, CRASHES_DIR)
        val externos = requireNotNull(context.getExternalFilesDir(CRASHES_DIR)) {
            "El dispositivo de prueba no publica almacenamiento externo"
        }
        listOf(crashes, externos).forEach { directorio ->
            directorio.mkdirs()
            directorio.listFiles().orEmpty().forEach { it.delete() }
        }
        val delegated = CountDownLatch(1)
        val marker = "cierre-de-prueba-${System.currentTimeMillis()}"
        val recorder = CrashRecorder(
            crashesDirs = crashDestinations(crashes, externos),
            contextFactory = { timestamp, threadName ->
                CrashContext(timestamp, "0.1.0 (1)", "dispositivo-de-prueba", 36, threadName)
            },
            previous = Thread.UncaughtExceptionHandler { _, _ -> delegated.countDown() },
        )

        val thread = Thread({ throw IllegalStateException(marker) }, THREAD_NAME)
        thread.setUncaughtExceptionHandler(recorder)
        thread.start()
        thread.join(JOIN_TIMEOUT_MS)

        assertTrue("El manejador anterior no se ejecutó", delegated.await(1, TimeUnit.SECONDS))
        val report = crashes.listFiles()!!
            .single { it.name.startsWith(PREFIX) && it.name.endsWith(SUFFIX) }
        val content = report.readText()
        assertTrue("No está la marca del cierre: $content", content.contains(marker))
        assertTrue("No está el hilo del cierre", content.contains(THREAD_NAME))
        assertTrue("No está la versión de la app", content.contains("0.1.0 (1)"))
        assertTrue("El nombre no sigue el patrón: ${report.name}", report.name.matches(NAME_REGEX))

        val copiaExterna = File(externos, report.name)
        assertTrue("No se escribió la copia externa ${copiaExterna.absolutePath}", copiaExterna.isFile)
        assertEquals(content, copiaExterna.readText())
    }

    @Test
    fun laAppInstalaSuManejadorGlobalAlArrancar() {
        val handler = Thread.getDefaultUncaughtExceptionHandler()

        assertNotNull("AudilibrosApp no instaló el manejador global de cierres", handler)
        assertEquals("CrashRecorder", handler!!::class.java.simpleName)
    }

    private companion object {
        const val CRASHES_DIR = "crashes"
        const val PREFIX = "crash-"
        const val SUFFIX = ".txt"
        const val THREAD_NAME = "hilo-de-prueba-crash"
        const val JOIN_TIMEOUT_MS = 5_000L
        val NAME_REGEX = Regex("""crash-\d+\.txt""")
    }
}
