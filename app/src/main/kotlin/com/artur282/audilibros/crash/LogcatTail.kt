package com.artur282.audilibros.crash

import java.util.concurrent.TimeUnit

/**
 * Cola acotada de logcat para el informe de cierre: `logcat -d -t <líneas>` en
 * modo `threadtime` (el proceso sólo puede leer sus propios logs sin permiso
 * especial). Best-effort: si el binario no existe, tarda más de [TIMEOUT_MS] o
 * falla, devuelve `null` y el informe sale sin cola.
 */
internal object LogcatTail {

    fun capture(): String? = runCatching {
        val process = ProcessBuilder(
            "logcat",
            "-d",
            "-t",
            MAX_LINES.toString(),
            "-v",
            "threadtime",
        )
            .redirectErrorStream(true)
            .start()
        if (!process.waitFor(TIMEOUT_MS, TimeUnit.MILLISECONDS)) {
            process.destroyForcibly()
            return@runCatching null
        }
        process.inputStream.bufferedReader().use { reader -> reader.readText() }
            .take(MAX_CHARS)
            .trim()
            .takeIf { it.isNotEmpty() }
    }.getOrNull()

    private const val MAX_LINES = 200
    private const val MAX_CHARS = 32 * 1024
    private const val TIMEOUT_MS = 1_000L
}
