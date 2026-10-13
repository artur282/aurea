package com.artur282.audilibros.core.model

/**
 * Error de formato del sidecar: JSON corrupto, campo ausente o tipo
 * equivocado. Siempre lleva contexto (campo o posición).
 */
class SidecarFormatException(message: String) : IllegalArgumentException(message)

/**
 * Parser del JSON que escribe [ChapterSidecar.toJson] (ARQUITECTURA.md §9).
 *
 * Es estricto con la sintaxis y con los campos obligatorios (un sidecar
 * corrupto no se acepta en silencio), pero tolerante con lo que no le
 * incumbe: el orden de las claves da igual y los campos desconocidos se
 * ignoran. Los errores salen como [SidecarFormatException] con el campo o la
 * línea y columna del problema.
 */
object SidecarJson {

    /** Devuelve el sidecar que representa [json]; falla si no es válido. */
    fun parse(json: String): ChapterSidecar =
        SidecarReader(json.removePrefix(BOM)).readSidecar()

    private const val BOM = "\uFEFF"
}

private class SidecarReader(private val json: String) {

    private var offset = 0

    fun readSidecar(): ChapterSidecar {
        skipWhitespace()
        expect('{')
        var chapter: Int? = null
        var durationMs: Long? = null
        var voice: String? = null
        var utterances: List<SidecarUtterance>? = null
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
                    "chapter" -> {
                        requireAbsent(chapter, key)
                        chapter = readInt(key)
                    }
                    "durationMs" -> {
                        requireAbsent(durationMs, key)
                        durationMs = readLong(key)
                    }
                    "voice" -> {
                        requireAbsent(voice, key)
                        voice = readString()
                    }
                    "utterances" -> {
                        requireAbsent(utterances, key)
                        utterances = readUtterances()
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
                    else -> fail("se esperaba ',' o '}'")
                }
            }
        }
        skipWhitespace()
        if (offset != json.length) fail("contenido sobrante tras el objeto")
        return ChapterSidecar(
            chapter = chapter ?: fail("falta el campo obligatorio \"chapter\""),
            durationMs = durationMs ?: fail("falta el campo obligatorio \"durationMs\""),
            voice = voice ?: fail("falta el campo obligatorio \"voice\""),
            utterances = utterances ?: fail("falta el campo obligatorio \"utterances\""),
        )
    }

    private fun readUtterances(): List<SidecarUtterance> {
        expect('[')
        skipWhitespace()
        if (peek() == ']') {
            offset++
            return emptyList()
        }
        val utterances = mutableListOf<SidecarUtterance>()
        while (true) {
            utterances += readUtterance()
            skipWhitespace()
            when (peek()) {
                ',' -> offset++
                ']' -> {
                    offset++
                    return utterances
                }
                else -> fail("se esperaba ',' o ']' en \"utterances\"")
            }
        }
    }

    private fun readUtterance(): SidecarUtterance {
        skipWhitespace()
        expect('{')
        var index: Int? = null
        var paragraphIndex: Int? = null
        var startMs: Long? = null
        var endMs: Long? = null
        var text: String? = null
        var charStart: Int? = null
        var charEnd: Int? = null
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
                    "i" -> {
                        requireAbsent(index, key)
                        index = readInt(key)
                    }
                    "para" -> {
                        requireAbsent(paragraphIndex, key)
                        paragraphIndex = readInt(key)
                    }
                    "startMs" -> {
                        requireAbsent(startMs, key)
                        startMs = readLong(key)
                    }
                    "endMs" -> {
                        requireAbsent(endMs, key)
                        endMs = readLong(key)
                    }
                    "text" -> {
                        requireAbsent(text, key)
                        text = readString()
                    }
                    "charStart" -> {
                        requireAbsent(charStart, key)
                        charStart = readInt(key)
                    }
                    "charEnd" -> {
                        requireAbsent(charEnd, key)
                        charEnd = readInt(key)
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
                    else -> fail("se esperaba ',' o '}' en una utterance")
                }
            }
        }
        return SidecarUtterance(
            index = index ?: fail("falta el campo obligatorio \"i\""),
            paragraphIndex = paragraphIndex ?: fail("falta el campo obligatorio \"para\""),
            startMs = startMs ?: fail("falta el campo obligatorio \"startMs\""),
            endMs = endMs ?: fail("falta el campo obligatorio \"endMs\""),
            text = text ?: fail("falta el campo obligatorio \"text\""),
            charStart = charStart ?: fail("falta el campo obligatorio \"charStart\""),
            charEnd = charEnd ?: fail("falta el campo obligatorio \"charEnd\""),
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

    private fun readLong(field: String): Long {
        val start = offset
        if (offset < json.length && json[offset] == '-') offset++
        if (offset >= json.length || !json[offset].isDigit()) {
            fail("se esperaba un entero en \"$field\"")
        }
        if (json[offset] == '0' && offset + 1 < json.length && json[offset + 1].isDigit()) {
            fail("cero inicial no válido en \"$field\"")
        }
        while (offset < json.length && json[offset].isDigit()) offset++
        if (offset < json.length && (json[offset] == '.' || json[offset] == 'e' || json[offset] == 'E')) {
            fail("se esperaba un entero en \"$field\"")
        }
        return json.substring(start, offset).toLongOrNull()
            ?: fail("entero fuera de rango en \"$field\"")
    }

    private fun readInt(field: String): Int {
        val value = readLong(field)
        if (value < Int.MIN_VALUE || value > Int.MAX_VALUE) {
            fail("entero fuera de rango en \"$field\"")
        }
        return value.toInt()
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
        throw SidecarFormatException("$reason (${location()})")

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
