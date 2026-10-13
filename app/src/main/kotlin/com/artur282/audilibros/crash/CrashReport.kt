package com.artur282.audilibros.crash

import java.io.PrintWriter
import java.io.StringWriter
import java.time.Instant

/**
 * Contexto de la app en el momento del cierre, ya resuelto por el llamador
 * para que el formato sea puro y testeable en JVM.
 */
data class CrashContext(
    val timestampMillis: Long,
    val appVersion: String,
    val device: String,
    val apiLevel: Int,
    val threadName: String,
)

/**
 * Formato y nombre de los informes de cierre inesperado. No toca Android:
 * `CrashReportTest` lo prueba en JVM y [CrashRecorder] lo escribe en
 * `filesDir/crashes/crash-<timestamp>.txt`.
 */
object CrashReport {

    /** Nombre del fichero para [timestampMillis]: `crash-<millis>.txt`. */
    fun fileName(timestampMillis: Long): String = "crash-$timestampMillis.txt"

    /**
     * Informe legible: contexto, excepción con todas sus causas y traza, y una
     * cola acotada de logcat si el llamador la aporta.
     */
    fun format(context: CrashContext, error: Throwable, logTail: String? = null): String =
        buildString {
            appendLine("timestamp: ${context.timestampMillis} (${Instant.ofEpochMilli(context.timestampMillis)})")
            appendLine("app: ${context.appVersion}")
            appendLine("device: ${context.device} (API ${context.apiLevel})")
            appendLine("thread: ${context.threadName}")
            appendLine("exception: ${error::class.java.name}")
            appendLine("stackTrace:")
            append(formatStackTrace(error))
            if (!logTail.isNullOrBlank()) {
                appendLine()
                appendLine("--- logcat (cola acotada) ---")
                appendLine(logTail.trim())
            }
        }

    private fun formatStackTrace(error: Throwable): String {
        val writer = StringWriter()
        error.printStackTrace(PrintWriter(writer))
        return writer.toString()
    }
}
