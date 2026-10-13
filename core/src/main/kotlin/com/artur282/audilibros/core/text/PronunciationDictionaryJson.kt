package com.artur282.audilibros.core.text

import java.util.regex.PatternSyntaxException

/** Una regla del diccionario: el patrón que se busca y el reemplazo con el que se sustituye. */
data class PronunciationRule(
    val pattern: String,
    val replacement: String,
)

/**
 * Error de formato del diccionario: JSON corrupto, campo ausente o patrón que
 * no compila como expresión regular. Siempre lleva contexto (línea y columna,
 * el campo ausente o el patrón ofensor).
 */
class PronunciationDictionaryFormatException(message: String) :
    IllegalArgumentException(message)

/**
 * Códec JSON del diccionario de pronunciación (a mano, sin `org.json`, como el
 * sidecar): un array de `{"pattern":"…","replacement":"…"}`.
 *
 * Es estricto con la estructura y con las regex (un patrón vacío o inválido no
 * se acepta en silencio), pero tolerante con lo que no le incumbe: el orden de
 * las claves da igual y los campos desconocidos se ignoran.
 */
object PronunciationDictionaryJson {

    private const val BOM = "\uFEFF"

    /** Reglas que representa [json]; falla si el JSON o alguna regex no valen. */
    fun parse(json: String): List<PronunciationRule> {
        val rules = RulesReader(json.removePrefix(BOM)).readRules()
        rules.forEachIndexed { index, rule ->
            patternError(rule.pattern)?.let { reason ->
                throw PronunciationDictionaryFormatException(
                    "Regla ${index + 1} (patrón \"${rule.pattern}\"): $reason",
                )
            }
        }
        return rules
    }

    /** Serializa [rules] en el JSON compacto que guarda DataStore. */
    fun toJson(rules: List<PronunciationRule>): String =
        rules.joinToString(prefix = "[", separator = ",", postfix = "]") { rule ->
            """{"pattern":"${escape(rule.pattern)}","replacement":"${escape(rule.replacement)}"}"""
        }

    /**
     * Mensaje de error de [pattern] como expresión regular, o `null` si es
     * válido. Lo usa la pantalla para validar cada regla mientras se teclea.
     */
    fun patternError(pattern: String): String? {
        if (pattern.isBlank()) return "El patrón no puede estar vacío"
        return try {
            Regex(pattern)
            null
        } catch (error: PatternSyntaxException) {
            "La expresión regular \"$pattern\" no es válida: ${error.description}"
        }
    }

    private fun escape(text: String): String = buildString {
        text.forEach { char ->
            when (char) {
                '"' -> append("\\\"")
                '\\' -> append("\\\\")
                '\n' -> append("\\n")
                '\r' -> append("\\r")
                '\t' -> append("\\t")
                else -> if (char < ' ') append("\\u%04x".format(char.code)) else append(char)
            }
        }
    }
}

private class RulesReader(private val json: String) {

    private var offset = 0

    fun readRules(): List<PronunciationRule> {
        skipWhitespace()
        expect('[')
        val rules = mutableListOf<PronunciationRule>()
        skipWhitespace()
        if (peek() == ']') {
            offset++
        } else {
            while (true) {
                rules += readRule()
                skipWhitespace()
                when (peek()) {
                    ',' -> offset++
                    ']' -> {
                        offset++
                        break
                    }
                    else -> fail("se esperaba ',' o ']'")
                }
            }
        }
        skipWhitespace()
        if (offset != json.length) fail("contenido sobrante tras el array")
        return rules
    }

    private fun readRule(): PronunciationRule {
        skipWhitespace()
        expect('{')
        var pattern: String? = null
        var replacement: String? = null
        skipWhitespace()
        if (peek() == '}') {
            offset++
        } else {
            while (true) {
                skipWhitespace()
                val key = readString()
                skipWhitespace()
                expect(':')
                skipWhitespace()
                when (key) {
                    "pattern" -> {
                        requireAbsent(pattern, key)
                        pattern = readString()
                    }
                    "replacement" -> {
                        requireAbsent(replacement, key)
                        replacement = readString()
                    }
                    else -> skipValue()
                }
                skipWhitespace()
                when (peek()) {
                    ',' -> offset++
                    '}' -> {
                        offset++
                        break
                    }
                    else -> fail("se esperaba ',' o '}' en una regla")
                }
            }
        }
        return PronunciationRule(
            pattern = pattern ?: fail("falta el campo obligatorio \"pattern\""),
            replacement = replacement ?: fail("falta el campo obligatorio \"replacement\""),
        )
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

    private fun skipValue() {
        skipWhitespace()
        if (offset >= json.length) fail("se esperaba un valor")
        when (val char = json[offset]) {
            '"' -> readString()
            '{' -> skipObject()
            '[' -> skipArray()
            't' -> expectLiteral("true")
            'f' -> expectLiteral("false")
            'n' -> expectLiteral("null")
            else -> if (char == '-' || char.isDigit()) skipNumber() else fail("valor no válido")
        }
    }

    private fun skipObject() {
        expect('{')
        skipWhitespace()
        if (peek() == '}') {
            offset++
            return
        }
        while (true) {
            skipWhitespace()
            readString()
            skipWhitespace()
            expect(':')
            skipValue()
            skipWhitespace()
            when (peek()) {
                ',' -> offset++
                '}' -> {
                    offset++
                    return
                }
                else -> fail("se esperaba ',' o '}'")
            }
        }
    }

    private fun skipArray() {
        expect('[')
        skipWhitespace()
        if (peek() == ']') {
            offset++
            return
        }
        while (true) {
            skipValue()
            skipWhitespace()
            when (peek()) {
                ',' -> offset++
                ']' -> {
                    offset++
                    return
                }
                else -> fail("se esperaba ',' o ']'")
            }
        }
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

    private fun requireAbsent(value: Any?, field: String) {
        if (value != null) fail("campo duplicado \"$field\"")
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
        throw PronunciationDictionaryFormatException("$reason (${location()})")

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
