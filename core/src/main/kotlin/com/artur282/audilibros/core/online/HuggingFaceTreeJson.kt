package com.artur282.audilibros.core.online

import com.artur282.audilibros.core.json.JsonFormatException
import com.artur282.audilibros.core.json.JsonLigero
import com.artur282.audilibros.core.json.JsonValor
import com.artur282.audilibros.core.json.comoLargo
import com.artur282.audilibros.core.json.comoObjeto
import com.artur282.audilibros.core.json.comoTexto

/**
 * Un fichero del árbol de un repositorio de Hugging Face.
 *
 * [sha256] es el `lfs.oid` de los ficheros grandes gestionados por LFS (el
 * `.onnx`); los ficheros pequeños (`tokens.txt`, `espeak-ng-data/`) no lo
 * publican y quedan con `null`: de ellos sólo se puede verificar el tamaño.
 */
data class ArchivoHuggingFace(
    val ruta: String,
    val sizeBytes: Long,
    val sha256: String?,
)

/**
 * Parser de la respuesta recursiva de
 * `https://huggingface.co/api/models/<repo>/tree/main?recursive=true`.
 *
 * La respuesta mezcla directorios y ficheros; aquí sólo interesan los ficheros
 * (`type: file`), porque el mirror `csukuangfj/vits-piper-*` se descarga fichero
 * a fichero y los directorios se recrean al escribir. Una entrada sin `path`,
 * sin `size` o con un `lfs.oid` que no sea sha256 se descarta o queda sin
 * checksum, nunca revienta: el árbol lo publica un tercero.
 */
object HuggingFaceTreeJson {

    private const val TIPO = "type"
    private const val TIPO_FICHERO = "file"
    private const val RUTA = "path"
    private const val TAMANO = "size"
    private const val LFS = "lfs"
    private const val OID = "oid"

    private val SHA256 = Regex("[0-9a-f]{64}")

    /** Ficheros del árbol (sin directorios), en el orden publicado. */
    fun archivos(json: String): List<ArchivoHuggingFace> {
        val raiz = JsonLigero.parse(json)
        val lista = raiz as? JsonValor.Lista
            ?: throw JsonFormatException("El árbol de Hugging Face no es una lista JSON")
        return lista.elementos.mapNotNull { it.aArchivo() }
    }

    private fun JsonValor.aArchivo(): ArchivoHuggingFace? {
        val entrada = comoObjeto() ?: return null
        if (entrada[TIPO].comoTexto() != TIPO_FICHERO) return null
        val ruta = entrada[RUTA].comoTexto()?.takeIf { it.isNotBlank() } ?: return null
        val tamano = entrada[TAMANO].comoLargo()?.takeIf { it >= 0 } ?: return null
        val sha256 = entrada[LFS]?.comoObjeto()?.get(OID)?.comoTexto()?.aSha256()
        return ArchivoHuggingFace(ruta = ruta, sizeBytes = tamano, sha256 = sha256)
    }

    private fun String.aSha256(): String? = lowercase().takeIf { SHA256.matches(it) }
}
