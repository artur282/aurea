package com.artur282.aurea.core.markdown

/**
 * Una cita lista para exportar: su capítulo, el instante del audio y, cuando
 * el índice del capítulo estaba disponible, el texto de la frase. [note] es
 * la nota personal del marcador, opcional. [chapterTitle] puede ser `null`
 * (capítulo sin título propio) y entonces el documento usa sólo el número.
 */
data class QuoteEntry(
    val chapterIndex: Int,
    val chapterTitle: String?,
    val positionMs: Long,
    val quote: String?,
    val note: String?,
)

/**
 * Constructor del Markdown de citas de un libro (exportación de marcadores).
 *
 * El documento abre con el título del libro y agrupa las citas por capítulo,
 * en orden de lectura: capítulo y, dentro, tiempo ascendente. Cada cita lleva
 * el tiempo `mm:ss`, la frase entre comillas y la nota; cuando la frase no se
 * pudo resolver conserva el tiempo y la nota, y cuando no hay nota conserva la
 * cita. Es JVM puro y determinista: los mismos datos producen el mismo texto.
 */
object QuotesMarkdown {

    /** Título de reserva cuando el libro no trae uno. */
    private const val UNTITLED_BOOK = "Libro sin título"

    private const val MS_PER_SECOND = 1_000L
    private const val SECONDS_PER_MINUTE = 60L

    /** Arma el documento completo; [entries] puede venir vacío. */
    fun build(bookTitle: String, entries: List<QuoteEntry>): String = buildString {
        append("# Citas de ").append(bookTitle.singleLine() ?: UNTITLED_BOOK).append("\n\n")
        if (entries.isEmpty()) {
            append("_No hay citas para exportar._\n")
            return@buildString
        }
        val ordered = entries.sortedWith(
            compareBy<QuoteEntry> { entry -> entry.chapterIndex }
                .thenBy { entry -> entry.positionMs },
        )
        var currentChapter: Int? = null
        for (entry in ordered) {
            if (entry.chapterIndex != currentChapter) {
                if (currentChapter != null) append('\n')
                append("## ").append(chapterLabel(entry)).append("\n\n")
                currentChapter = entry.chapterIndex
            }
            append("- **").append(timestamp(entry.positionMs)).append("**")
            entry.quote.singleLine()?.let { quote ->
                append(" — «").append(quote).append('»')
            }
            append('\n')
            entry.note.singleLine()?.let { note ->
                append("  _Nota: ").append(note).append("_\n")
            }
        }
    }

    private fun chapterLabel(entry: QuoteEntry): String {
        val number = "Capítulo ${entry.chapterIndex + 1}"
        val title = entry.chapterTitle.singleLine() ?: return number
        return "$number — $title"
    }

    private fun timestamp(positionMs: Long): String {
        val totalSeconds = positionMs.coerceAtLeast(0L) / MS_PER_SECOND
        val minutes = totalSeconds / SECONDS_PER_MINUTE
        val seconds = totalSeconds % SECONDS_PER_MINUTE
        return "%02d:%02d".format(minutes, seconds)
    }
}

/** Colapsa los espacios (saltos de línea incluidos); `null` si queda vacío. */
private fun String?.singleLine(): String? =
    this?.trim()?.replace(WHITESPACE, " ")?.ifEmpty { null }

private val WHITESPACE = Regex("\\s+")
