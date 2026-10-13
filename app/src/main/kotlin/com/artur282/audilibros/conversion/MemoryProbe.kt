package com.artur282.audilibros.conversion

import android.os.Debug

/**
 * Lectura barata de la memoria del proceso para correlacionar futuros cierres
 * con el momento en que arranca cada capítulo. El informe de la investigación
 * (2026-09-13) midió PSS ~482 MB con el nativo del motor TTS dominando
 * (~278 MB): estos números, con el log del capítulo, permiten ver si una
 * conversión concreta disparó el crecimiento.
 */
internal object MemoryProbe {

    /** Resumen del proceso actual, con la parte nativa si el sistema la da. */
    fun summary(): String {
        val runtime = Runtime.getRuntime()
        val nativeBytes = runCatching { Debug.getNativeHeapAllocatedSize() }.getOrDefault(UNKNOWN)
        return describe(
            usedBytes = runtime.totalMemory() - runtime.freeMemory(),
            maxBytes = runtime.maxMemory(),
            nativeBytes = nativeBytes,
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
