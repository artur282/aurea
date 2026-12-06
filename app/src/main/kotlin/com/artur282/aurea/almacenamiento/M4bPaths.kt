package com.artur282.aurea.almacenamiento

import java.io.File

/**
 * Carpeta de audio convertido de [bookId] dentro de [audioRoot], la raíz que
 * expone `ConversionStorage.audioRoot` (`<filesDir>/audio`).
 *
 * La pantalla de detalle instancia `ConversionStorage(context.filesDir)` sólo
 * para obtener esa raíz; así el nombre de la carpeta no se duplica en la UI.
 */
internal fun bookAudioDir(audioRoot: File, bookId: String): File =
    File(audioRoot, bookId)

/**
 * Fichero de audio publicado del capítulo, con la extensión que decidió el
 * encoder en la conversión: `.m4a` (API 26–28 o reserva) u `.ogg`/Opus
 * (API 29+). Devuelve `null` si no hay ninguno.
 */
internal fun chapterAudioFile(audioDir: File, chapterIndex: Int): File? {
    for (extension in AUDIO_EXTENSIONS) {
        val file = File(audioDir, "$chapterIndex.$extension")
        if (file.isFile) return file
    }
    return null
}

private val AUDIO_EXTENSIONS = listOf("m4a", "ogg", "opus")
