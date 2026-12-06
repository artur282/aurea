package com.artur282.aurea.voz.preview

import com.artur282.aurea.tts.TtsConfig
import com.artur282.aurea.voz.VoiceResolver
import java.io.File

/** Lo que necesita la prueba local de una voz: su config exacta y su frase. */
data class MuestraLocal(
    val config: TtsConfig,
    val texto: String,
)

/**
 * Resuelve la muestra de la voz [id] instalada en [roots].
 *
 * Usa [VoiceResolver.findInstalled] y **nunca** la selección por defecto: las 3
 * voces Kokoro comparten el mismo paquete en disco y sólo se distinguen por el
 * speakerId de [TtsConfig]. Resolver la predeterminada haría que las tres
 * sonaran iguales, que es justo el defecto que cubre esta selección.
 *
 * Es JVM puro para que los tests comprueben la config y el texto sin motor ni
 * Android.
 */
object SeleccionDePreviewLocal {

    fun para(roots: List<File>, id: String, nombre: String): MuestraLocal? {
        val config = VoiceResolver.findInstalled(roots, id) ?: return null
        return MuestraLocal(config = config, texto = FraseDeMuestra.para(nombre))
    }
}
