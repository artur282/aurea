package com.artur282.audilibros.core.text

/**
 * Una frase con su posición en el texto original: [text] es exactamente
 * `origen.substring(start, end)`, con [end] exclusivo y sin espacios en los
 * extremos.
 */
data class SentenceRange(val text: String, val start: Int, val end: Int)

/**
 * Corta un texto en frases.
 *
 * PROVISIONAL (fase 0): implementa las reglas que ya se conocen del corpus real
 * (42 EPUB + 9 PDF en español) para que el resto del esqueleto tenga algo
 * verdadero que consumir. La fase 1 lo endurece contra el corpus completo y con
 * tests masivos (PLAN.md, fase 1).
 *
 * Reglas cubiertas:
 *  - Abreviaturas tras las que un punto NO cierra frase: `Sr.`, `Dra.`, `etc.`,
 *    `p. ej.`, `EE. UU.`, `cap.`, `pág.`…
 *  - Iniciales de nombre: `J. R. R. Tolkien`.
 *  - Decimales y millares con punto: `3.5`, `1.000`.
 *  - Diálogo con raya y comillas de cierre: `«Vete.»`.
 *  - Una frase que continúa en minúscula no se corta (`…Fin. y sigue`).
 *
 * No usa `android.icu.text.BreakIterator` a propósito: ese tipo no existe en la
 * JVM pura, y este módulo tiene que testearse en el PC.
 */
object SentenceSegmenter {

    private const val TERMINATORS = ".!?…"
    private const val CLOSERS = "»”’\"')]"

    /** Palabras que, seguidas de punto, no cierran frase. En minúsculas y sin tilde final. */
    private val ABBREVIATIONS = setOf(
        // tratamiento
        "sr", "sra", "srta", "dr", "dra", "prof", "profa", "gral", "ud", "vd",
        "d", "dna", "excmo", "ilmo",
        // referencia
        "cap", "art", "num", "núm", "pág", "pag", "vol", "ed", "sig", "aprox",
        "vs", "izq", "der",
        // OJO: "etc", "p" y "ej" NO van aquí, y es deliberado. Cuando van
        // seguidas de minúscula ya las protege la regla de minúsculas de más
        // abajo ("... etc. y otras cosas"), pero cuando van seguidas de
        // mayúscula SÍ cierran frase ("... pan, leche, etc. Luego volvió.").
        // Meterlas aquí se come el corte en el caso más común.
        // horas y siglas de varias palabras
        "a", "m", "s", "ee", "uu", "aa", "ss",
    )

    /**
     * Devuelve las frases del texto, ya recortadas y sin cadenas vacías.
     * Si el texto no tiene puntuación de cierre, devuelve el texto entero como
     * una sola frase.
     */
    fun split(text: String): List<String> = splitWithRanges(text).map { it.text }

    /**
     * Devuelve las frases del texto con su posición en el original, ya recortadas
     * y sin cadenas vacías. Si el texto no tiene puntuación de cierre, devuelve el
     * texto entero como un solo rango.
     */
    fun splitWithRanges(text: String): List<SentenceRange> {
        val sentences = mutableListOf<SentenceRange>()
        val current = StringBuilder()
        var currentStart = 0
        var i = 0

        while (i < text.length) {
            val c = text[i]
            if (current.isEmpty()) currentStart = i
            current.append(c)

            if (c !in TERMINATORS) {
                i++
                continue
            }

            // Traga terminadores y comillas de cierre consecutivos: "¡Vete!»"
            var j = i + 1
            while (j < text.length && (text[j] in TERMINATORS || text[j] in CLOSERS)) {
                current.append(text[j])
                j++
            }

            if (isSentenceEnd(text, i, j)) {
                addSentence(sentences, current, currentStart)
                current.setLength(0)
            }
            i = j
        }

        addSentence(sentences, current, currentStart)
        return sentences
    }

    /** Añade el contenido de [buffer] recortado a [sentences], si no está en blanco. */
    private fun addSentence(
        sentences: MutableList<SentenceRange>,
        buffer: StringBuilder,
        bufferStart: Int,
    ) {
        if (buffer.isBlank()) return
        val raw = buffer.toString()
        val leading = raw.length - raw.trimStart().length
        val trimmed = raw.trim()
        val start = bufferStart + leading
        sentences += SentenceRange(trimmed, start, start + trimmed.length)
    }

    /** ¿El terminador en [dotIndex] cierra de verdad una frase? */
    private fun isSentenceEnd(text: String, dotIndex: Int, afterTerminator: Int): Boolean {
        var k = afterTerminator
        while (k < text.length && text[k].isWhitespace()) k++

        if (k >= text.length) return true                      // fin del texto
        val next = text[k]
        if (next.isLowerCase()) return false                   // "…fin. y sigue"
        if (next == ',' || next == ';' || next == ':' || next == ')') return false

        return if (text[dotIndex] == '.') !isNonBreakingDot(text, dotIndex) else true
    }

    /** ¿Este punto es de decimal, de millar, de abreviatura o de inicial? */
    private fun isNonBreakingDot(text: String, dotIndex: Int): Boolean {
        // 3.5 / 1.000 → dígito a los dos lados
        if (dotIndex > 0 && dotIndex + 1 < text.length &&
            text[dotIndex - 1].isDigit() && text[dotIndex + 1].isDigit()
        ) {
            return true
        }

        // Palabra anterior: "Sr." -> "sr" ; "J." -> "j" (una sola letra = inicial)
        var start = dotIndex
        while (start > 0 && (text[start - 1].isLetter() || text[start - 1] == '.')) start--
        val word = text.substring(start, dotIndex).lowercase().trim('.')

        if (word.isEmpty()) return false
        if (word.length == 1) return true
        return word in ABBREVIATIONS
    }
}
