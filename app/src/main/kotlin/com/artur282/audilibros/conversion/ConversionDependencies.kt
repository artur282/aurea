package com.artur282.audilibros.conversion

import com.artur282.audilibros.data.ConversionJobRepository
import com.artur282.audilibros.tts.TtsConfig
import com.artur282.audilibros.tts.TtsEngine

/**
 * Dependencias del Worker de conversión, inyectadas por el `WorkerFactory`.
 *
 * La normalización la hace [chapters], que consulta el diccionario de
 * pronunciación vigente: editar el diccionario afecta a la próxima conversión,
 * no a los capítulos ya convertidos.
 *
 * **Coste:** [engineFactory] construye un [TtsEngine] nuevo por capítulo; en el
 * emulador eso cuesta ~21 s por capítulo. Compartir o abaratar el motor es
 * territorio de la fase 6.
 *
 * **Voz:** [voiceIdForBook] y [defaultVoiceId] alimentan la precedencia
 * `book.voiceId` → voz por defecto de Ajustes → primera instalada (ver
 * `VoiceSelection`). Los tests que no prueban la voz los dejan en `null`.
 *
 * @param engineFactory construye el motor a partir de la voz resuelta; los
 *   tests pueden sustituirlo, pero por defecto es el motor real de `:tts`.
 * @param recordDuration persiste la duración publicada en `chapters.durationMs`
 *   (el desalojo al 90 % y los porcentajes de la UI dependen de ella).
 */
class ConversionDependencies(
    val jobs: ConversionJobRepository,
    val chapters: ChapterSource,
    val storage: ConversionStorage,
    val engineFactory: (TtsConfig) -> TtsEngine = { config -> TtsEngine(config) },
    val voiceIdForBook: suspend (bookId: String) -> String? = { null },
    val defaultVoiceId: suspend () -> String? = { null },
    val recordDuration: suspend (bookId: String, chapterIndex: Int, durationMs: Long) -> Unit =
        { _, _, _ -> },
)
