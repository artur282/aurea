package com.artur282.audilibros.voz

import android.content.Context
import com.artur282.audilibros.data.VoiceEntity
import com.artur282.audilibros.tts.VoiceFiles
import java.io.File
import java.util.Locale

/**
 * Una voz del catálogo.
 *
 * La carpeta de disco manda: [installed] sólo es `true` si contiene las 3
 * piezas que exige [VoiceFiles]. [language] y [speakerId] vienen de la fila de
 * Room cuando existe; sin fila, el idioma se deduce del nombre del directorio
 * (`es_ES-davefx-medium` → `es-ES`) y el hablante queda sin definir.
 */
data class VoiceInfo(
    val id: String,
    val name: String,
    val language: String?,
    val sizeBytes: Long,
    val speakerId: Int?,
    val installed: Boolean,
)

/** Criterio de orden de la lista de voces. */
enum class VoiceOrder { NOMBRE, TAMANO }

/**
 * Catálogo de voces instaladas: enumera las carpetas de [VoiceResolver.roots],
 * las valida con [VoiceFiles] y suma su tamaño en disco.
 *
 * Es puro sobre [File]s (JVM, sin `android.*`) para poder probarlo con
 * directorios temporales; las variantes con [Context] sólo resuelven las
 * raíces reales de la app. Room no es la verdad: es un índice que
 * [VocesViewModel] reconcilia tras cada importación o borrado.
 */
object VoiceCatalog {

    /** Voces de las raíces reales de la app, sin filas de Room. */
    fun list(context: Context): List<VoiceInfo> = scan(VoiceResolver.roots(context), emptyMap())

    /** Borra la carpeta [id] de todas las raíces; `false` si no había ninguna. */
    fun delete(context: Context, id: String): Boolean =
        deleteDirectories(VoiceResolver.roots(context), id)

    /**
     * Enumera las voces de [roots] respetando su orden de preferencia: si un
     * mismo id existe en varias raíces (p. ej. `filesDir` y el media dir), gana
     * la primera. [known] aporta nombre, idioma y hablante de Room.
     */
    fun scan(roots: List<File>, known: Map<String, VoiceEntity>): List<VoiceInfo> {
        val voces = LinkedHashMap<String, VoiceInfo>()
        roots.forEach { root ->
            directoriosDe(root).forEach { directorio ->
                if (voces.containsKey(directorio.name)) return@forEach
                val fila = known[directorio.name]
                voces[directorio.name] = VoiceInfo(
                    id = directorio.name,
                    name = fila?.name?.takeIf { it.isNotBlank() } ?: directorio.name,
                    language = fila?.language ?: languageTagFromId(directorio.name),
                    sizeBytes = sizeInBytes(directorio),
                    speakerId = fila?.speakerId,
                    installed = VoiceFiles.configIn(directorio) != null,
                )
            }
        }
        return voces.values.toList()
    }

    /**
     * Borra `root/<id>` en cada raíz y responde si alguna existía. Rechaza ids
     * que no sean un nombre de carpeta simple, para no salir de las raíces.
     */
    fun deleteDirectories(roots: List<File>, id: String): Boolean {
        if (!isSafePathSegment(id)) return false
        return roots.fold(false) { borrada, root ->
            File(root, id).deleteRecursively() || borrada
        }
    }

    /** Suma recursiva del tamaño de los ficheros de [directory]. */
    fun sizeInBytes(directory: File): Long =
        directory.walkTopDown().filter { it.isFile }.sumOf { it.length() }

    /** Ordena una copia de [voices] por nombre (sin mayúsculas) o tamaño. */
    fun ordenar(voices: List<VoiceInfo>, order: VoiceOrder): List<VoiceInfo> =
        when (order) {
            VoiceOrder.NOMBRE -> voices.sortedWith(
                compareBy(String.CASE_INSENSITIVE_ORDER) { it.name },
            )
            VoiceOrder.TAMANO -> voices.sortedByDescending { it.sizeBytes }
        }

    private fun directoriosDe(root: File): List<File> =
        root.listFiles { file -> file.isDirectory && !file.name.startsWith(".") }
            ?.sortedBy { it.name }
            .orEmpty()
}

private val LANGUAGE_TAG = Regex("([a-z]{2,3})_([A-Z]{2})(?=[-_]|$)")

/**
 * `es_ES-davefx-medium` → `es-ES`; `vits-piper-es_MX-ald-medium` → `es-MX`.
 * Heurística del nombre Piper; `null` si el id no lleva prefijo de idioma.
 */
internal fun languageTagFromId(id: String): String? =
    LANGUAGE_TAG.find(id)?.let { match ->
        "${match.groupValues[1].lowercase(Locale.ROOT)}-" +
            match.groupValues[2].uppercase(Locale.ROOT)
    }

private val LOCALE_ES = Locale.forLanguageTag("es-ES")
private const val KIB = 1024.0
private const val MIB = KIB * 1024
private const val GIB = MIB * 1024

/** Tamaño en disco legible para la UI: «145,0 MB», «2,50 GB» o «812 KB». */
internal fun formatVoiceSize(sizeBytes: Long): String = when {
    sizeBytes >= GIB -> "%.2f GB".format(LOCALE_ES, sizeBytes / GIB)
    sizeBytes >= MIB -> "%.1f MB".format(LOCALE_ES, sizeBytes / MIB)
    sizeBytes >= KIB -> "%.0f KB".format(LOCALE_ES, sizeBytes / KIB)
    else -> "$sizeBytes B"
}
