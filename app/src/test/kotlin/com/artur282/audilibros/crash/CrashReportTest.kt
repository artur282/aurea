package com.artur282.audilibros.crash

import java.time.Instant
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Contrato del informe de cierre: nombre de fichero estable (para localizarlo
 * en `filesDir/crashes`), cabecera con contexto y traza completa con causas,
 * y cola de logcat opcional.
 */
class CrashReportTest {

    @Test
    fun `el nombre del informe usa el instante en milisegundos`() {
        assertEquals("crash-1757786400123.txt", CrashReport.fileName(1757786400123L))
    }

    @Test
    fun `dos instantes distintos no comparten fichero`() {
        assertNotEquals(CrashReport.fileName(1L), CrashReport.fileName(2L))
    }

    @Test
    fun `el informe incluye contexto traza y causas`() {
        val instante = Instant.parse("2026-09-13T18:00:00Z").toEpochMilli()
        val error = IllegalStateException("boom del capítulo", RuntimeException("causa raíz"))
        val contexto = CrashContext(
            timestampMillis = instante,
            appVersion = "0.1.0 (1)",
            device = "samsung SM-S911U",
            apiLevel = 36,
            threadName = "main",
        )

        val informe = CrashReport.format(contexto, error)

        assertTrue(informe.contains(instante.toString()))
        assertTrue(informe.contains("2026-09-13T18:00:00Z"))
        assertTrue(informe.contains("0.1.0 (1)"))
        assertTrue(informe.contains("samsung SM-S911U"))
        assertTrue(informe.contains("API 36"))
        assertTrue(informe.contains("main"))
        assertTrue(informe.contains("java.lang.IllegalStateException"))
        assertTrue(informe.contains("boom del capítulo"))
        assertTrue(informe.contains("Caused by: java.lang.RuntimeException"))
        assertTrue(informe.contains("causa raíz"))
        assertTrue(informe.contains("CrashReportTest"))
    }

    @Test
    fun `la cola de logcat se añade con marca y sólo si hay contenido`() {
        val contexto = CrashContext(0L, "0.1.0 (1)", "test", 36, "main")

        val conCola = CrashReport.format(contexto, RuntimeException("x"), "09-13 I/Audilibros: hola")
        assertTrue(conCola.contains(LOG_TAIL_HEADER))
        assertTrue(conCola.contains("hola"))

        assertFalse(CrashReport.format(contexto, RuntimeException("x")).contains(LOG_TAIL_HEADER))
        assertFalse(CrashReport.format(contexto, RuntimeException("x"), "   ").contains(LOG_TAIL_HEADER))
    }

    private companion object {
        /**
         * La traza de la excepción de prueba incluye el nombre de este método
         * («logcat»), así que la ausencia de cola se comprueba por su marca.
         */
        const val LOG_TAIL_HEADER = "--- logcat (cola acotada) ---"
    }
}
