package com.artur282.audilibros.data

import java.io.File
import java.io.FileInputStream
import java.io.IOException
import java.security.MessageDigest

/**
 * Identidad canónica de un libro: el SHA-256 (hex, minúsculas) del contenido
 * original. Los ids con cualquier otro formato son **legacy**: filas de la fase
 * 3 o de importaciones antiguas que hay que reconciliar, nunca duplicar.
 */
object BookIdentity {

    private val CANONICAL_ID = Regex("[0-9a-f]{64}")

    /** ¿[bookId] ya es el SHA-256 canónico? */
    fun isCanonical(bookId: String): Boolean = CANONICAL_ID.matches(bookId)

    /** SHA-256 del contenido en hexadecimal minúsculo. */
    fun of(bytes: ByteArray): String = digest().digest(bytes).toHex()

    /** SHA-256 del fichero, o `null` si no existe o no se puede leer. */
    fun of(file: File): String? {
        if (!file.isFile) return null
        return try {
            val digest = digest()
            FileInputStream(file).use { input ->
                val buffer = ByteArray(DIGEST_BUFFER_BYTES)
                while (true) {
                    val read = input.read(buffer)
                    if (read < 0) break
                    digest.update(buffer, 0, read)
                }
            }
            digest.digest().toHex()
        } catch (_: IOException) {
            null
        }
    }

    /**
     * Un libro legacy: id no canónico, título actual y tamaño de su origen
     * copiado (`null` si el fichero ya no existe, que descalifica el match).
     */
    data class Candidate(val id: String, val title: String, val sourceSizeBytes: Long?)

    /**
     * Fila legacy que corresponde al contenido importado. Exige título
     * normalizado **y** tamaño iguales: fusionar por título a secas uniría
     * ediciones distintas del mismo libro.
     */
    fun findLegacyMatch(
        title: String,
        contentSizeBytes: Long,
        candidates: List<Candidate>,
    ): String? = candidates.firstOrNull { candidate ->
        !isCanonical(candidate.id) &&
            normalizeTitle(candidate.title) == normalizeTitle(title) &&
            candidate.sourceSizeBytes == contentSizeBytes
    }?.id

    private fun normalizeTitle(title: String): String = title.trim().lowercase()

    private fun digest(): MessageDigest = MessageDigest.getInstance(ALGORITHM)

    private fun ByteArray.toHex(): String =
        joinToString(separator = "") { "%02x".format(it.toInt() and BYTE_MASK) }

    private const val ALGORITHM = "SHA-256"
    private const val BYTE_MASK = 0xFF
    private const val DIGEST_BUFFER_BYTES = 64 * 1024
}
