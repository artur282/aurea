package com.artur282.aurea.diagnostico

import com.artur282.aurea.core.metrics.BenchmarkCalculator
import com.artur282.aurea.core.metrics.ConversionMetric
import com.artur282.aurea.core.metrics.toBenchmarkSample
import java.time.ZoneId

/**
 * Exportación Markdown del diagnóstico: agregados y una fila por capítulo, en
 * el orden recibido. Es pura (sin Android) para probarla en JVM; el SAF de la
 * pantalla sólo escribe el texto que devuelve [render].
 */
internal object DiagnosticoMarkdown {

    /** El documento completo; [zona] y [generadoEnMs] son inyectables en tests. */
    fun render(
        metricas: List<ConversionMetric>,
        generadoEnMs: Long,
        zona: ZoneId = ZoneId.systemDefault(),
    ): String {
        val resumen = BenchmarkCalculator.summarize(metricas.map { it.toBenchmarkSample() })
        val sinDatos = resumen.count == 0
        val heapPico = metricas.maxOfOrNull { it.heapPeakBytes }
        val nativoPico = metricas.map { it.nativePeakBytes }.filter { it >= 0 }.maxOrNull()
        return buildString {
            appendLine("# Diagnóstico de conversión")
            appendLine()
            appendLine(
                "Generado el ${fechaHoraLegible(generadoEnMs, zona)} · " +
                    "${metricas.size} capítulo(s) medido(s)",
            )
            appendLine()
            appendLine("## Agregados")
            appendLine()
            appendLine("| Métrica | Valor |")
            appendLine("|---|---|")
            appendLine("| RTF medio | ${if (sinDatos) SIN_DATO else rtfLegible(resumen.meanRtf)} |")
            appendLine("| Mejor RTF | ${if (sinDatos) SIN_DATO else rtfLegible(resumen.minRtf)} |")
            appendLine("| Peor RTF | ${if (sinDatos) SIN_DATO else rtfLegible(resumen.maxRtf)} |")
            appendLine("| Audio total | ${if (sinDatos) SIN_DATO else duracionDeConversion(resumen.totalAudioMs)} |")
            appendLine("| Pared total | ${if (sinDatos) SIN_DATO else duracionDeConversion(resumen.totalWallMs)} |")
            appendLine("| Síntesis total | ${totalDe(metricas) { it.synthMs }} |")
            appendLine("| Codificación total | ${totalDe(metricas) { it.encodeMs }} |")
            appendLine("| Motor (construcción) | ${totalDe(metricas) { it.engineMs }} |")
            appendLine("| Heap pico | ${heapPico?.let(::memoriaDeBytes) ?: SIN_DATO} |")
            appendLine("| Nativo pico | ${nativoPico?.let(::memoriaDeBytes) ?: SIN_DATO} |")
            appendLine("| Capítulos medidos | ${resumen.count} |")
            appendLine()
            if (metricas.isEmpty()) {
                appendLine("Sin métricas de conversión todavía.")
                return@buildString
            }
            appendLine("## Por capítulo")
            appendLine()
            appendLine("| Libro | Capítulo | Voz | RTF | Pared | Audio | Heap pico | Nativo pico | Fecha |")
            appendLine("|---|---:|---|---:|---:|---:|---:|---:|---|")
            metricas.forEach { metrica ->
                appendLine(
                    "| ${celda(metrica.bookId)} | ${metrica.chapterIndex + 1} | " +
                        "${celda(metrica.voice)} | ${rtfLegible(metrica.rtf)} | " +
                        "${duracionDeConversion(metrica.wallMs)} | " +
                        "${duracionDeConversion(metrica.audioMs)} | " +
                        "${memoriaDeBytes(metrica.heapPeakBytes)} | " +
                        "${memoriaDeBytes(metrica.nativePeakBytes)} | " +
                        "${fechaHoraLegible(metrica.timestampMs, zona)} |",
                )
            }
        }
    }

    /**
     * Suma de un tiempo opcional de las métricas, o [SIN_DATO] si ninguna lo
     * trae (líneas escritas antes de que existiera el desglose).
     */
    private fun totalDe(
        metricas: List<ConversionMetric>,
        campo: (ConversionMetric) -> Long?,
    ): String {
        val valores = metricas.mapNotNull(campo)
        return if (valores.isEmpty()) SIN_DATO else duracionDeConversion(valores.sum())
    }

    /** Texto seguro dentro de una celda de tabla: sin saltos y con `|` escapado. */
    private fun celda(texto: String): String =
        texto.replace("\r", " ").replace("\n", " ").replace("|", "\\|")
}
