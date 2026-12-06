package com.artur282.aurea.conversion

import android.os.Debug

/**
 * Lectura barata de la memoria del proceso para correlacionar futuros cierres
 * con el momento en que arranca cada capítulo. El informe de la investigación
 * (2026-09-13) midió PSS ~482 MB con el nativo del motor TTS dominando
 * (~278 MB): estos números, con el log del capítulo, permiten ver si una
 * conversión concreta disparó el crecimiento.
 *
 * Durante la conversión [Reading] se toma al arrancar y tras cada frase
 * ([MemoryPeaks]); no hay un hilo muestreador: el pico es el máximo observado
 * en esos puntos, suficiente para comparar capítulos entre sí sin sumar
 * trabajo al proceso.
 */
internal object MemoryProbe {

    /** Una lectura puntual: heap Java usado y nativo asignado (-1 si no se sabe). */
    data class Reading(
        val heapUsedBytes: Long,
        val nativeBytes: Long,
    )

    /** Resumen del proceso actual, con la parte nativa si el sistema la da. */
    fun summary(): String {
        val reading = read()
        return describe(
            usedBytes = reading.heapUsedBytes,
            maxBytes = Runtime.getRuntime().maxMemory(),
            nativeBytes = reading.nativeBytes,
        )
    }

    /** Lectura puntual del heap Java usado y la memoria nativa asignada. */
    fun read(): Reading {
        val runtime = Runtime.getRuntime()
        return Reading(
            heapUsedBytes = runtime.totalMemory() - runtime.freeMemory(),
            nativeBytes = runCatching { Debug.getNativeHeapAllocatedSize() }.getOrDefault(UNKNOWN),
        )
    }

    /** Formato puro del resumen, probado en JVM. */
    fun describe(usedBytes: Long, maxBytes: Long, nativeBytes: Long): String {
        val heap = "heap ${usedBytes / BYTES_PER_MB}/${maxBytes / BYTES_PER_MB} MB"
        return if (nativeBytes < 0) "$heap, nativo no disponible" else "$heap, nativo ${nativeBytes / BYTES_PER_MB} MB"
    }

    /** Centinela de "el sistema no expone la memoria nativa". */
    const val UNKNOWN = -1L

    private const val BYTES_PER_MB = 1024 * 1024
}

/**
 * Máximo observado de cada medida durante una conversión. [nativePeakBytes]
 * queda en [MemoryProbe.UNKNOWN] si el sistema nunca expuso la memoria nativa;
 * una lectura desconocida posterior no borra un pico ya conocido.
 */
internal data class MemoryPeaks(
    val heapPeakBytes: Long = 0,
    val nativePeakBytes: Long = MemoryProbe.UNKNOWN,
) {

    /** Incorpora [reading] conservando el máximo de cada medida. */
    fun track(reading: MemoryProbe.Reading): MemoryPeaks = copy(
        heapPeakBytes = maxOf(heapPeakBytes, reading.heapUsedBytes),
        nativePeakBytes = if (reading.nativeBytes < 0) {
            nativePeakBytes
        } else {
            maxOf(nativePeakBytes, reading.nativeBytes)
        },
    )
}
