package com.artur282.aurea.voz

import android.content.Context
import com.artur282.aurea.data.VoiceEntity
import com.artur282.aurea.tts.KokoroSpanishVoices
import com.artur282.aurea.tts.TtsKind
import com.artur282.aurea.tts.VoiceFiles
import com.artur282.aurea.voz.catalogo.FAMILIA_KOKORO
import com.artur282.aurea.voz.catalogo.FAMILIA_PIPER
import java.io.File
import java.util.Locale

/**
 * Una voz del catalogo instalado.
 *
 * [family] etiqueta el motor para la UI: [FAMILIA_KOKORO] (default, las 3
 * voces del paquete compartido) o [FAMILIA_PIPER] (un paquete por voz).
 */
data class VoiceInfo(
    val id: String,
    val name: String,
    val language: String?,
    val sizeBytes: Long,
    val speakerId: Int?,
    val installed: Boolean,
    val family: String = FAMILIA_KOKORO,
)

/** Criterio de orden de la lista de voces. */
enum class VoiceOrder { NOMBRE, TAMANO }

/**
 * Catalogo de voces instaladas: enumera las carpetas de VoiceResolver.roots y
 * valida cada paquete con VoiceFiles.
 *
 * - Kokoro: una fila por cada hablante espanol del paquete compartido
 *   (`paquete:sid`), todas con el mismo modelo en disco.
 * - VITS/Piper: una sola fila por paquete, monohablante (`speakerId` 0) y con
 *   `id` igual al nombre de la carpeta.
 * - Carpeta que no valida: una fila incompleta con el nombre de la carpeta.
 *
 * Room no es la verdad: es un indice que VocesViewModel reconcilia tras cada
 * importacion o borrado. Es puro sobre Files (JVM, sin android.*).
 */
object VoiceCatalog {

    /** Voces de las raices reales de la app, sin filas de Room. */
    fun list(context: Context): List<VoiceInfo> = scan(VoiceResolver.roots(context), emptyMap())

    /** Borra el paquete de la voz [id] de todas las raices. */
    fun delete(context: Context, id: String): Boolean =
        deleteDirectories(VoiceResolver.roots(context), id)

    /** Enumera las voces de [roots] respetando su orden de preferencia. */
    fun scan(roots: List<File>, known: Map<String, VoiceEntity>): List<VoiceInfo> {
        val voces = LinkedHashMap<String, VoiceInfo>()
        roots.forEach { root ->
            directoriosDe(root).forEach { directorio ->
                val config = VoiceFiles.resolveIn(directorio)
                if (config == null) {
                    if (directorio.name !in voces) {
                        val fila = known[directorio.name]
                        voces[directorio.name] = VoiceInfo(
                            id = directorio.name,
                            name = fila?.name?.takeIf { it.isNotBlank() } ?: directorio.name,
                            language = fila?.language ?: languageTagFromId(directorio.name),
                            sizeBytes = sizeInBytes(directorio),
                            speakerId = fila?.speakerId,
                            installed = false,
                        )
                    }
                    return@forEach
                }
                when (config.kind) {
                    TtsKind.KOKORO -> KokoroSpanishVoices.ALL.forEach { hablante ->
                        val id = KokoroSpanishVoices.idFor(directorio.name, hablante.speakerId)
                        if (id in voces) return@forEach
                        val fila = known[id]
                        voces[id] = VoiceInfo(
                            id = id,
                            name = fila?.name?.takeIf { it.isNotBlank() }
                                ?: "Kokoro · " + hablante.name,
                            language = fila?.language ?: "es",
                            sizeBytes = sizeInBytes(directorio),
                            speakerId = hablante.speakerId,
                            installed = true,
                            family = FAMILIA_KOKORO,
                        )
                    }
                    TtsKind.VITS -> {
                        val id = directorio.name
                        if (id in voces) return@forEach
                        val fila = known[id]
                        voces[id] = VoiceInfo(
                            id = id,
                            name = fila?.name?.takeIf { it.isNotBlank() } ?: "Piper · " + id,
                            language = fila?.language ?: languageTagFromId(id),
                            sizeBytes = sizeInBytes(directorio),
                            speakerId = config.speakerId,
                            installed = true,
                            family = FAMILIA_PIPER,
                        )
                    }
                }
            }
        }
        return voces.values.toList()
    }

    /** Borra el paquete de [id] en cada raiz y responde si alguna existia. */
    fun deleteDirectories(roots: List<File>, id: String): Boolean {
        val packageId = KokoroSpanishVoices.parse(id)?.first ?: id
        if (!isSafePathSegment(packageId)) return false
        return roots.fold(false) { borrada, root ->
            File(root, packageId).deleteRecursively() || borrada
        }
    }

    /** Suma recursiva del tamano de los ficheros de [directory]. */
    fun sizeInBytes(directory: File): Long =
        directory.walkTopDown().filter { it.isFile }.sumOf { it.length() }

    /** Ordena una copia de [voices] por nombre o tamano. */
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

/** Heuristica heredada del nombre de carpeta Piper; null si no aplica. */
internal fun languageTagFromId(id: String): String? =
    LANGUAGE_TAG.find(id)?.let { match ->
        "${match.groupValues[1].lowercase(Locale.ROOT)}-" +
            match.groupValues[2].uppercase(Locale.ROOT)
    }

private val LOCALE_ES = Locale.forLanguageTag("es-ES")
private const val KIB = 1024.0
private const val MIB = KIB * 1024
private const val GIB = MIB * 1024

/** Tamano en disco legible para la UI. */
internal fun formatVoiceSize(sizeBytes: Long): String = when {
    sizeBytes >= GIB -> "%.2f GB".format(LOCALE_ES, sizeBytes / GIB)
    sizeBytes >= MIB -> "%.1f MB".format(LOCALE_ES, sizeBytes / MIB)
    sizeBytes >= KIB -> "%.0f KB".format(LOCALE_ES, sizeBytes / KIB)
    else -> "$sizeBytes B"
}
