package com.artur282.audilibros.lector

import com.artur282.audilibros.conversion.archivoDeLectura
import com.artur282.audilibros.core.json.JsonFormatException
import com.artur282.audilibros.core.json.JsonLigero
import com.artur282.audilibros.core.json.JsonValor
import java.io.File
import java.io.IOException
import java.nio.file.Files
import java.nio.file.StandardCopyOption

/**
 * Caché en disco del texto de lectura: un JSON por capítulo con la lista de
 * párrafos originales (`filesDir/read/<bookId>/<capítulo>.json`).
 *
 * Se escribe con `.part` + rename atómico para que un cierre a medias no deje
 * un capítulo a medio guardar: [leer] sólo mira el fichero final. Un fichero
 * corrupto o ilegible se trata como no cacheado (`null`) y se re-extrae; la
 * invalidación la dispara quien cambia o borra el origen
 * ([com.artur282.audilibros.biblioteca.BookDataCleaner]).
 *
 * El formato es JSON porque los párrafos pueden contener saltos de línea y
 * comillas; `JsonLigero` de `:core` lo lee sin dependencias.
 */
class LectorTextCache(private val root: File) {

    /** Párrafos cacheados de [bookId]/[index], o `null` si no hay caché usable. */
    fun leer(bookId: String, index: Int): List<String>? {
        val archivo = archivoDeLectura(root, bookId, index)
        if (!archivo.isFile) return null
        return try {
            val lista = JsonLigero.parse(archivo.readText()) as? JsonValor.Lista ?: return null
            lista.elementos.map { elemento ->
                (elemento as? JsonValor.Texto)?.valor ?: return null
            }
        } catch (_: JsonFormatException) {
            null
        } catch (_: IOException) {
            null
        }
    }

    /** Publica los [paragraphs] de un capítulo de forma atómica. */
    fun escribir(bookId: String, index: Int, paragraphs: List<String>) {
        val archivo = archivoDeLectura(root, bookId, index)
        archivo.parentFile?.mkdirs()
        val parcial = File(archivo.parentFile, "${archivo.name}$PARTIAL_SUFFIX")
        parcial.writeText(paragraphs.aJson())
        Files.move(
            parcial.toPath(),
            archivo.toPath(),
            StandardCopyOption.REPLACE_EXISTING,
            StandardCopyOption.ATOMIC_MOVE,
        )
    }

    /** Borra toda la caché de [bookId]; no toca la de los demás libros. */
    fun invalidar(bookId: String) {
        File(root, bookId).deleteRecursively()
    }

    private companion object {
        const val PARTIAL_SUFFIX = ".part"
    }
}

private fun List<String>.aJson(): String {
    val salida = StringBuilder("[")
    forEachIndexed { posicion, parrafo ->
        if (posicion > 0) salida.append(',')
        salida.appendJsonString(parrafo)
    }
    salida.append(']')
    return salida.toString()
}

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
                append("\\u").append(char.code.toString(16).padStart(4, '0').uppercase())
            } else {
                append(char)
            }
        }
    }
    append('"')
    return this
}
