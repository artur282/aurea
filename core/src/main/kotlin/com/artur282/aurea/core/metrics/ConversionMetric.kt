package com.artur282.aurea.core.metrics

import com.artur282.aurea.core.json.JsonLigero
import com.artur282.aurea.core.json.JsonValor
import com.artur282.aurea.core.json.comoEntero
import com.artur282.aurea.core.json.comoLargo
import com.artur282.aurea.core.json.comoObjeto
import com.artur282.aurea.core.json.comoTexto

/**
 * Métrica de una conversión de capítulo: una línea de
 * `filesDir/metrics/conversion.jsonl`.
 *
 * [chapterIndex] es 0-based, como en el resto de la app. [rtf] es
 * `wallMs / audioMs` y se persiste tal cual se midió; [heapPeakBytes] y
 * [nativePeakBytes] son los máximos observados durante la síntesis
 * ([nativePeakBytes] vale [NATIVE_UNKNOWN] si el sistema no expone la memoria
 * nativa). [voice] es el id efectivo de la voz (`paquete:sid`).
 *
 * [synthMs], [encodeMs] y [engineMs] desglosan el tiempo de pared: síntesis
 * (suma de las invocaciones; con paralelismo puede superar [wallMs]),
 * codificación y construcción del motor. Son opcionales para seguir leyendo
 * líneas escritas antes de que existieran.
 */
data class ConversionMetric(
    val bookId: String,
    val chapterIndex: Int,
    val timestampMs: Long,
    val wallMs: Long,
    val audioMs: Long,
    val rtf: Double,
    val heapPeakBytes: Long,
    val nativePeakBytes: Long,
    val voice: String,
    val synthMs: Long? = null,
    val encodeMs: Long? = null,
    val engineMs: Long? = null,
) {
    companion object {
        /** Centinela de "el sistema no expuso la memoria nativa". */
        const val NATIVE_UNKNOWN = -1L
    }
}

/** La muestra de benchmark que describe esta conversión. */
fun ConversionMetric.toBenchmarkSample(): BenchmarkSample =
    BenchmarkSample(wallMs = wallMs, audioMs = audioMs)

/**
 * Serialización de [ConversionMetric] como una sola línea JSON, y lectura
 * tolerante línea a línea: una línea corrupta o incompleta se descarta sin
 * invalidar el resto del archivo. Los campos desconocidos se ignoran para que
 * el formato pueda crecer sin romper archivos viejos.
 */
object ConversionMetricsJson {

    /** La métrica como JSON compacto, sin salto de línea. */
    fun encode(metric: ConversionMetric): String = buildString {
        append('{')
        append("\"bookId\":").appendJsonString(metric.bookId)
        append(",\"chapterIndex\":").append(metric.chapterIndex)
        append(",\"timestampMs\":").append(metric.timestampMs)
        append(",\"wallMs\":").append(metric.wallMs)
        append(",\"audioMs\":").append(metric.audioMs)
        append(",\"rtf\":").appendJsonNumber(metric.rtf)
        append(",\"heapPeakBytes\":").append(metric.heapPeakBytes)
        append(",\"nativePeakBytes\":").append(metric.nativePeakBytes)
        append(",\"voice\":").appendJsonString(metric.voice)
        metric.synthMs?.let { append(",\"synthMs\":").append(it) }
        metric.encodeMs?.let { append(",\"encodeMs\":").append(it) }
        metric.engineMs?.let { append(",\"engineMs\":").append(it) }
        append('}')
    }

    /** La métrica de [line], o `null` si la línea no es una métrica válida. */
    fun decode(line: String): ConversionMetric? {
        val objeto = runCatching { JsonLigero.parse(line).comoObjeto() }.getOrNull() ?: return null
        val bookId = objeto["bookId"].comoTexto()?.takeIf { it.isNotBlank() } ?: return null
        val chapterIndex = objeto["chapterIndex"].comoEntero()?.takeIf { it >= 0 } ?: return null
        val timestampMs = objeto["timestampMs"].comoLargo() ?: return null
        val wallMs = objeto["wallMs"].comoLargo()?.takeIf { it >= 0 } ?: return null
        val audioMs = objeto["audioMs"].comoLargo()?.takeIf { it > 0 } ?: return null
        val rtf = (objeto["rtf"] as? JsonValor.Numero)?.valor
            ?.takeIf { it.isFinite() && it >= 0 } ?: return null
        val heapPeakBytes = objeto["heapPeakBytes"].comoLargo()?.takeIf { it >= 0 } ?: return null
        val nativePeakBytes = objeto["nativePeakBytes"].comoLargo()
            ?.takeIf { it >= ConversionMetric.NATIVE_UNKNOWN } ?: return null
        val voice = objeto["voice"].comoTexto() ?: return null
        val synthMs = objeto["synthMs"].comoLargo()?.takeIf { it >= 0 }
        val encodeMs = objeto["encodeMs"].comoLargo()?.takeIf { it >= 0 }
        val engineMs = objeto["engineMs"].comoLargo()?.takeIf { it >= 0 }
        return ConversionMetric(
            bookId = bookId,
            chapterIndex = chapterIndex,
            timestampMs = timestampMs,
            wallMs = wallMs,
            audioMs = audioMs,
            rtf = rtf,
            heapPeakBytes = heapPeakBytes,
            nativePeakBytes = nativePeakBytes,
            voice = voice,
            synthMs = synthMs,
            encodeMs = encodeMs,
            engineMs = engineMs,
        )
    }

    /**
     * Las métricas válidas de un texto JSONL: una por línea, en el orden del
     * archivo. Las líneas vacías y las corruptas se saltan en silencio.
     */
    fun decodeLines(text: String): List<ConversionMetric> =
        text.lineSequence()
            .mapNotNull { line -> line.trim().takeIf { it.isNotEmpty() }?.let(::decode) }
            .toList()
}

private fun StringBuilder.appendJsonNumber(value: Double): StringBuilder =
    append(if (value.isFinite()) value.toString() else "0.0")

/**
 * Añade [value] como cadena JSON: comillas, barra invertida y los controles
 * con escape corto (`\b \f \n \r \t`) o `\u00XX` en mayúsculas. El resto de
 * caracteres, acentos incluidos, se emite tal cual (UTF-8).
 */
private fun StringBuilder.appendJsonString(value: String): StringBuilder {
    append('"')
    for (char in value) {
        when (char) {
            '"' -> append("\\\"")
            '\\' -> append("\\\\")
            '\b' -> append("\\b")
            '\u000C' -> append("\\f")
            '\n' -> append("\\n")
            '\r' -> append("\\r")
            '\t' -> append("\\t")
            else -> if (char < ' ') {
                append("\\u").append(hex4(char))
            } else {
                append(char)
            }
        }
    }
    append('"')
    return this
}

private fun hex4(char: Char): String =
    char.code.toString(16).padStart(4, '0').uppercase()
