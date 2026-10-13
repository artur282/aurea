package com.artur282.audilibros.core.model

/**
 * Mapa texto ↔ tiempo de un capítulo convertido (ARQUITECTURA.md §9).
 *
 * Lo escribe `:tts` al convertir y lo consume el read-along: las [utterances]
 * van en orden de lectura con sus milisegundos acumulados y sus offsets dentro
 * de `ExtractedChapter.text`, de modo que la UI reconstruye el párrafo y pinta
 * la frase activa sin duplicar el texto.
 *
 * El JSON se escribe a mano ([toJson]) para que `:core` siga siendo JVM puro
 * sin dependencias nuevas; el formato es un contrato verificado carácter a
 * carácter en [ChapterSidecarTest].
 */
data class ChapterSidecar(
    val chapter: Int,
    val durationMs: Long,
    val voice: String,
    val utterances: List<SidecarUtterance>,
) {

    /**
     * Serializa al esquema exacto de ARQUITECTURA.md §9: campos en orden
     * (`chapter`, `durationMs`, `voice`, `utterances`), enteros sin decimales,
     * UTF-8 tal cual y escapado JSON correcto. Sin salto de línea final.
     */
    fun toJson(): String = buildString {
        append("{\n")
        append("  \"chapter\": ").append(chapter).append(",\n")
        append("  \"durationMs\": ").append(durationMs).append(",\n")
        append("  \"voice\": ").appendJsonString(voice).append(",\n")
        append("  \"utterances\": [")
        utterances.forEachIndexed { position, utterance ->
            append(if (position == 0) "\n" else ",\n")
            utterance.appendJson(this)
        }
        append(if (utterances.isEmpty()) "]" else "\n  ]")
        append("\n}")
    }
}

/**
 * Una frase dentro del [ChapterSidecar]: [index] es su posición en el capítulo,
 * [paragraphIndex] su párrafo, [startMs]/[endMs] su tramo de audio y
 * [charStart]/[charEnd] su hueco en el texto del capítulo.
 */
data class SidecarUtterance(
    val index: Int,
    val paragraphIndex: Int,
    val startMs: Long,
    val endMs: Long,
    val text: String,
    val charStart: Int,
    val charEnd: Int,
)

private fun SidecarUtterance.appendJson(output: StringBuilder) {
    output.append("    {\n")
    output.append("      \"i\": ").append(index).append(",\n")
    output.append("      \"para\": ").append(paragraphIndex).append(",\n")
    output.append("      \"startMs\": ").append(startMs).append(",\n")
    output.append("      \"endMs\": ").append(endMs).append(",\n")
    output.append("      \"text\": ").appendJsonString(text).append(",\n")
    output.append("      \"charStart\": ").append(charStart).append(",\n")
    output.append("      \"charEnd\": ").append(charEnd).append("\n")
    output.append("    }")
}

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
