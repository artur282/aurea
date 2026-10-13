package com.artur282.audilibros.player

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.artur282.audilibros.AudilibrosApp
import com.artur282.audilibros.core.model.SidecarJson
import com.artur282.audilibros.core.readalong.ReadAlongIndex
import com.artur282.audilibros.core.readalong.ReadAlongParagraph
import com.artur282.audilibros.data.ConversionJobRepository
import java.io.File
import java.io.IOException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Motivo honesto por el que un capítulo no enseña texto sincronizado. */
enum class AvisoReadAlong {

    /** El capítulo no tiene sidecar (sin convertir, sin fichero o sin frases). */
    SIN_SIDECAR,

    /** El sidecar existe pero no se pudo leer o parsear. */
    SIDECAR_ILEGIBLE,
}

/**
 * Estado observable del read-along: párrafos del capítulo, frase y párrafo
 * activos según la posición y si el auto-scroll sigue a la voz o está cedido.
 */
data class ReadAlongUiState(
    val paragraphs: List<ReadAlongParagraph> = emptyList(),
    val activeIndex: Int? = null,
    val activeParagraph: Int? = null,
    val autoScroll: Boolean = true,
    val aviso: AvisoReadAlong? = null,
)

/**
 * Máquina pura del auto-scroll que cede: un toque lo pausa y vuelve al vencer
 * la pausa; la pausa manual del chip sólo la levanta el propio chip.
 */
internal data class CesionAutoScroll(
    val activo: Boolean = true,
    val porToque: Boolean = false,
) {

    /** Un toque del usuario (arrastre) cede el auto-scroll [PAUSA_MS]. */
    fun tocar(): CesionAutoScroll =
        if (activo || porToque) copy(activo = false, porToque = true) else this

    /** Venció la pausa del último toque sin más gestos: vuelve a seguir. */
    fun vencerPausa(): CesionAutoScroll =
        if (porToque) copy(activo = true, porToque = false) else this

    /** El chip fija el auto-scroll a mano: ni vence ni lo pisa un toque. */
    fun fijar(activar: Boolean): CesionAutoScroll = copy(activo = activar, porToque = false)
}

/**
 * Dueño del read-along: carga el sidecar del capítulo activo (el que suena) en
 * [io], lo indexa con [ReadAlongIndex] y resuelve la frase activa con cada
 * posición que publica [PlaybackController].
 *
 * El texto sale del sidecar —frases normalizadas, que es exactamente lo que
 * suena— y nunca se inventa: si falta o no parsea, el estado lleva un
 * [AvisoReadAlong] sin resaltado. El auto-scroll cede con los gestos del
 * usuario ([onInteraccionUsuario]) y vuelve solo tras [PAUSA_AUTO_SCROLL_MS] o
 * al pulsar el chip ([onAutoScroll]).
 */
class ReadAlongViewModel(
    private val bookId: String,
    private val playback: PlaybackController,
    private val jobs: ConversionJobRepository,
    private val io: CoroutineDispatcher = Dispatchers.IO,
) : ViewModel() {

    private val _uiState = MutableStateFlow(ReadAlongUiState())
    val uiState: StateFlow<ReadAlongUiState> = _uiState.asStateFlow()

    private var posicionMs = 0L
    private var indice: ReadAlongIndex? = null
    private var parrafoDeFrase: IntArray = IntArray(0)
    private var cesion = CesionAutoScroll()
    private var reanudarAutoScroll: Job? = null

    init {
        observarCapitulo()
        observarPosicion()
    }

    /** Salta a [startMs]: el toque en una frase busca su tramo de audio. */
    fun onFraseTap(startMs: Long) = playback.seekTo(startMs.coerceAtLeast(0))

    /**
     * Un gesto del usuario en la lista: el auto-scroll cede y vuelve solo
     * [PAUSA_AUTO_SCROLL_MS] después del último toque.
     */
    fun onInteraccionUsuario() {
        cesion = cesion.tocar()
        publicarAutoScroll()
        reanudarAutoScroll?.cancel()
        reanudarAutoScroll = null
        if (!cesion.porToque) return
        reanudarAutoScroll = viewModelScope.launch {
            delay(PAUSA_AUTO_SCROLL_MS)
            cesion = cesion.vencerPausa()
            publicarAutoScroll()
        }
    }

    /** El chip: fija el auto-scroll a mano (reanudar o pausar). */
    fun onAutoScroll(activar: Boolean) {
        reanudarAutoScroll?.cancel()
        reanudarAutoScroll = null
        cesion = cesion.fijar(activar)
        publicarAutoScroll()
    }

    private fun observarCapitulo() {
        viewModelScope.launch {
            estadoDelLibro()
                .map { it.chapterIndex }
                .distinctUntilChanged()
                .collect { capitulo -> cargarCapitulo(capitulo) }
        }
    }

    private fun observarPosicion() {
        viewModelScope.launch {
            estadoDelLibro().collect { reproductor ->
                posicionMs = reproductor.positionMs
                actualizarFraseActiva()
            }
        }
    }

    private fun estadoDelLibro() =
        playback.state.filter { it.bookId == null || it.bookId == bookId }

    private suspend fun cargarCapitulo(chapterIndex: Int) {
        olvidarCapitulo()
        val sidecarPath = jobs.find(bookId, chapterIndex)?.sidecarPath
        if (sidecarPath.isNullOrBlank()) {
            _uiState.update { it.copy(aviso = AvisoReadAlong.SIN_SIDECAR) }
            return
        }
        withContext(io) { leerIndice(sidecarPath) }.fold(
            onSuccess = ::publicarIndice,
            onFailure = {
                _uiState.update { it.copy(aviso = AvisoReadAlong.SIDECAR_ILEGIBLE) }
            },
        )
    }

    private fun olvidarCapitulo() {
        indice = null
        parrafoDeFrase = IntArray(0)
        _uiState.update {
            it.copy(paragraphs = emptyList(), activeIndex = null, activeParagraph = null, aviso = null)
        }
    }

    private fun leerIndice(sidecarPath: String): Result<ReadAlongIndex> = try {
        Result.success(ReadAlongIndex.of(SidecarJson.parse(File(sidecarPath).readText())))
    } catch (error: IOException) {
        Result.failure(error)
    } catch (error: IllegalArgumentException) {
        Result.failure(error)
    }

    private fun publicarIndice(nuevo: ReadAlongIndex) {
        if (nuevo.size == 0) {
            _uiState.update { it.copy(aviso = AvisoReadAlong.SIN_SIDECAR) }
            return
        }
        val parrafos = nuevo.paragraphs()
        parrafoDeFrase = IntArray(nuevo.size).also { porFrase ->
            parrafos.forEachIndexed { posicion, parrafo ->
                parrafo.utterances.forEach { frase -> porFrase[frase.index] = posicion }
            }
        }
        indice = nuevo
        _uiState.update { it.copy(paragraphs = parrafos, aviso = null) }
        actualizarFraseActiva()
    }

    private fun actualizarFraseActiva() {
        val activo = indice?.activeIndexAt(posicionMs)
        val parrafo = activo?.let(parrafoDeFrase::getOrNull)
        _uiState.update { it.copy(activeIndex = activo, activeParagraph = parrafo) }
    }

    private fun publicarAutoScroll() {
        _uiState.update { it.copy(autoScroll = cesion.activo) }
    }

    companion object {

        /** Tiempo que el auto-scroll cede tras un gesto del usuario. */
        const val PAUSA_AUTO_SCROLL_MS = 4_000L

        /** Cablea la pantalla con el contenedor de la app (producción). */
        fun factory(app: AudilibrosApp, bookId: String): ViewModelProvider.Factory =
            viewModelFactory {
                initializer {
                    ReadAlongViewModel(
                        bookId = bookId,
                        playback = app.playbackConnection,
                        jobs = app.conversionJobs,
                    )
                }
            }
    }
}
