package com.artur282.aurea.player

import com.artur282.aurea.playback.PlayerUiState
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update

/**
 * Doble en memoria de [PlaybackController] para los tests JVM del ViewModel:
 * registra cada llamada y permite publicar estado como haría Media3.
 */
internal class FakePlaybackController(
    initial: PlayerUiState = PlayerUiState(),
) : PlaybackController {

    private val _state = MutableStateFlow(initial)
    override val state: StateFlow<PlayerUiState> = _state

    val librosReproducidos = mutableListOf<String>()
    val iniciosDesde = mutableListOf<Triple<String, Int, Long>>()
    val seeks = mutableListOf<Long>()
    val velocidades = mutableListOf<Float>()
    val capitulosBuscados = mutableListOf<Int>()
    val volumenes = mutableListOf<Float>()
    val librosDetenidos = mutableListOf<String>()
    var toggles = 0
    var siguientes = 0
    var anteriores = 0

    /** Personaliza qué estado publica [play] (posición de reanudación, etc.). */
    var alReproducir: ((String) -> Unit)? = null

    override fun play(bookId: String) {
        librosReproducidos += bookId
        alReproducir?.invoke(bookId)
        _state.update { it.copy(bookId = bookId, hasMedia = true) }
    }

    /** Registra el arranque explícito y publica la misma transición que [play]. */
    override fun playFrom(bookId: String, chapterIndex: Int, positionMs: Long) {
        iniciosDesde += Triple(bookId, chapterIndex, positionMs)
        _state.update {
            it.copy(
                bookId = bookId,
                chapterIndex = chapterIndex,
                positionMs = positionMs,
                hasMedia = true,
            )
        }
    }

    override fun toggle() {
        toggles += 1
        _state.update { it.copy(isPlaying = !it.isPlaying) }
    }

    override fun stop() {
        _state.value = PlayerUiState()
    }

    override fun seekTo(positionMs: Long) {
        seeks += positionMs
        _state.update { it.copy(positionMs = positionMs) }
    }

    override fun next() {
        siguientes += 1
    }

    override fun previous() {
        anteriores += 1
    }

    override fun setSpeed(speed: Float) {
        velocidades += speed
        _state.update { it.copy(speed = speed) }
    }

    override fun seekToChapter(chapterIndex: Int) {
        capitulosBuscados += chapterIndex
        _state.update { it.copy(chapterIndex = chapterIndex, positionMs = 0L) }
    }

    override fun setVolume(volume: Float) {
        volumenes += volume
    }

    /**
     * Igual que el reproductor real: si [bookId] es el que suena, detiene y
     * limpia el estado; con otro libro en curso sólo deja constancia.
     */
    override suspend fun stopIfCurrent(bookId: String) {
        librosDetenidos += bookId
        if (_state.value.bookId == bookId) {
            _state.value = PlayerUiState()
        }
    }

    /** Publica un cambio de estado como haría el reproductor real. */
    fun emitir(cambio: PlayerUiState.() -> PlayerUiState) {
        _state.update(cambio)
    }
}
