package com.artur282.aurea.diagnostico

import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/** Texto único para un dato que no existe (memoria nativa no expuesta, etc.). */
internal const val SIN_DATO = "—"

private const val BYTES_PER_MB = 1024L * 1024L
private val FORMATO_FECHA: DateTimeFormatter = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm")

/**
 * Duración con la precisión que importa en diagnóstico: milisegundos para
 * conversiones muy cortas, segundos con un decimal para el resto y minutos u
 * horas para capítulos largos.
 */
internal fun duracionDeConversion(ms: Long): String {
    if (ms < 0) return SIN_DATO
    if (ms < 1_000) return "$ms ms"
    if (ms < 60_000) return String.format(Locale.US, "%.1f s", ms / 1_000.0)
    val totalSegundos = ms / 1_000
    val horas = totalSegundos / 3_600
    val minutos = totalSegundos % 3_600 / 60
    return if (horas > 0) {
        String.format(Locale.US, "%d h %02d min", horas, minutos)
    } else {
        String.format(Locale.US, "%d min %02d s", minutos, totalSegundos % 60)
    }
}

/** RTF con tres decimales; [SIN_DATO] si el valor no es finito. */
internal fun rtfLegible(rtf: Double): String =
    if (rtf.isFinite()) String.format(Locale.US, "%.3f", rtf) else SIN_DATO

/** Bytes en MB enteros; [SIN_DATO] si la lectura nativa no existe (-1). */
internal fun memoriaDeBytes(bytes: Long): String =
    if (bytes < 0) SIN_DATO else "${bytes / BYTES_PER_MB} MB"

/** Fecha y hora local de un instante epoch: `05/12/2026 14:33`. */
internal fun fechaHoraLegible(ms: Long, zona: ZoneId = ZoneId.systemDefault()): String =
    FORMATO_FECHA.format(Instant.ofEpochMilli(ms).atZone(zona))
