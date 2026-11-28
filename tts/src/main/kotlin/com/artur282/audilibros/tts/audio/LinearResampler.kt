package com.artur282.audilibros.tts.audio

/**
 * Remuestreador mono por interpolación lineal, JVM puro.
 *
 * **Por qué existe:** el pipeline fija 48000 Hz para Opus; Kokoro entrega PCM
 * a 24000 Hz (Piper entregaba 22050 Hz, frecuencia no válida para Opus). El
 * remuestreo mantiene un único formato de salida para Opus y el AAC de reserva.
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
