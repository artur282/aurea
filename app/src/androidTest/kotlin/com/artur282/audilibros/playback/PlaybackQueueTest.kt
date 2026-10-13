package com.artur282.audilibros.playback

import android.Manifest
import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.net.Uri
import android.os.Build
import androidx.media3.common.MediaItem
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.artur282.audilibros.data.ChapterEntity
import com.artur282.audilibros.data.ConversionJobEntity
import com.artur282.audilibros.data.JobState
import com.artur282.audilibros.data.ProgressEntity
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Contrato instrumentado de la cola de reproducción: la cola encola sólo los
 * capítulos `DONE` con audio y sidecar, el punto de reanudación sale del
 * `ProgressEntity`, y cada [QueuedChapter] se traduce a un [MediaItem] cuya URI
 * apunta al fichero de audio real y cuyos extras devuelven el capítulo para que
 * el servicio sepa qué sidecar leer.
 *
 * Además comprueba la declaración del [PlaybackService] en el manifiesto
 * (`mediaPlayback` y su permiso): sin ella un `MediaSessionService` no arranca
 * en Android 14+.
 */
@RunWith(AndroidJUnit4::class)
class PlaybackQueueTest {

    private val context: Context = InstrumentationRegistry.getInstrumentation().targetContext

    @Test
    fun laColaSoloEncolaCapitulosDoneYRestauraElProgreso() {
        val cola = PlaybackQueue.of(
            bookId = BOOK_ID,
            jobs = listOf(
                trabajo(0, JobState.DONE, "audio/0.ogg", "audio/0.json"),
                trabajo(1, JobState.RUNNING),
                trabajo(2, JobState.DONE, "audio/2.ogg", "audio/2.json"),
                trabajo(3, JobState.PENDING),
                trabajo(4, JobState.EVICTED),
            ),
            chapters = listOf(
                ChapterEntity(BOOK_ID, 0, "Uno", 100),
                ChapterEntity(BOOK_ID, 2, "Tres", 100),
            ),
            progress = ProgressEntity(BOOK_ID, 2, 4, 42_000, 1L),
        )

        assertEquals(listOf(0, 2), cola.chapters.map { it.chapterIndex })
        assertEquals(1, cola.startIndex)
        assertEquals(42_000L, cola.startPositionMs)
    }

    @Test
    fun cadaCapituloSeTraduceAUnMediaItemConUriTituloYExtras() {
        val capitulo = QueuedChapter(
            bookId = BOOK_ID,
            chapterIndex = 3,
            title = "Tres",
            audioPath = File(context.filesDir, "audio/libro/3.ogg").absolutePath,
            sidecarPath = File(context.filesDir, "audio/libro/3.json").absolutePath,
        )

        val item = capitulo.toMediaItem()

        assertEquals("$BOOK_ID:3", item.mediaId)
        assertEquals(Uri.fromFile(File(capitulo.audioPath)), item.localConfiguration?.uri)
        assertEquals("Tres", item.mediaMetadata.title.toString())
        assertEquals(
            PlaybackChapterRef(BOOK_ID, 3, capitulo.sidecarPath),
            item.chapterRef(),
        )
    }

    @Test
    fun unMediaItemAjenoNoTieneReferenciaDeCapitulo() {
        assertNull(MediaItem.fromUri("https://ejemplo.test/audio.mp3").chapterRef())
    }

    @Test
    fun elServicioDeReproduccionEstaDeclarado() {
        val component = ComponentName(context, PlaybackService::class.java)
        val info = context.packageManager.getServiceInfo(component, 0)
        assertTrue(info.exported)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            assertTrue(
                info.foregroundServiceType and ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK != 0,
            )
        }
    }

    @Test
    fun elPermisoDeReproduccionEnPrimerPlanoEstaDeclarado() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            return
        }
        assertEquals(
            PackageManager.PERMISSION_GRANTED,
            context.packageManager.checkPermission(
                Manifest.permission.FOREGROUND_SERVICE_MEDIA_PLAYBACK,
                context.packageName,
            ),
        )
    }

    private fun trabajo(
        index: Int,
        state: JobState,
        audioPath: String? = null,
        sidecarPath: String? = null,
    ) = ConversionJobEntity(
        bookId = BOOK_ID,
        chapterIndex = index,
        state = state,
        audioPath = audioPath,
        sidecarPath = sidecarPath,
        updatedAt = index.toLong(),
    )

    private companion object {
        const val BOOK_ID = "libro"
    }
}
