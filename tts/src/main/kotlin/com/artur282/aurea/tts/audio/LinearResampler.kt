package com.artur282.aurea.tts.audio

/**
 * Remuestreador mono por interpolación lineal, JVM puro.
 *
 * **Por qué existe:** Opus sólo admite 8/12/16/24/48 kHz y los motores Piper
 * entregan PCM a 16000 o 22050 Hz. El encoder pide la frecuencia de Opus más
 * cercana (16000, 24000 o 48000); cuando no coincide, este remuestreador
 * adapta el PCM.
 *
 * **Coste asumido:** la interpolación lineal no lleva filtro antialias, así que
 * la energía por encima de ~11 kHz (Nyquist original) se pliega; en voz hablada
 * esa banda apenas pesa y el oído no lo nota, a cambio de un lazo O(n) sin
 * dependencias. Si en el S23 se oyera siseo, el siguiente paso sería un
 * resampleo polifásico, no tocar el formato.
 */
internal object LinearResampler {

    /**
     * Devuelve `samples` a [targetRate]. Con la misma frecuencia (o una entrada
     * vacía) devuelve la señal original sin copiarla.
     */
    fun resample(samples: FloatArray, sourceRate: Int, targetRate: Int): FloatArray {
        require(sourceRate > 0) { "sourceRate debe ser positivo: $sourceRate" }
        require(targetRate > 0) { "targetRate debe ser positivo: $targetRate" }
        if (samples.isEmpty() || sourceRate == targetRate) return samples

        val outputFrames = (samples.size.toLong() * targetRate / sourceRate).toInt()
        val sourceStep = sourceRate.toDouble() / targetRate
        return FloatArray(outputFrames) { index ->
            interpolateAt(samples, index * sourceStep)
        }
    }

    private fun interpolateAt(samples: FloatArray, position: Double): Float {
        val leftIndex = position.toInt()
        val rightIndex = if (leftIndex + 1 < samples.size) leftIndex + 1 else leftIndex
        val fraction = (position - leftIndex).toFloat()
        return samples[leftIndex] + (samples[rightIndex] - samples[leftIndex]) * fraction
    }
}
