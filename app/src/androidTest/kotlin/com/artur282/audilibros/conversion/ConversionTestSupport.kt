package com.artur282.audilibros.conversion

import android.content.Context
import androidx.room.Room
import androidx.work.workDataOf
import androidx.work.testing.TestListenableWorkerBuilder
import com.artur282.audilibros.core.model.ExtractedChapter
import com.artur282.audilibros.core.model.Utterance
import com.artur282.audilibros.core.text.BookSegmenter
import com.artur282.audilibros.data.AudilibrosDatabase
import com.artur282.audilibros.data.BookEntity
import com.artur282.audilibros.data.ConversionJobRepository
import com.artur282.audilibros.voz.VoiceResolver
import java.io.File
import kotlinx.coroutines.runBlocking
import org.junit.Assume.assumeTrue

/**
 * Piezas compartidas por los tests instrumentados de la cola de conversión: la
 * base de datos en memoria, el capítulo mínimo de 3 frases, la comprobación de
 * que la voz real está provisionada y la factoría de Workers que usa
 * `work-testing` para construir el Worker sin WorkManager.
 */
internal object ConversionTestSupport {

    const val BOOK_ID = "libro-de-prueba"
    const val CHAPTER_INDEX = 0

    /**
     * Abre una cola en memoria con el libro padre ya dado de alta: desde la v2
     * `conversion_jobs` tiene FK a `books` y encolar sin esa fila viola la
     * restricción. El test cierra la base de datos en su `@After`.
     */
    fun openRepository(context: Context): Pair<AudilibrosDatabase, ConversionJobRepository> {
        val database = Room.inMemoryDatabaseBuilder(context, AudilibrosDatabase::class.java).build()
        registerBook(database, BOOK_ID)
        return database to ConversionJobRepository(database.conversionJobDao())
    }

    /** Alta del libro padre que exige la FK de `conversion_jobs`. */
    fun registerBook(database: AudilibrosDatabase, bookId: String) = runBlocking {
        database.bookDao().insert(
            BookEntity(
                id = bookId,
                title = bookId,
                sourcePath = "sources/$bookId.epub",
                addedAt = 0,
            ),
        )
    }

    /** Capítulo mínimo con 3 frases reales (las que exige el brief de T5). */
    fun threeUtterances(chapterIndex: Int = CHAPTER_INDEX): List<Utterance> =
        BookSegmenter.segment(
            ExtractedChapter(
                index = chapterIndex,
                title = "Capítulo mínimo",
                paragraphs = listOf(
                    "En un lugar de la Mancha, de cuyo nombre no quiero acordarme. " +
                        "No ha mucho tiempo que vivía un hidalgo de los de lanza en " +
                        "astillero. Tenía en su casa una ama que pasaba de los cuarenta.",
                ),
            ),
        )

    fun storage(context: Context, name: String): ConversionStorage =
        ConversionStorage(File(context.filesDir, name))

    /**
     * Sin voz provisionada, la conversión real no puede correr: se intenta
     * copiar de `/data/local/tmp/voce` y, si tampoco está, el test se salta.
     */
    fun assumeVoiceProvisioned(context: Context) {
        val provisioned = VoiceTestProvisioning(context).ensure()
        assumeTrue(
            "No hay voz con las 3 piezas (.onnx + tokens.txt + espeak-ng-data/) en " +
                VoiceResolver.roots(context).joinToString("; ") { it.absolutePath } +
                " ni en /data/local/tmp/voce; provisiona con adb push y vuelve a lanzar",
            provisioned,
        )
    }

    /** Construye el Worker con las dependencias del test, sin pasar por WorkManager. */
    fun buildWorker(
        context: Context,
        dependencies: ConversionDependencies,
        bookId: String = BOOK_ID,
        chapterIndex: Int = CHAPTER_INDEX,
    ): ChapterWorker =
        TestListenableWorkerBuilder<ChapterWorker>(context)
            .setInputData(
                workDataOf(
                    ChapterWorker.KEY_BOOK_ID to bookId,
                    ChapterWorker.KEY_CHAPTER_INDEX to chapterIndex,
                ),
            )
            .setWorkerFactory(ChapterWorkerFactory(dependencies))
            .build()
}
