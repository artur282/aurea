package com.artur282.audilibros.core.text

/**
 * Convierte números a palabras en castellano.
 *
 * Cubre de 0 a 999.999.999; por encima de ese rango [toWords] devuelve `null`
 * para que quien llama deje el número tal cual.
 *
 * Limitación conocida: la apócope (`un`, `veintiún`) solo se aplica delante de
 * `mil` y `millón`. Ante un sustantivo se deja la forma plena (`21 años` →
 * «veintiuno años»), porque la forma correcta (`veintiún años`, `veintiuna
 * casas`) depende del género y número del sustantivo siguiente, que esta
 * función no recibe.
 */
internal object SpanishNumbers {

    private const val MAX_SUPPORTED = 999_999_999L

    private val UNITS = listOf(
        "cero", "uno", "dos", "tres", "cuatro",
        "cinco", "seis", "siete", "ocho", "nueve",
    )

    private val TEENS = listOf(
        "diez", "once", "doce", "trece", "catorce", "quince",
        "dieciséis", "diecisiete", "dieciocho", "diecinueve",
    )

    private val TWENTIES = listOf(
        "veinte", "veintiuno", "veintidós", "veintitrés", "veinticuatro",
        "veinticinco", "veintiséis", "veintisiete", "veintiocho", "veintinueve",
    )

    private val TENS = listOf(
        "treinta", "cuarenta", "cincuenta", "sesenta",
        "setenta", "ochenta", "noventa",
    )

    private val HUNDREDS = listOf(
        "", "ciento", "doscientos", "trescientos", "cuatrocientos",
        "quinientos", "seiscientos", "setecientos", "ochocientos", "novecientos",
    )

    /** Millar bien formado con puntos: `1.000`, `1.234.567`. */
    private val THOUSANDS = Regex("\\d{1,3}(?:\\.\\d{3})+")

    /** Convierte [value] a palabras, o `null` si está fuera del rango soportado. */
    fun toWords(value: Long): String? {
        if (value !in 0..MAX_SUPPORTED) return null
        return buildWords(value)
    }

    /**
     * Convierte un token numérico ya recortado por el normalizador (`1.000`,
     * `1 000`, `40 000`, `3,5`, `3.5`) a palabras, o `null` si no es válido. Los
     * decimales se leen dígito a dígito: `3,5` → `tres coma cinco`. El punto que
     * no separa millares también es decimal: `3.5` → `tres coma cinco`.
     */
    fun tokenToWords(token: String): String? {
        val separatorIndex = decimalSeparatorIndex(token)
        val integerToken = if (separatorIndex == null) token else token.take(separatorIndex)
        val integerValue = integerToken
            .replace(".", "")
            .replace(" ", "")
            .toLongOrNull() ?: return null
        val integerWords = toWords(integerValue) ?: return null
        if (separatorIndex == null) return integerWords
        val decimalWords = decimalToWords(token.substring(separatorIndex + 1)) ?: return null
        return "$integerWords coma $decimalWords"
    }

    /**
     * Índice del separador decimal del token, o `null` si es un entero. La coma
     * siempre separa; un punto solo cuando no forma un millar (`1.000`).
     */
    private fun decimalSeparatorIndex(token: String): Int? {
        val commaIndex = token.indexOf(',')
        if (commaIndex >= 0) return commaIndex
        if (!token.contains('.')) return null
        if (THOUSANDS.matches(token)) return null
        return token.indexOf('.')
    }

    private fun buildWords(value: Long): String {
        val millions = (value / 1_000_000).toInt()
        val thousands = ((value / 1_000) % 1_000).toInt()
        val units = (value % 1_000).toInt()

        val parts = mutableListOf<String>()
        if (millions > 0) parts += millionsWord(millions)
        if (thousands > 0) parts += thousandsWord(thousands)
        if (units > 0 || parts.isEmpty()) parts += underThousand(units, apocope = false)
        return parts.joinToString(" ")
    }

    private fun millionsWord(millions: Int): String =
        if (millions == 1) "un millón"
        else "${underThousand(millions, apocope = true)} millones"

    private fun thousandsWord(thousands: Int): String =
        if (thousands == 1) "mil"
        else "${underThousand(thousands, apocope = true)} mil"

    private fun underThousand(value: Int, apocope: Boolean): String = when {
        value <= 9 -> unitWord(value, apocope)
        value <= 19 -> TEENS[value - 10]
        value == 21 && apocope -> "veintiún"
        value <= 29 -> TWENTIES[value - 20]
        value < 100 -> tensWord(value, apocope)
        value == 100 -> "cien"
        value < 200 -> "ciento ${underThousand(value - 100, apocope)}"
        else -> hundredsWord(value, apocope)
    }

    private fun unitWord(value: Int, apocope: Boolean): String =
        if (value == 1 && apocope) "un" else UNITS[value]

    private fun tensWord(value: Int, apocope: Boolean): String {
        val tens = TENS[value / 10 - 3]
        val units = value % 10
        return if (units == 0) tens
        else "$tens y ${underThousand(units, apocope)}"
    }

    private fun hundredsWord(value: Int, apocope: Boolean): String {
        val rest = value % 100
        return if (rest == 0) HUNDREDS[value / 100]
        else "${HUNDREDS[value / 100]} ${underThousand(rest, apocope)}"
    }

    private fun decimalToWords(decimalPart: String): String? {
        if (decimalPart.isEmpty() || !decimalPart.all(Char::isDigit)) return null
        return decimalPart.map { UNITS[it - '0'] }.joinToString(" ")
    }
}
