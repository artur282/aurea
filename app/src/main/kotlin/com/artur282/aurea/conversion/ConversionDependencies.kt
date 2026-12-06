package com.artur282.aurea.conversion

import com.artur282.aurea.data.ConversionJobRepository
import com.artur282.aurea.tts.TtsConfig
import com.artur282.aurea.tts.TtsEngine
import com.artur282.aurea.tts.TtsEnginePool

/**
 * Dependencias del Worker de conversión, inyectadas por el `WorkerFactory`.
 *
 * La normalización la hace [chapters], que consulta el diccionario de
 * pronunciación vigente: editar el diccionario afecta a la próxima conversión,
 * no a los capítulos ya convertidos.
 *
 * **Coste:** [enginePool] reutiliza los motores entre capítulos de la misma
 * voz; [parallelism] decide cuántas frases se sintetizan a la vez. Con 1 el
 * comportamiento es el de un único motor en serie.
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
    val enginePool: TtsEnginePool = TtsEnginePool(1, engineFactory),
    val parallelism: Int = 1,
    val voiceIdForBook: suspend (bookId: String) -> String? = { null },
    val defaultVoiceId: suspend () -> String? = { null },
    val recordDuration: suspend (bookId: String, chapterIndex: Int, durationMs: Long) -> Unit =
        { _, _, _ -> },
)
