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
 * Usa [VoiceResolver.findInstalled] y **nunca** la selección por defecto: la
 * muestra debe sonar con la voz pedida aunque haya otra predeterminada.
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
