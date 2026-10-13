package com.artur282.audilibros.core.text

/**
 * Normaliza un texto para lectura en voz alta: espacios, guiones de final de
 * línea, números, fechas, porcentajes, símbolos, abreviaturas y diccionario de
 * pronunciación, en ese orden.
 *
 * Es determinista y no depende del idioma del sistema.
 */
object TextNormalizer {

    private const val SOFT_HYPHEN = "\u00AD"

    /**
     * Cualquier hueco Unicode (incluye NBSP `\u00A0` y el espacio fino
     * `\u202F` de los EPUB) más el ancho cero `\u200B`.
     */
    private val UNICODE_WHITESPACE = Regex("[\\s\\p{Z}\\u200B]+")

    /** Palabra cortada al final de línea: `comen-\nzó` → `comenzó`. */
    private val HYPHENATED_LINE_BREAK = Regex("([a-záéíóúüñ])-\\s*\\n\\s*([a-záéíóúüñ])")

    /** Fecha `dd/mm/aaaa` o `dd-mm-aaaa` con el mismo separador dos veces. */
    private val DATE = Regex(
        "(?<![\\p{L}\\d])(\\d{1,2})([/-])(\\d{1,2})\\2(\\d{4})(?![\\p{L}\\d])",
    )

    /**
     * Porcentaje pegado o con espacio: `25%`, `25 %`, `1.000 %`. La guarda final
     * evita que `25%abc` acabe en `veinticinco por cientoabc`.
     */
    private val PERCENT = Regex(
        "(?<![\\p{L}\\d])(\\d{1,3}(?:[. ]\\d{3})+(?:,\\d+)?|\\d+(?:,\\d+)?)\\s*%(?![\\p{L}\\d])",
    )

    /**
     * Número escrito con dígitos: millares con punto o con espacio (`1.000`,
     * `40 000`), decimales con coma (`3,5`), decimales con punto (`3.5`, que se
     * leen como coma decimal) o enteros sueltos. Los millares se prueban antes
     * para que el punto de `1.000` no se confunda con un separador decimal.
     */
    private val NUMBER = Regex(
        "(?<![\\p{L}\\d])(" +
            "\\d{1,3}(?:[. ]\\d{3})+(?:,\\d+)?" +
            "|\\d+,\\d+" +
            "|\\d+\\.\\d+" +
            "|\\d+" +
            ")(?![\\p{L}\\d])",
    )

    /** Símbolo de moneda pegado delante del número: `$25` → `25 $`. */
    private val CURRENCY_PREFIX = Regex("([€$])\\s*(\\d+(?:[.,]\\d+)?)")

    /** Símbolo de moneda pegado detrás del número: `25€` → `25 €`. */
    private val CURRENCY_SUFFIX = Regex("(\\d)\\s*([€$])")

    /** Ampersand con o sin espacios alrededor: `Tom&Jerry` → `Tom y Jerry`. */
    private val AMPERSAND = Regex("\\s*&\\s*")

    private val MONTHS = listOf(
        "enero", "febrero", "marzo", "abril", "mayo", "junio",
        "julio", "agosto", "septiembre", "octubre", "noviembre", "diciembre",
    )

    /** Abreviaturas más largas primero, para que ninguna tape a otra. */
    private val ABBREVIATIONS = linkedMapOf(
        "EE. UU." to "Estados Unidos",
        "p. ej." to "por ejemplo",
        "Srta." to "señorita",
        "Sra." to "señora",
        "Sr." to "señor",
        "Dra." to "doctora",
        "Dr." to "doctor",
        "Prof." to "profesor",
        "etc." to "etcétera",
        "pág." to "página",
        "núm." to "número",
        "cap." to "capítulo",
        "art." to "artículo",
        "aprox." to "aproximadamente",
        "Ud." to "usted",
        "Vd." to "usted",
    )

    private val ABBREVIATION_PATTERNS: List<Pair<Regex, String>> =
        ABBREVIATIONS.map { (abbreviation, expansion) ->
            Regex("(?<![\\p{L}])" + Regex.escape(abbreviation)) to expansion
        }

    /**
     * Devuelve [text] normalizado. El [dictionary] se aplica al final, sobre el
     * texto que ya salió de las demás reglas.
     */
    fun normalize(
        text: String,
        dictionary: PronunciationDictionary = PronunciationDictionary.EMPTY,
    ): String = dictionary.apply(applyRules(text))

    private fun applyRules(text: String): String {
        val collapsed = normalizeWhitespace(text)
        val dated = replaceDates(collapsed)
        val percentage = replacePercentages(dated)
        val currency = separateCurrencies(percentage)
        val numbered = replaceNumbers(currency)
        val symbolized = replaceSymbols(numbered)
        return replaceAbbreviations(symbolized)
    }

    private fun normalizeWhitespace(text: String): String =
        text.replace(SOFT_HYPHEN, "")
            .replace(HYPHENATED_LINE_BREAK, "$1$2")
            .replace(UNICODE_WHITESPACE, " ")
            .trim()

    private fun replaceDates(text: String): String =
        DATE.replace(text) { match ->
            val day = match.groupValues[1].toInt()
            val month = match.groupValues[3].toInt()
            val year = match.groupValues[4].toLong()
            val monthName = MONTHS.getOrNull(month - 1)
            val dayWords = SpanishNumbers.toWords(day.toLong())
            val yearWords = SpanishNumbers.toWords(year)
            if (day !in 1..31 || monthName == null || year == 0L ||
                dayWords == null || yearWords == null
            ) {
                match.value
            } else {
                "$dayWords de $monthName de $yearWords"
            }
        }

    private fun replacePercentages(text: String): String =
        PERCENT.replace(text) { match ->
            val words = SpanishNumbers.tokenToWords(match.groupValues[1])
            if (words == null) match.value else "$words por ciento"
        }

    /**
     * Separa el símbolo de moneda del número que lleva pegado, antes de que las
     * reglas de números conviertan cada parte por su lado: `$25` → `25 $`.
     */
    private fun separateCurrencies(text: String): String =
        CURRENCY_SUFFIX.replace(CURRENCY_PREFIX.replace(text, "$2 $1"), "$1 $2")

    private fun replaceNumbers(text: String): String =
        NUMBER.replace(text) { match ->
            SpanishNumbers.tokenToWords(match.groupValues[1]) ?: match.value
        }

    private fun replaceSymbols(text: String): String = text
        .replace("€", "euros")
        .replace("$", "dólares")
        .replace(AMPERSAND, " y ")

    private fun replaceAbbreviations(text: String): String =
        ABBREVIATION_PATTERNS.fold(text) { result, (pattern, expansion) ->
            pattern.replace(result, expansion)
        }
}
