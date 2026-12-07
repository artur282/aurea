package com.artur282.aurea.tts.audio

/**
 * Frecuencias de entrada que admite Opus y elección de la más conveniente para
 * un motor concreto.
 *
 * **Por qué:** codificar siempre a 48000 Hz obliga a remuestrear voces de
 * 16000/22050 Hz y convierte en PCM el triple de muestras de las necesarias.
 * Elegir la frecuencia de Opus más chica que cubra la del motor evita el
 * remuestreo por completo en las voces de 16 kHz y lo reduce a la mitad en las
 * de 22050 Hz. Puro y sin Android para probarlo en JVM.
 */
internal object OpusRates {

    /** Frecuencias de entrada válidas de Opus, de menor a mayor. */
    val SAMPLE_RATES: IntArray = intArrayOf(8_000, 12_000, 16_000, 24_000, 48_000)

    /** Frecuencia máxima (y respaldo) de Opus. */
    const val MAX_SAMPLE_RATE = 48_000

    /**
     * Menor frecuencia de Opus que no baja de [engineSampleRate]. Un motor de
     * 22050 Hz usa 24000 (evita el diezmado a 48000); uno de 16000, 16000.
     */
    fun preferredFor(engineSampleRate: Int): Int =
        SAMPLE_RATES.firstOrNull { it >= engineSampleRate } ?: MAX_SAMPLE_RATE
}
