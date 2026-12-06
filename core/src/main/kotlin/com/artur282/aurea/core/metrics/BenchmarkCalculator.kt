package com.artur282.aurea.core.metrics

/**
 * Una conversión medida: [wallMs] es el tiempo de pared que tardó el capítulo y
 * [audioMs] la duración del audio resultante.
 */
data class BenchmarkSample(
    val wallMs: Long,
    val audioMs: Long,
)

/**
 * Agregados de una tanda de muestras. Las muestras sin audio válido
 * (`audioMs <= 0`) o con tiempo negativo no cuentan porque no tienen RTF; el
 * [count] y los totales describen exactamente el conjunto que sí contó.
 */
data class BenchmarkSummary(
    val count: Int = 0,
    val meanRtf: Double = 0.0,
    val minRtf: Double = 0.0,
    val maxRtf: Double = 0.0,
    val totalWallMs: Long = 0,
    val totalAudioMs: Long = 0,
)

/**
 * Cálculo puro del RTF (*Real Time Factor*): cuánto tiempo de pared cuesta cada
 * milisegundo de audio. `rtf < 1` significa que la síntesis va más rápido que
 * la reproducción en tiempo real; `rtf > 1` que va más lenta.
 *
 * Vive en `:core` porque es aritmética sin Android y se prueba en JVM.
 */
object BenchmarkCalculator {

    /**
     * `wallMs / audioMs`, o `null` si la muestra no tiene audio
     * (`audioMs <= 0`) o el tiempo de pared es negativo.
     */
    fun rtf(wallMs: Long, audioMs: Long): Double? =
        if (wallMs < 0 || audioMs <= 0) null else wallMs.toDouble() / audioMs

    /**
     * Agrega [samples]: media aritmética del RTF por muestra, mínimo, máximo y
     * totales de pared y audio. Sin muestras válidas devuelve
     * [BenchmarkSummary] en ceros.
     */
    fun summarize(samples: Iterable<BenchmarkSample>): BenchmarkSummary {
        var count = 0
        var sumRtf = 0.0
        var minRtf = Double.POSITIVE_INFINITY
        var maxRtf = Double.NEGATIVE_INFINITY
        var totalWallMs = 0L
        var totalAudioMs = 0L
        samples.forEach { sample ->
            val sampleRtf = rtf(sample.wallMs, sample.audioMs) ?: return@forEach
            count++
            sumRtf += sampleRtf
            if (sampleRtf < minRtf) minRtf = sampleRtf
            if (sampleRtf > maxRtf) maxRtf = sampleRtf
            totalWallMs += sample.wallMs
            totalAudioMs += sample.audioMs
        }
        return if (count == 0) {
            BenchmarkSummary()
        } else {
            BenchmarkSummary(
                count = count,
                meanRtf = sumRtf / count,
                minRtf = minRtf,
                maxRtf = maxRtf,
                totalWallMs = totalWallMs,
                totalAudioMs = totalAudioMs,
            )
        }
    }
}
