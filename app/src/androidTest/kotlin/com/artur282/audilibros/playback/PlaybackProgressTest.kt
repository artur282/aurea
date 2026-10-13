package com.artur282.audilibros.playback

import android.content.Context
import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.artur282.audilibros.conversion.ConversionStorage
import com.artur282.audilibros.conversion.ConversionTestSupport
import com.artur282.audilibros.tts.ChapterConverter
import com.artur282.audilibros.core.model.SidecarJson
import com.artur282.audilibros.core.readalong.ReadAlongIndex
import com.artur282.audilibros.data.AudilibrosDatabase
import com.artur282.audilibros.data.BookEntity
import com.artur282.audilibros.data.ProgressRepository
import com.artur282.audilibros.tts.TtsEngine
import com.artur282.audilibros.voz.VoiceResolver
import java.io.File
import kotlin.math.abs
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Aceptación de la reanudación: convierte un capítulo real de 3 frases, guarda
 * la posición con [PlaybackProgressWriter] y el sidecar reales y comprueba que
 * el punto guardado resuelve a la frase correcta con tolerancia de ±1 frase.
 *
 * Usa el motor y el sidecar reales (voz provisionada en `/data/local/tmp/voce`
 * o en las raíces de la app) y una base Room en memoria; sin voz se salta.
 */
@RunWith(AndroidJUnit4::class)
class PlaybackProgressTest {

    private val context: Context = InstrumentationRegistry.getInstrumentation().targetContext
    private lateinit var database: AudilibrosDatabase
    private lateinit var storageRoot: File

    @Before
    fun abrirBaseYAlmacen() {
        database = Room.inMemoryDatabaseBuilder(context, AudilibrosDatabase::class.java).build()
        storageRoot = File(context.filesDir, STORAGE_DIR).apply { deleteRecursively() }
    }

    @After
    fun limpiar() {
        database.close()
        storageRoot.deleteRecursively()
    }

    @Test
    fun laPosicionGuardadaResuelveLaFraseCorrectaDentroDeMasMenosUna() = runBlocking {
        ConversionTestSupport.assumeVoiceProvisioned(context)
        database.bookDao().insert(
            BookEntity(
                id = BOOK_ID,
                title = BOOK_ID,
                sourcePath = "sources/$BOOK_ID.epub",
                addedAt = 0,
            ),
        )
        val storage = ConversionStorage(storageRoot)
        val utterances = ConversionTestSupport.threeUtterances()
        val config = requireNotNull(VoiceResolver.resolve(context)) {
            "No hay voz resoluble pese a la provisión"
        }

        lateinit var sidecarFile: File
        TtsEngine(config).use { engine ->
            val audioPath = storage.audioFile(BOOK_ID, CHAPTER_INDEX, engine.sampleRate)
            ChapterConverter().convert(
                chapterIndex = CHAPTER_INDEX,
                utterances = utterances,
                voiceName = config.modelPath.parentFile?.name ?: "voz",
                audioPath = audioPath,
                engine = engine,
            )
            sidecarFile = File(audioPath.parentFile, audioPath.nameWithoutExtension + ".json")
        }
        assertTrue("No se publicó el sidecar real", sidecarFile.isFile)
        val index = ReadAlongIndex.of(SidecarJson.parse(sidecarFile.readText()))
        assertEquals(3, index.size)

        val progress = ProgressRepository(database.progressDao())
        val writer = PlaybackProgressWriter(
            progress = progress,
            scope = CoroutineScope(Dispatchers.IO),
            dispatcher = Dispatchers.IO,
            clock = System::currentTimeMillis,
        )

        listOf(0, 1, 2).forEach { esperada ->
            val posicion = (index.startOf(esperada) + index.endOf(esperada)) / 2
            writer.saveNow(
                bookId = BOOK_ID,
                chapterIndex = CHAPTER_INDEX,
                sidecarPath = sidecarFile.absolutePath,
                positionMs = posicion,
            )

            val guardado = requireNotNull(progress.find(BOOK_ID)) {
                "El progreso no se persistió para la frase $esperada"
            }
            assertEquals(
                "La posición $posicion ms debía resolver a la frase $esperada",
                esperada,
                guardado.sentenceIndex,
            )
            val reanudada = index.utteranceAt(index.startOf(guardado.sentenceIndex))
            assertTrue(
                "Reanudar en la frase ${guardado.sentenceIndex} cayó en la $reanudada; " +
                    "se tolera ±1",
                abs(reanudada - guardado.sentenceIndex) <= 1,
            )
        }
    }

    private companion object {
        const val BOOK_ID = "libro-reanudacion"
        const val CHAPTER_INDEX = 0
        const val STORAGE_DIR = "playback-progress-test"
    }
}
