package com.artur282.audilibros.player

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
import com.artur282.audilibros.data.ConversionJobEntity
import com.artur282.audilibros.data.ConversionJobRepository
import com.artur282.audilibros.data.JobState
import com.artur282.audilibros.playback.PlayerUiState
import com.artur282.audilibros.tts.TtsEngine
import com.artur282.audilibros.voz.VoiceResolver
import java.io.File
import kotlin.math.abs
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Aceptación del read-along: con un sidecar real generado por el motor, tocar
 * una frase busca su `startMs` y el resaltado sigue la posición publicada.
 *
 * **Alcance declarado:** usa un controlador de reproducción de mentira
 * ([RecordingPlaybackController]) y el [ReadAlongIndex] real sobre un sidecar
 * real; no arranca el servicio Media3 (arrancarlo en instrumentación es
 * frágil). La tolerancia de ±300 ms se comprueba contra el `startMs` real del
 * sidecar, que es el contrato que rompería un desajuste de tiempos.
 */
@RunWith(AndroidJUnit4::class)
class ReadAlongAceptacionTest {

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
    fun tocarUnaFraseRealBuscaSuStartMsDentroDeTrescientosMs() = runBlocking {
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
        val config = requireNotNull(VoiceResolver.resolve(context)) {
            "No hay voz resoluble pese a la provisión"
        }

        lateinit var sidecarFile: File
        TtsEngine(config).use { engine ->
            val audioPath = storage.audioFile(BOOK_ID, CHAPTER_INDEX, engine.sampleRate)
            ChapterConverter().convert(
                chapterIndex = CHAPTER_INDEX,
                utterances = ConversionTestSupport.threeUtterances(),
                voiceName = config.modelPath.parentFile?.name ?: "voz",
                audioPath = audioPath,
                engine = engine,
            )
            sidecarFile = File(audioPath.parentFile, audioPath.nameWithoutExtension + ".json")
        }
        val sidecar = SidecarJson.parse(sidecarFile.readText())
        val index = ReadAlongIndex.of(sidecar)
        assertEquals(3, index.size)
        database.conversionJobDao().insertAll(
            listOf(
                ConversionJobEntity(
                    bookId = BOOK_ID,
                    chapterIndex = CHAPTER_INDEX,
                    state = JobState.DONE,
                    progress = 100,
                    attempts = 1,
                    audioPath = sidecarFile.absolutePath.replace(".json", ".ogg"),
                    sidecarPath = sidecarFile.absolutePath,
                    updatedAt = 0,
                ),
            ),
        )

        val playback = RecordingPlaybackController(PlayerUiState(bookId = BOOK_ID))
        val viewModel = ReadAlongViewModel(
            bookId = BOOK_ID,
            playback = playback,
            jobs = ConversionJobRepository(database.conversionJobDao()),
        )

        esperar("el sidecar real no cargó") {
            viewModel.uiState.value.paragraphs.sumOf { it.utterances.size } == 3
        }

        val frase = sidecar.utterances[1]
        viewModel.onFraseTap(frase.startMs)

        val buscado = requireNotNull(playback.seeks.lastOrNull()) {
            "El toque no llegó al controlador"
        }
        assertTrue(
            "Se buscó $buscado ms y la frase empieza en ${frase.startMs} ms " +
                "(tolerancia ±$TOLERANCIA_MS ms)",
            abs(buscado - frase.startMs) <= TOLERANCIA_MS,
        )

        playback.publicar(
            PlayerUiState(bookId = BOOK_ID, positionMs = frase.startMs + MARGEN_MS),
        )
        esperar("El resaltado no siguió la posición") {
            viewModel.uiState.value.activeIndex == frase.index
        }
    }

    private suspend fun esperar(mensaje: String, predicado: () -> Boolean) {
        val limite = System.currentTimeMillis() + TIMEOUT_MS
        while (System.currentTimeMillis() < limite) {
            if (predicado()) return
            Thread.sleep(POLL_MS)
        }
        throw AssertionError("Tiempo agotado: $mensaje")
    }

    /** Doble del controlador: registra los seeks y publica posición. */
    private class RecordingPlaybackController(initial: PlayerUiState) : PlaybackController {

        private val _state = MutableStateFlow(initial)
        override val state: StateFlow<PlayerUiState> = _state
        val seeks = mutableListOf<Long>()

        override fun play(bookId: String) = Unit

        override fun playFrom(bookId: String, chapterIndex: Int, positionMs: Long) = Unit

        override fun toggle() = Unit

        override fun seekTo(positionMs: Long) {
            seeks += positionMs
            _state.value = _state.value.copy(positionMs = positionMs)
        }

        override fun next() = Unit

        override fun previous() = Unit

        override fun setSpeed(speed: Float) = Unit

        override fun seekToChapter(chapterIndex: Int) = Unit

        override fun setVolume(volume: Float) = Unit

        override suspend fun stopIfCurrent(bookId: String) = Unit

        fun publicar(estado: PlayerUiState) {
            _state.value = estado
        }
    }

    private companion object {
        const val BOOK_ID = "libro-read-along"
        const val CHAPTER_INDEX = 0
        const val STORAGE_DIR = "read-along-aceptacion"
        const val TOLERANCIA_MS = 300L
        const val MARGEN_MS = 50L
        const val TIMEOUT_MS = 30_000L
        const val POLL_MS = 100L
    }
}
