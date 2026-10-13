package com.artur282.audilibros.player

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.artur282.audilibros.AudilibrosApp
import com.artur282.audilibros.core.readalong.ReadAlongParagraph
import com.artur282.audilibros.data.BookmarkEntity
import com.artur282.audilibros.data.BookmarkRepository
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/**
 * Dueño de los marcadores del libro: publica la lista (la más reciente
 * primero), sella la frase, el capítulo y la posición al crear, edita la nota,
 * borra por id y salta al punto marcado.
 *
 * El capítulo de un marcador nuevo sale del reproductor, que es la única
 * verdad de lo que está sonando; la frase la resuelve el read-along y llega
 * como `sentenceIndex` (ver [fraseEn], la misma semántica que el resaltado).
 * Al saltar a un marcador de otro capítulo se espera a que el reproductor
 * publique el capítulo destino antes de buscar la posición, para que el
 * read-along resalte la frase correcta.
 */
class MarcadoresViewModel(
    private val bookId: String,
    private val bookmarks: BookmarkRepository,
    private val playback: PlaybackController,
) : ViewModel() {

    /** Los marcadores del libro, el más reciente primero. */
    val marcadores: StateFlow<List<BookmarkEntity>> = bookmarks.observeForBook(bookId)
        .map(::masRecientesPrimero)
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    /**
     * Crea un marcador en la frase [sentenceIndex] y la posición [positionMs]
     * del capítulo que suena ahora, con [nota] opcional. Una frase o posición
     * negativas no son un marcador válido y se ignoran.
     */
    fun onCrear(sentenceIndex: Int, positionMs: Long, nota: String? = null) {
        if (sentenceIndex < 0 || positionMs < 0) return
        val chapterIndex = playback.state.value.chapterIndex
        viewModelScope.launch {
            bookmarks.add(
                bookId = bookId,
                chapterIndex = chapterIndex,
                sentenceIndex = sentenceIndex,
                positionMs = positionMs,
                note = normalizarNota(nota),
            )
        }
    }

    /** Borra el marcador [id] (la UI confirma antes). */
    fun onBorrar(id: Long) {
        viewModelScope.launch { bookmarks.delete(id) }
    }

    /** Cambia la nota del marcador [id]; una nota en blanco lo deja sin nota. */
    fun onActualizarNota(id: Long, nota: String?) {
        viewModelScope.launch { bookmarks.updateNote(id, normalizarNota(nota)) }
    }

    /**
     * Salta al capítulo y la posición del [marcador]. Si el capítulo no es el
     * activo, primero lo carga y espera a que el reproductor lo publique.
     */
    fun onIrA(marcador: BookmarkEntity) {
        viewModelScope.launch {
            if (playback.state.value.chapterIndex != marcador.chapterIndex) {
                playback.seekToChapter(marcador.chapterIndex)
                playback.state.first { it.chapterIndex == marcador.chapterIndex }
            }
            playback.seekTo(marcador.positionMs)
        }
    }

    private fun normalizarNota(nota: String?): String? =
        nota?.trim()?.take(MAX_CARACTERES_NOTA)?.ifEmpty { null }

    companion object {

        /** Tope de la nota personal; la UI muestra el contador. */
        const val MAX_CARACTERES_NOTA = 350

        /** Cablea la hoja con el contenedor de la app (producción). */
        fun factory(app: AudilibrosApp, bookId: String): ViewModelProvider.Factory =
            viewModelFactory {
                initializer {
                    MarcadoresViewModel(
                        bookId = bookId,
                        bookmarks = app.bookmarks,
                        playback = app.playbackConnection,
                    )
                }
            }
    }
}

/**
 * La frase que suena en [positionMs] según los párrafos del read-along: la
 * última cuyo `startMs` no supera la posición, `null` antes de la primera.
 * Misma semántica que el resaltado del read-along, para que el marcador
 * guardado apunte a la frase que se está viendo.
 */
internal fun fraseEn(paragraphs: List<ReadAlongParagraph>, positionMs: Long): Int? {
    if (positionMs < 0) return null
    val frases = paragraphs.flatMap { it.utterances }
    val primera = frases.firstOrNull() ?: return null
    if (positionMs < primera.startMs) return null
    var activa = primera.index
    var inicioActiva = primera.startMs
    frases.forEach { frase ->
        if (frase.startMs <= positionMs && frase.startMs >= inicioActiva) {
            activa = frase.index
            inicioActiva = frase.startMs
        }
    }
    return activa
}

private fun masRecientesPrimero(entidades: List<BookmarkEntity>): List<BookmarkEntity> =
    entidades.sortedWith(
        compareByDescending<BookmarkEntity> { it.createdAt }.thenByDescending { it.id },
    )
