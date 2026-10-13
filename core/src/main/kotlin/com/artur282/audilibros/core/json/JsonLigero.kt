package com.artur282.audilibros.core.json

/**
 * Error de sintaxis o de estructura del JSON: siempre lleva el motivo y la
 * línea y columna donde se encontró, para poder diagnosticar la respuesta
 * original que lo provocó.
 */
class JsonFormatException(message: String) : IllegalArgumentException(message)

/**
 * Valor JSON genérico: la representación mínima que necesitan los parsers de
 * las APIs (Gutendex, Hugging Face y los sidecars). Los objetos conservan el
 * orden de las claves del documento.
 */
sealed interface JsonValor {

    data class Objeto(val campos: Map<String, JsonValor>) : JsonValor {
        operator fun get(clave: String): JsonValor? = campos[clave]
    }

    data class Lista(val elementos: List<JsonValor>) : JsonValor

    data class Texto(val valor: String) : JsonValor

    data class Numero(val valor: Double) : JsonValor

    data class Booleano(val valor: Boolean) : JsonValor

    data object Nulo : JsonValor
}

/** El valor como objeto, o `null` si no lo es. */
fun JsonValor?.comoObjeto(): JsonValor.Objeto? = this as? JsonValor.Objeto

/** Los elementos de una lista; lista vacía si el valor no es una lista. */
fun JsonValor?.comoLista(): List<JsonValor> =
    (this as? JsonValor.Lista)?.elementos.orEmpty()

/** El texto del valor, o `null` si no es una cadena. */
fun JsonValor?.comoTexto(): String? = (this as? JsonValor.Texto)?.valor

/** Entero exacto del valor: número sin decimales o texto numérico. */
fun JsonValor?.comoEntero(): Int? = when (this) {
    is JsonValor.Numero -> valor.toInt().takeIf { valor == it.toDouble() }
    is JsonValor.Texto -> valor.trim().toIntOrNull()
    else -> null
}

/** Entero largo exacto del valor: número sin decimales o texto numérico. */
fun JsonValor?.comoLargo(): Long? = when (this) {
    is JsonValor.Numero -> valor.toLong().takeIf { valor == it.toDouble() }
    is JsonValor.Texto -> valor.trim().toLongOrNull()
    else -> null
}

/**
 * Booleano tolerante con las APIs reales: booleanos JSON, `"true"`/`"false"`
 * como texto (Archive.org los usa) y 1/0.
 */
fun JsonValor?.comoBooleano(): Boolean? = when (this) {
    is JsonValor.Booleano -> valor
    is JsonValor.Texto -> when (valor.trim().lowercase()) {
        "true" -> true
        "false" -> false
        else -> null
    }
    is JsonValor.Numero -> when (valor) {
        1.0 -> true
        0.0 -> false
        else -> null
    }
    else -> null
}

/** Sólo los textos de una lista, descartando el resto. */
fun JsonValor?.comoListaTextos(): List<String> = comoLista().mapNotNull { it.comoTexto() }

/**
 * Parser JSON genérico de `:core`, a mano como [com.artur282.audilibros.core.model.SidecarJson]:
 * sin dependencias y con errores que señalan la posición. Acepta BOM inicial,
 * escapes `\uXXXX` (incluidos los pares suplentes) y números con exponente.
 * Las claves duplicadas se quedan con la última, como marca el estándar.
 */
object JsonLigero {

    /** Devuelve el valor que representa [json]; falla si no es JSON válido. */
    fun parse(json: String): JsonValor = JsonReader(json.removePrefix(BOM)).read()

    private const val BOM = "\uFEFF"
}

private class JsonReader(private val json: String) {

    private var offset = 0

    fun read(): JsonValor {
        skipWhitespace()
        val valor = readValue()
        skipWhitespace()
        if (offset != json.length) fail("contenido sobrante tras el valor")
        return valor
    }

    private fun readValue(): JsonValor {
        if (offset >= json.length) fail("se esperaba un valor")
        return when (val char = json[offset]) {
            '{' -> readObject()
            '[' -> readArray()
            '"' -> JsonValor.Texto(readString())
            't' -> {
                expectLiteral("true")
                JsonValor.Booleano(true)
            }
            'f' -> {
                expectLiteral("false")
                JsonValor.Booleano(false)
            }
            'n' -> {
                expectLiteral("null")
                JsonValor.Nulo
            }
            else -> if (char == '-' || char.isDigit()) readNumber() else fail("valor no válido")
        }
    }

    private fun readObject(): JsonValor.Objeto {
        expect('{')
        skipWhitespace()
        val campos = LinkedHashMap<String, JsonValor>()
        if (peek() == '}') {
            offset++
            return JsonValor.Objeto(campos)
        }
        while (true) {
            skipWhitespace()
            val clave = readString()
            skipWhitespace()
            expect(':')
            skipWhitespace()
            campos[clave] = readValue()
            skipWhitespace()
            when (peek()) {
                ',' -> offset++
                '}' -> {
                    offset++
                    return JsonValor.Objeto(campos)
                }
                else -> fail("se esperaba ',' o '}'")
            }
        }
    }

    private fun readArray(): JsonValor.Lista {
        expect('[')
        skipWhitespace()
        val elementos = mutableListOf<JsonValor>()
        if (peek() == ']') {
            offset++
            return JsonValor.Lista(elementos)
        }
        while (true) {
            skipWhitespace()
            elementos += readValue()
            skipWhitespace()
            when (peek()) {
                ',' -> offset++
                ']' -> {
                    offset++
                    return JsonValor.Lista(elementos)
                }
                else -> fail("se esperaba ',' o ']'")
            }
        }
    }

    private fun readNumber(): JsonValor.Numero {
        val start = offset
        skipNumber()
        val literal = json.substring(start, offset)
        return JsonValor.Numero(literal.toDoubleOrNull() ?: fail("número fuera de rango"))
    }

    private fun readString(): String {
        expect('"')
        val value = StringBuilder()
        while (true) {
            if (offset >= json.length) fail("cadena sin cerrar")
            val char = json[offset++]
            when {
                char == '"' -> return value.toString()
                char == '\\' -> value.append(readEscape())
                char < ' ' -> fail("carácter de control sin escapar en una cadena")
                else -> value.append(char)
            }
        }
    }

    private fun readEscape(): Char {
        if (offset >= json.length) fail("escape incompleto")
        return when (val escape = json[offset++]) {
            '"', '\\', '/' -> escape
            'b' -> '\b'
            'f' -> '\u000C'
            'n' -> '\n'
            'r' -> '\r'
            't' -> '\t'
            'u' -> readUnicodeEscape()
            else -> fail("escape no válido: \\$escape")
        }
    }

    private fun readUnicodeEscape(): Char {
        if (offset + 4 > json.length) fail("escape \\u incompleto")
        var code = 0
        repeat(4) {
            val digit = json[offset++].digitToIntOrNull(16)
                ?: fail("dígito hexadecimal no válido en un escape \\u")
            code = code * 16 + digit
        }
        return code.toChar()
    }

    private fun skipNumber() {
        if (offset < json.length && json[offset] == '-') offset++
        if (offset >= json.length || !json[offset].isDigit()) fail("número no válido")
        if (json[offset] == '0') {
            offset++
            if (offset < json.length && json[offset].isDigit()) fail("cero inicial no válido")
        } else {
            while (offset < json.length && json[offset].isDigit()) offset++
        }
        if (offset < json.length && json[offset] == '.') {
            offset++
            if (offset >= json.length || !json[offset].isDigit()) fail("número no válido")
            while (offset < json.length && json[offset].isDigit()) offset++
        }
        if (offset < json.length && (json[offset] == 'e' || json[offset] == 'E')) {
            offset++
            if (offset < json.length && (json[offset] == '+' || json[offset] == '-')) offset++
            if (offset >= json.length || !json[offset].isDigit()) fail("exponente no válido")
            while (offset < json.length && json[offset].isDigit()) offset++
        }
    }

    private fun expect(char: Char) {
        if (offset >= json.length || json[offset] != char) fail("se esperaba '$char'")
        offset++
    }

    private fun expectLiteral(literal: String) {
        if (!json.startsWith(literal, offset)) fail("se esperaba $literal")
        offset += literal.length
    }

    private fun peek(): Char {
        if (offset >= json.length) fail("fin inesperado del JSON")
        return json[offset]
    }

    private fun skipWhitespace() {
        while (offset < json.length) {
            when (json[offset]) {
                ' ', '\t', '\n', '\r' -> offset++
                else -> return
            }
        }
    }

    private fun fail(reason: String): Nothing =
        throw JsonFormatException("$reason (${location()})")

    private fun location(): String {
        var line = 1
        var lineStart = 0
        for (position in 0 until minOf(offset, json.length)) {
            if (json[position] == '\n') {
                line++
                lineStart = position + 1
            }
        }
        return "línea $line, columna ${offset - lineStart + 1}"
    }
}
