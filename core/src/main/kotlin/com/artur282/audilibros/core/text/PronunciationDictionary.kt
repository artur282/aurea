package com.artur282.audilibros.core.text

/**
 * Diccionario de pronunciación: pares de patrón y reemplazo que se aplican en
 * orden sobre el texto ya normalizado, para corregir pronunciaciones concretas
 * sin tocar el resto de reglas.
 */
class PronunciationDictionary(
    private val replacements: List<Pair<Regex, String>>,
) {

    /** Aplica todas las sustituciones en el orden en que se construyó. */
    fun apply(text: String): String =
        replacements.fold(text) { result, (pattern, replacement) ->
            pattern.replace(result, Regex.escapeReplacement(replacement))
        }

    companion object {
        /** Diccionario sin sustituciones. */
        val EMPTY = PronunciationDictionary(emptyList())

        /** Construye el diccionario a partir de reglas ya validadas por el códec. */
        fun of(rules: List<PronunciationRule>): PronunciationDictionary =
            PronunciationDictionary(rules.map { rule -> Regex(rule.pattern) to rule.replacement })
    }
}
