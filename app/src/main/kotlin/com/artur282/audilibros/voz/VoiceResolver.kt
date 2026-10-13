package com.artur282.audilibros.voz

import android.content.Context
import com.artur282.audilibros.tts.TtsConfig
import com.artur282.audilibros.tts.VoiceFiles
import java.io.File

/**
 * Raíces y resolución de la voz provisionada, compartidas por la pantalla de
 * voz, el catálogo y la cola de conversión.
 *
 * El orden de búsqueda es `filesDir/voices` y después cada
 * `getExternalMediaDirs()/voices`: el media dir propio no pide permisos y es
 * donde provisiona el `adb push` de desarrollo, mientras que `filesDir` es
 * donde deja la voz la importación SAF. [VoiceFiles.findIn] elige dentro de cada
 * raíz la voz válida más reciente.
 *
 * [select] aplica la precedencia del producto: la voz asignada al libro (si
 * sigue instalada y completa), después la voz por defecto de Ajustes y, por
 * último, la primera voz válida. Es JVM puro para poder probar el orden con
 * carpetas temporales.
 */
object VoiceResolver {

    const val VOICES_DIR = "voices"

    /** Raíces de voces de la app, en orden de preferencia. */
    fun roots(context: Context): List<File> = buildList {
        add(File(context.filesDir, VOICES_DIR))
        context.getExternalMediaDirs().forEach { mediaDir ->
            add(File(mediaDir, VOICES_DIR))
        }
    }

    /** Configuración de la primera voz válida, o `null` si no hay ninguna. */
    fun resolve(context: Context): TtsConfig? = select(roots(context), null, null)

    /**
     * Voz efectiva con la precedencia del producto: [bookVoiceId] si está
     * instalada, después [defaultVoiceId] si sigue instalada y, si ninguna
     * sirve, la primera voz válida de [roots].
     */
    fun select(
        roots: List<File>,
        bookVoiceId: String?,
        defaultVoiceId: String?,
    ): TtsConfig? {
        listOfNotNull(bookVoiceId, defaultVoiceId)
            .distinct()
            .forEach { id -> findInstalled(roots, id)?.let { return it } }
        return roots.firstNotNullOfOrNull { root -> VoiceFiles.findIn(root) }
    }

    /**
     * Voz [id] instalada en la primera raíz que la tenga, o `null` si no existe
     * o le falta alguna de las 3 piezas. Rechaza ids que no sean un nombre de
     * carpeta simple para no salir de las raíces.
     */
    fun findInstalled(roots: List<File>, id: String): TtsConfig? {
        if (!isSafeVoiceId(id)) return null
        return roots.firstNotNullOfOrNull { root -> VoiceFiles.configIn(File(root, id)) }
    }

    private fun isSafeVoiceId(id: String): Boolean =
        id.isNotBlank() && !id.startsWith(".") && File(id).name == id
}
