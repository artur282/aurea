package com.artur282.aurea.diagnostico

import android.content.Context
import com.artur282.aurea.core.metrics.ConversionMetric
import com.artur282.aurea.core.metrics.ConversionMetricsJson
import java.io.File
import java.io.FileOutputStream
import java.io.RandomAccessFile

/**
 * Persistencia local de las métricas de conversión en
 * `filesDir/metrics/conversion.jsonl`: una línea JSON por capítulo, sin Room y
 * sin migraciones.
 *
 * [append] y [load] son bloqueantes; el llamador los ejecuta en un dispatcher
 * de disco. El append se serializa con un cerrojo de proceso para que dos
 * workers no puedan entremezclar una línea, y [load] usa el mismo cerrojo para
 * no leer una línea a medio escribir.
 */
class ConversionMetricsRepository(private val file: File) {

    /** Añade [metric] como una línea nueva; crea la carpeta si falta. */
    fun append(metric: ConversionMetric) {
        synchronized(WRITE_LOCK) {
            file.parentFile?.mkdirs()
            FileOutputStream(file, true).use { output ->
                if (file.length() > 0 && !endsWithNewline()) {
                    output.write(NEWLINE)
                }
                output.write(ConversionMetricsJson.encode(metric).toByteArray(Charsets.UTF_8))
                output.write(NEWLINE)
                output.flush()
            }
        }
    }

    /**
     * Las métricas válidas del archivo, en el orden en que se escribieron. Un
     * archivo inexistente devuelve lista vacía; las líneas corruptas se
     * descartan una a una.
     */
    fun load(): List<ConversionMetric> {
        if (!file.isFile) return emptyList()
        val text = synchronized(WRITE_LOCK) { file.readText(Charsets.UTF_8) }
        return ConversionMetricsJson.decodeLines(text)
    }

    /**
     * `true` si el último byte es un salto de línea. Un archivo truncado a
     * mitad de línea no se pega a la métrica siguiente: se separa con un salto
     * y la línea rota queda descartada al leer.
     */
    private fun endsWithNewline(): Boolean =
        RandomAccessFile(file, "r").use { input ->
            input.seek(input.length() - 1)
            input.read() == '\n'.code
        }

    companion object {
        /** Nombre del archivo dentro de `filesDir/metrics/`. */
        const val FILE_NAME = "conversion.jsonl"

        private const val DIRECTORY = "metrics"
        private const val NEWLINE = '\n'.code
        private val WRITE_LOCK = Any()

        /** `filesDir/metrics/conversion.jsonl` del proceso. */
        fun metricsFile(context: Context): File =
            File(File(context.filesDir, DIRECTORY), FILE_NAME)

        /** Repositorio sobre el archivo de métricas de [context]. */
        fun forContext(context: Context): ConversionMetricsRepository =
            ConversionMetricsRepository(metricsFile(context))
    }
}
