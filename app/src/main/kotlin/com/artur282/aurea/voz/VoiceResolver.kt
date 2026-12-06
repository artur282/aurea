package com.artur282.aurea.voz

import android.content.Context
import com.artur282.aurea.tts.TtsConfig
import com.artur282.aurea.tts.VoiceFiles
import com.artur282.aurea.tts.VoiceId
import java.io.File

/**
 * Raices y resolucion de la voz provisionada, compartidas por la pantalla de
 * voz, el catalogo y la cola de conversion.
 *
 * El orden de busqueda es filesDir/voices y despues cada
 * getExternalMediaDirs()/voices: el media dir propio no pide permisos y es
 * donde provisiona el adb push de desarrollo, mientras que filesDir es donde
 * deja la voz la importacion SAF. VoiceFiles.findIn elige dentro de cada
 * raiz el paquete valido mas reciente, sea Kokoro o VITS/Piper.
 *
 * Los ids de voz son paquete:sid para Kokoro (p. ej.
 * kokoro-int8-multi-lang-v1_0:28): las 3 voces espanolas comparten un paquete
 * en disco y se distinguen por el indice de hablante dentro de voices.bin.
 * Los modelos VITS/Piper son monohablantes: su id es el paquete
 * (vits-piper-es_ES-davefx-medium-int8) y equivale a paquete:0.
 *
 * select aplica la precedencia libro > predeterminada > primera valida.
 * Es JVM puro para poder probar el orden con carpetas temporales.
 */
object VoiceResolver {

    const val VOICES_DIR = "voices"

    /** Raices de voces de la app, en orden de preferencia. */
    fun roots(context: Context): List<File> = buildList {
        add(File(context.filesDir, VOICES_DIR))
        context.getExternalMediaDirs().forEach { mediaDir ->
            add(File(mediaDir, VOICES_DIR))
        }
    }

    /** Configuracion de la primera voz valida, o null si no hay ninguna. */
    fun resolve(context: Context): TtsConfig? = select(roots(context), null, null)

    /** Voz efectiva con la precedencia libro > predeterminada > primera valida. */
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

    /** Voz [id] instalada, o null si el id es desconocido o el paquete incompleto. */
    fun findInstalled(roots: List<File>, id: String): TtsConfig? {
        val voiceId = VoiceId.parse(id) ?: return null
        if (!isSafeVoiceId(voiceId.packageId)) return null
        return roots.firstNotNullOfOrNull { root ->
            VoiceFiles.resolveIn(File(root, voiceId.packageId), voiceId.speakerId)
        }
    }

    private fun isSafeVoiceId(id: String): Boolean =
        id.isNotBlank() && !id.startsWith(".") && File(id).name == id
}
