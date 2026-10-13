package com.artur282.audilibros.voz

import com.artur282.audilibros.tts.TtsConfig
import java.io.File

/**
 * Resolución efectiva de la voz de una conversión: consulta la voz asignada al
 * libro y la voz por defecto de Ajustes y delega el orden en
 * [VoiceResolver.select].
 *
 * Las consultas son lambdas `suspend` para que el Worker las cablee contra los
 * repositorios reales y los tests JVM las sustituyan por dobles deterministas.
 */
class VoiceSelection(
    private val roots: List<File>,
    private val voiceIdForBook: suspend (bookId: String) -> String?,
    private val defaultVoiceId: suspend () -> String?,
) {

    /** Voz del libro [bookId] (o la de por defecto, o la primera instalada). */
    suspend fun select(bookId: String?): TtsConfig? = VoiceResolver.select(
        roots = roots,
        bookVoiceId = bookId?.let { voiceIdForBook(it) },
        defaultVoiceId = defaultVoiceId(),
    )
}
