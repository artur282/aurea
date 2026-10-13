package com.artur282.audilibros.playback

import android.net.Uri
import android.os.Bundle
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import java.io.File

/**
 * Referencia que viaja dentro de cada [MediaItem] para que el servicio sepa,
 * sin volver a consultar la cola, qué libro, capítulo y sidecar suenan.
 */
data class PlaybackChapterRef(
    val bookId: String,
    val chapterIndex: Int,
    val sidecarPath: String?,
)

/**
 * Traduce un [QueuedChapter] (dominio, JVM puro) al [MediaItem] que Media3
 * reproduce: la URI apunta al fichero de audio publicado y los extras llevan
 * la referencia del capítulo para el guardado del progreso.
 */
internal fun QueuedChapter.toMediaItem(
    tituloLibro: String? = null,
    portada: File? = null,
): MediaItem = MediaItem.Builder()
    .setMediaId("$bookId:$chapterIndex")
    .setUri(Uri.fromFile(File(audioPath)))
    .setMediaMetadata(
        MediaMetadata.Builder()
            .setTitle(title)
            .apply {
                tituloLibro?.let(::setArtist)
                portada?.takeIf(File::isFile)?.let { setArtworkUri(Uri.fromFile(it)) }
            }
            .setExtras(
                Bundle().apply {
                    putString(EXTRA_BOOK_ID, bookId)
                    putInt(EXTRA_CHAPTER_INDEX, chapterIndex)
                    putString(EXTRA_SIDECAR_PATH, sidecarPath)
                },
            )
            .build(),
    )
    .build()

/** Devuelve la referencia del capítulo o `null` si el item no la trae. */
internal fun MediaItem.chapterRef(): PlaybackChapterRef? {
    val extras = mediaMetadata.extras ?: return null
    val bookId = extras.getString(EXTRA_BOOK_ID) ?: return null
    if (!extras.containsKey(EXTRA_CHAPTER_INDEX)) return null
    return PlaybackChapterRef(
        bookId = bookId,
        chapterIndex = extras.getInt(EXTRA_CHAPTER_INDEX),
        sidecarPath = extras.getString(EXTRA_SIDECAR_PATH),
    )
}

private const val EXTRA_BOOK_ID = "com.artur282.audilibros.bookId"
private const val EXTRA_CHAPTER_INDEX = "com.artur282.audilibros.chapterIndex"
private const val EXTRA_SIDECAR_PATH = "com.artur282.audilibros.sidecarPath"
