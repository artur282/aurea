package com.artur282.audilibros.playback

import android.content.Context
import android.net.Uri
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.artur282.audilibros.conversion.ConversionStorage
import com.artur282.audilibros.conversion.ConversionTestSupport
import com.artur282.audilibros.data.ChapterEntity
import com.artur282.audilibros.data.ConversionJobEntity
import com.artur282.audilibros.data.JobState
import com.artur282.audilibros.tts.ChapterConverter
import com.artur282.audilibros.tts.TtsEngine
import com.artur282.audilibros.voz.VoiceResolver
import java.io.File
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Regresión del bug «los capítulos recién convertidos no suenan»: un capítulo
 * real sintetizado con la voz provisionada entra en la cola (`DONE`) y su Ogg
 * publica, decodifica y llega a `STATE_READY` en un `ExoPlayer` real.
 */
@RunWith(AndroidJUnit4::class)
class ChapterPlaybackRegressionTest {

    private val context: Context = InstrumentationRegistry.getInstrumentation().targetContext

    @After
    fun tearDown() {
        File(context.filesDir, TEST_DIR).deleteRecursively()
    }

    @Test
    fun unCapituloRecienConvertidoEntraEnLaColaYSuenaEnExoPlayer() {
        ConversionTestSupport.assumeVoiceProvisioned(context)
        val utterances = ConversionTestSupport.threeUtterances()
        val config = VoiceResolver.resolve(context)!!
        val storage = ConversionTestSupport.storage(context, TEST_DIR)
        val bookId = ConversionTestSupport.BOOK_ID
        val chapterIndex = ConversionTestSupport.CHAPTER_INDEX

        val audioPath: File
        val result = runBlocking {
            TtsEngine(config).use { engine ->
                audioPath = storage.audioFile(bookId, chapterIndex, engine.sampleRate)
                ChapterConverter().convert(
                    chapterIndex = chapterIndex,
                    utterances = utterances,
                    voiceName = "prueba",
                    audioPath = audioPath,
                    engine = engine,
                )
            }
        }
        assertTrue("La conversión no publicó audio", audioPath.isFile)

        val queue = PlaybackQueue.of(
            bookId = bookId,
            jobs = listOf(
                ConversionJobEntity(
                    bookId = bookId,
                    chapterIndex = chapterIndex,
                    state = JobState.DONE,
                    progress = 100,
                    audioPath = result.audioPath.absolutePath,
                    sidecarPath = result.sidecarPath.absolutePath,
                    updatedAt = 1,
                ),
            ),
            chapters = listOf(
                ChapterEntity(bookId = bookId, index = chapterIndex, title = "Uno", charCount = 100),
            ),
            progress = null,
        )
        assertTrue(
            "El capítulo recién convertido no entró en la cola: ${queue.chapters}",
            queue.chapters.any { it.chapterIndex == chapterIndex },
        )

        val ready = prepareUntilReady(File(queue.chapters.first().audioPath))
        assertTrue("El Ogg convertido no llegó a STATE_READY en ExoPlayer", ready)
    }

    private fun prepareUntilReady(audio: File): Boolean {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val ready = AtomicBoolean(false)
        val failed = AtomicBoolean(false)
        val latch = CountDownLatch(1)
        var player: ExoPlayer? = null

        instrumentation.runOnMainSync {
            player = ExoPlayer.Builder(context).build().apply {
                addListener(
                    object : Player.Listener {
                        override fun onPlaybackStateChanged(playbackState: Int) {
                            if (playbackState == Player.STATE_READY) {
                                ready.set(true)
                                latch.countDown()
                            }
                        }

                        override fun onPlayerError(error: PlaybackException) {
                            failed.set(true)
                            latch.countDown()
                        }
                    },
                )
                setMediaItem(MediaItem.fromUri(Uri.fromFile(audio)))
                prepare()
            }
        }

        val completed = latch.await(PREPARE_TIMEOUT_SECONDS, TimeUnit.SECONDS)
        instrumentation.runOnMainSync { player?.release() }
        check(!failed.get()) { "ExoPlayer falló al preparar $audio" }
        return completed && ready.get()
    }

    private companion object {
        const val TEST_DIR = "chapter-playback-regression"
        const val PREPARE_TIMEOUT_SECONDS = 30L
    }
}
