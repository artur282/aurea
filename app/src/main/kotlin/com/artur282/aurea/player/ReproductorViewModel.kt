package com.artur282.aurea.player

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.artur282.aurea.AureaApp
import com.artur282.aurea.data.BookRepository
import com.artur282.aurea.data.ChapterEntity
import com.artur282.aurea.data.ChapterRepository
import com.artur282.aurea.data.ConversionJobEntity
import com.artur282.aurea.data.ConversionJobRepository
import com.artur282.aurea.data.JobState
import com.artur282.aurea.data.settings.AjustesDeReproduccion
import kotlin.math.roundToInt
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Temporizador de apagado del reproductor: inactivo, cuenta atrás en minutos
 * (5/15/30/45/60), parada al terminar el capítulo en curso o parada al terminar
 * la frase activa del read-along.
 */
sealed interface TemporizadorApagado {

    /** Sin temporizador. */
    data object Inactivo : TemporizadorApagado

    /**
     * Cuenta atrás de [minutos]; al llegar a cero pausa. [minutos] tiene que
     * ser una de las duraciones ofrecidas por la UI.
     */
    data class Duracion(val minutos: Int) : TemporizadorApagado {
        init {
            require(minutos in MINUTOS_VALIDOS) {
                "El temporizador sólo admite $MINUTOS_VALIDOS minutos: $minutos"
            }
        }

        companion object {
            val MINUTOS_VALIDOS = setOf(5, 15, 30, 45, 60)
        }
    }

    /** Pausa en cuanto suene el cambio al capítulo siguiente. */
    data object FinDeCapitulo : TemporizadorApagado

    /**
     * Pausa al terminar la frase activa del read-along, nunca a mitad de
     * palabra. La pantalla calcula su `endMs` y se lo pasa a
     * [ReproductorViewModel.onSleepFinDeFrase]; sin frase activa la opción se
     * deshabilita (y [ReproductorViewModel.onSleep] cae a fin de capítulo).
     */
    data object FinDeFrase : TemporizadorApagado
}

/**
 * Un capítulo del libro tal y como lo pintan las hojas de capítulos y cola.
 * Sólo los `DONE` publicados son [navigable]; el resto muestra su estado.
 */
data class ChapterItem(
    val index: Int,
    val title: String,
    val state: JobState?,
    val progress: Int,
    val durationMs: Long?,
) {
    val navigable: Boolean get() = state == JobState.DONE
}

/**
 * Estado observable de la pantalla del reproductor. Es el espejo de
 * `playback.PlayerUiState` (T2) más lo que sólo vive en la pantalla: metadatos
 * del libro, capítulos, ajustes persistidos y temporizador de apagado.
 */
data class ReproductorUiState(
    val bookId: String = "",
    val chapterIndex: Int = 0,
    val chapterTitle: String? = null,
    val bookTitle: String? = null,
    val author: String? = null,
    val coverPath: String? = null,
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    val isPlaying: Boolean = false,
    val speed: Float = AjustesDeReproduccion.VELOCIDAD_POR_DEFECTO,
    val hasMedia: Boolean = false,
    val error: String? = null,
    val sleepRestanteMs: Long? = null,
    val sleepActivo: TemporizadorApagado = TemporizadorApagado.Inactivo,
    val fadeActivo: Boolean = false,
    val rebobinadoSegundos: Int = AjustesDeReproduccion.REBOBINADO_POR_DEFECTO,
    val pocketMode: Boolean = false,
    val chapters: List<ChapterItem> = emptyList(),
    val historial: List<Salto> = emptyList(),
    val puedeVolver: Boolean = false,
)

/**
 * Dueño de la pantalla del reproductor: arranca la cola del libro (o la deja
 * sonar si ya estaba), rebobina al reanudar, espeja el estado de Media3, mapea
 * los capítulos a filas navegables y programa el temporizador de apagado.
 *
 * El rebobinado al abrir un libro sigue el ajuste manual de
 * [AjustesDeReproduccion]. Al reanudar una pausa dentro de la pantalla manda
 * [SmartRewindPolicy]: sólo tras más de diez minutos —o una reconexión de
 * auriculares— y hacia el inicio de la frase activa o cuatro segundos; un
 * salto manual cancela ese rebobinado pendiente.
 *
 * La velocidad y el rebobinado se persisten en [AjustesDeReproduccion]; la
 * velocidad se normaliza al paso de 0,05× y se recorta al rango 0,5×–3×.
 * El temporizador usa `delay` sobre el scope del ViewModel: en los tests, el
 * reloj virtual de `runTest` controla la cuenta atrás sin esperas reales.
 *
 * Los saltos manuales (seek, cambio de capítulo y marcador) se apilan en
 * [HistorialDeSaltos]; [volverAlSaltoAnterior] mueve el audio al punto
 * anterior y el historial se vacía al cambiar de libro. Los seeks automáticos
 * —reanudación y rebobinado inteligente— no se registran.
 */
class ReproductorViewModel(
    private val bookId: String,
    private val playback: PlaybackController,
    private val chapters: ChapterRepository,
    private val jobs: ConversionJobRepository,
    private val books: BookRepository,
    private val ajustes: AjustesDeReproduccion,
    private val capituloInicial: Int? = null,
    private val posicionInicial: Long? = null,
    private val smartRewind: SmartRewindPolicy = SmartRewindPolicy(),
) : ViewModel() {

    private val _uiState = MutableStateFlow(ReproductorUiState(bookId = bookId))
    val uiState: StateFlow<ReproductorUiState> = _uiState.asStateFlow()

    private val historialDeSaltos = HistorialDeSaltos()

    private var sleepJob: Job? = null
    private var fadeAplicado = false
    private var wasPlaying = playback.state.value.isPlaying
    private var activeSentenceStartMs: Long? = null
    private var headphonesReconnected = false

    init {
        observarReproductor()
        observarLibro()
        observarCapitulos()
        observarAjustes()
        iniciarReproduccion()
    }

    fun onPlayPause() = playback.toggle()

    /**
     * Un salto manual posiciona el audio a propósito: guarda el punto de
     * origen en el historial y cancela el rebobinado inteligente pendiente
     * para que la próxima reanudación no lo deshaga.
     */
    fun onSeekTo(positionMs: Long) {
        registrarSaltoActual(EtiquetasDeSalto.SALTO_MANUAL)
        cancelSmartRewind()
        playback.seekTo(positionMs.coerceAtLeast(0))
    }

    fun onNext() {
        registrarSaltoActual(EtiquetasDeSalto.CAMBIO_DE_CAPITULO)
        cancelSmartRewind()
        playback.next()
    }

    fun onPrevious() {
        registrarSaltoActual(EtiquetasDeSalto.CAMBIO_DE_CAPITULO)
        cancelSmartRewind()
        playback.previous()
    }

    /** Retrocede la posición actual 10 segundos. */
    fun onRetroceder() {
        registrarSaltoActual(EtiquetasDeSalto.SALTO_MANUAL)
        cancelSmartRewind()
        val posicion = _uiState.value.positionMs
        playback.seekTo((posicion - SALTO_ATRAS_MS).coerceAtLeast(0))
    }

    /** Avanza 30 segundos, sin pasarse de la duración conocida. */
    fun onAvanzar() {
        registrarSaltoActual(EtiquetasDeSalto.SALTO_MANUAL)
        cancelSmartRewind()
        val state = _uiState.value
        val destino = state.positionMs + SALTO_ADELANTE_MS
        playback.seekTo(
            if (state.durationMs > 0) destino.coerceAtMost(state.durationMs) else destino,
        )
    }

    /** Salta al capítulo [chapterIndex]; los no convertidos no navegan. */
    fun onCapitulo(chapterIndex: Int) {
        val capitulo = _uiState.value.chapters.firstOrNull { it.index == chapterIndex } ?: return
        if (!capitulo.navigable) return
        registrarSaltoActual(EtiquetasDeSalto.CAMBIO_DE_CAPITULO)
        cancelSmartRewind()
        playback.seekToChapter(chapterIndex)
    }

    /**
     * Registra el punto actual antes de que un marcador mueva el audio: la
     * pantalla llama aquí y después a `MarcadoresViewModel.onIrA`, que es
     * quien ejecuta el salto.
     */
    fun registrarSaltoAMarcador() {
        registrarSaltoActual(EtiquetasDeSalto.MARCADOR)
        cancelSmartRewind()
    }

    /**
     * Vuelve al último salto manual: lo quita del historial y mueve el audio
     * a su capítulo y posición. Aplicar el historial no registra un salto
     * nuevo, para poder seguir retrocediendo.
     */
    fun volverAlSaltoAnterior() {
        val salto = historialDeSaltos.anterior() ?: return
        publicarHistorial()
        saltarA(salto)
    }

    /** Salta a una entrada concreta del historial sin quitarla ni registrarla. */
    fun onSaltoDelHistorial(salto: Salto) {
        saltarA(salto)
    }

    /**
     * Enciende o apaga el modo bolsillo: la pantalla pasa a un overlay negro
     * con dos controles gigantes y se sale sólo con una pulsación sostenida.
     */
    fun onPocketMode(active: Boolean) {
        _uiState.update { it.copy(pocketMode = active) }
    }

    /** El control gigante del modo bolsillo retrocede 15 segundos. */
    fun onPocketRewind() {
        registrarSaltoActual(EtiquetasDeSalto.SALTO_MANUAL)
        cancelSmartRewind()
        val posicion = _uiState.value.positionMs
        playback.seekTo((posicion - POCKET_REWIND_MS).coerceAtLeast(0))
    }

    /**
     * Los auriculares volvieron a conectarse: si el audio está en pausa, la
     * próxima reanudación rebobina aunque la pausa haya sido corta.
     */
    fun onHeadphonesReconnected() {
        if (_uiState.value.isPlaying) return
        headphonesReconnected = true
    }

    /**
     * El read-along informa el inicio de la frase activa; el rebobinado
     * inteligente la usa para reanudar desde el principio de esa frase.
     */
    fun onActiveSentenceStart(startMs: Long?) {
        activeSentenceStartMs = startMs
    }

    /** Aplica y persiste la velocidad; se recorta al rango y paso soportados. */
    fun onSpeed(speed: Float) {
        val normalizada = normalizarVelocidad(speed)
        _uiState.update { it.copy(speed = normalizada) }
        playback.setSpeed(normalizada)
        viewModelScope.launch { ajustes.setVelocidadPorDefecto(normalizada) }
    }

    /** Aplica y persiste el rebobinado al reanudar. */
    fun onRebobinar(segundos: Int) {
        require(segundos in AjustesDeReproduccion.REBOBINADOS_VALIDOS) {
            "El rebobinado debe ser uno de ${AjustesDeReproduccion.REBOBINADOS_VALIDOS}: $segundos"
        }
        _uiState.update { it.copy(rebobinadoSegundos = segundos) }
        viewModelScope.launch { ajustes.setRebobinadoSegundos(segundos) }
    }

    /**
     * Programa el temporizador de apagado. [fade] sólo tiene sentido con una
     * duración: baja el volumen en los últimos 30 s y lo restaura al pausar.
     */
    fun onSleep(opcion: TemporizadorApagado, fade: Boolean = false) {
        sleepJob?.cancel()
        sleepJob = null
        restaurarVolumen()
        when (opcion) {
            TemporizadorApagado.Inactivo -> publicarSueno(
                TemporizadorApagado.Inactivo,
                null,
                false,
            )

            is TemporizadorApagado.Duracion -> programarCuentaAtras(opcion.minutos, fade)
            TemporizadorApagado.FinDeCapitulo -> programarFinDeCapitulo()
            // Fin de frase necesita el `endMs` que sólo conoce el read-along:
            // sin él se comporta como fin de capítulo (la hoja deshabilita la
            // opción cuando no hay frase activa).
            TemporizadorApagado.FinDeFrase -> programarFinDeCapitulo()
        }
    }

    /**
     * Programa la pausa al terminar la frase activa del read-along, cuyo final
     * es [endMs] (lo calcula la pantalla con `finDeFraseActiva`). La espera
     * termina cuando la posición alcanza [endMs] o cuando cambia el capítulo
     * —la frase acaba con él— y limpia el estado como cualquier parada por
     * sueño. Sin frase activa la hoja no llama aquí y deshabilita la opción.
     */
    fun onSleepFinDeFrase(endMs: Long) {
        require(endMs > 0L) { "El fin de frase debe ser positivo: $endMs" }
        sleepJob?.cancel()
        sleepJob = null
        restaurarVolumen()
        programarFinDeFrase(endMs)
    }

    override fun onCleared() {
        restaurarVolumen()
    }

    private fun observarReproductor() {
        viewModelScope.launch {
            playback.state.collect { reproductor ->
                val cambioDeLibro = reproductor.bookId != null &&
                    reproductor.bookId != _uiState.value.bookId
                if (cambioDeLibro) {
                    historialDeSaltos.limpiar()
                    publicarHistorial()
                }
                _uiState.update {
                    it.copy(
                        bookId = reproductor.bookId ?: it.bookId,
                        chapterIndex = reproductor.chapterIndex,
                        chapterTitle = reproductor.title,
                        positionMs = reproductor.positionMs,
                        durationMs = reproductor.durationMs,
                        isPlaying = reproductor.isPlaying,
                        speed = reproductor.speed,
                        hasMedia = reproductor.hasMedia,
                        error = reproductor.error,
                    )
                }
                if (wasPlaying != reproductor.isPlaying) {
                    wasPlaying = reproductor.isPlaying
                    if (reproductor.isPlaying) {
                        rewindOnResume(reproductor.positionMs)
                    } else {
                        smartRewind.onPaused()
                    }
                }
            }
        }
    }

    /**
     * Decide el rebobinado inteligente al volver a sonar: una pausa de más de
     * diez minutos, o una reconexión de auriculares, retrocede al inicio de la
     * frase activa o cuatro segundos. La pausa corta no toca la posición.
     */
    private fun rewindOnResume(positionMs: Long) {
        val rewind = smartRewind.onResumed(
            positionMs = positionMs,
            sentenceStartMs = activeSentenceStartMs,
            headphonesReconnected = headphonesReconnected,
        )
        headphonesReconnected = false
        if (rewind != null) playback.seekTo(rewind.targetMs)
    }

    /** Un salto manual manda: olvida la pausa y la reconexión pendientes. */
    private fun cancelSmartRewind() {
        smartRewind.cancel()
        headphonesReconnected = false
    }

    /**
     * Apila el punto actual como origen de un salto manual. Sin media no hay
     * una posición válida que recordar. Los seeks automáticos llaman a
     * [PlaybackController] directamente y nunca pasan por aquí.
     */
    private fun registrarSaltoActual(etiqueta: String) {
        val state = _uiState.value
        if (!state.hasMedia) return
        historialDeSaltos.registrar(
            Salto(
                chapterIndex = state.chapterIndex,
                positionMs = state.positionMs,
                etiqueta = etiqueta,
            ),
        )
        publicarHistorial()
    }

    private fun publicarHistorial() {
        _uiState.update {
            it.copy(
                historial = historialDeSaltos.saltos,
                puedeVolver = historialDeSaltos.ultimo != null,
            )
        }
    }

    /**
     * Mueve el audio a [salto]. Si el capítulo es otro, espera a que el
     * reproductor lo publique antes de buscar la posición, igual que el salto
     * a un marcador.
     */
    private fun saltarA(salto: Salto) {
        cancelSmartRewind()
        viewModelScope.launch {
            if (playback.state.value.chapterIndex != salto.chapterIndex) {
                playback.seekToChapter(salto.chapterIndex)
                playback.state.first { it.chapterIndex == salto.chapterIndex }
            }
            playback.seekTo(salto.positionMs)
        }
    }

    private fun observarLibro() {
        viewModelScope.launch {
            books.observe(bookId).collect { book ->
                _uiState.update {
                    it.copy(
                        bookTitle = book?.title,
                        author = book?.author,
                        coverPath = book?.coverPath,
                    )
                }
            }
        }
    }

    private fun observarCapitulos() {
        viewModelScope.launch {
            combine(
                chapters.observeForBook(bookId),
                jobs.observeJobsForBook(bookId),
            ) { filas, trabajos -> filas.aCapitulos(trabajos) }
                .collect { capitulos -> _uiState.update { it.copy(chapters = capitulos) } }
        }
    }

    private fun observarAjustes() {
        viewModelScope.launch {
            ajustes.velocidadPorDefecto.collect { velocidad ->
                val normalizada = normalizarVelocidad(velocidad)
                playback.setSpeed(normalizada)
                _uiState.update { it.copy(speed = normalizada) }
            }
        }
        viewModelScope.launch {
            ajustes.rebobinadoSegundos.collect { segundos ->
                _uiState.update { it.copy(rebobinadoSegundos = segundos) }
            }
        }
    }

    /**
     * Empieza a sonar el libro. Si ya está cargado (se vuelve a la pantalla
     * con la reproducción en curso) no se reinicia; si hay progreso guardado,
     * retrocede el rebobinado configurado una única vez.
     *
     * Cuando la ruta trae un inicio explícito (un marcador del detalle), salta
     * a ese capítulo y posición en vez de reanudar ni rebobinar.
     */
    private fun iniciarReproduccion() {
        viewModelScope.launch {
            val actual = playback.state.value
            if (actual.bookId != bookId || !actual.hasMedia) {
                playback.play(bookId)
            } else if (capituloInicial == null) {
                return@launch
            }
            if (capituloInicial != null) {
                saltarAlInicioExplicito()
                return@launch
            }
            val rebobinadoMs = ajustes.rebobinadoSegundos.first().toLong() * MS_POR_SEGUNDO
            if (rebobinadoMs <= 0L) return@launch
            val reanudado = playback.state.first { it.bookId == bookId && it.hasMedia }
            if (reanudado.positionMs > rebobinadoMs) {
                playback.seekTo(reanudado.positionMs - rebobinadoMs)
            }
        }
    }

    /** Salta al capítulo [capituloInicial] y a [posicionInicial] ya con cola. */
    private suspend fun saltarAlInicioExplicito() {
        val capitulo = capituloInicial ?: return
        val cargado = playback.state.first { it.bookId == bookId && it.hasMedia }
        if (cargado.chapterIndex != capitulo) {
            playback.seekToChapter(capitulo)
            withTimeoutOrNull(INICIO_TIMEOUT_MS) {
                playback.state.first { it.chapterIndex == capitulo }
            } ?: return
        }
        posicionInicial?.takeIf { it > 0L }?.let { playback.seekTo(it) }
    }

    private fun programarCuentaAtras(minutos: Int, fade: Boolean) {
        val totalMs = minutos * MS_POR_MINUTO
        publicarSueno(TemporizadorApagado.Duracion(minutos), totalMs, fade)
        sleepJob = viewModelScope.launch {
            var restanteMs = totalMs
            while (restanteMs > 0) {
                delay(TICK_MS)
                restanteMs = (restanteMs - TICK_MS).coerceAtLeast(0L)
                if (fade && restanteMs <= FADE_MS) {
                    fadeAplicado = true
                    playback.setVolume(restanteMs.toFloat() / FADE_MS)
                }
                _uiState.update { it.copy(sleepRestanteMs = restanteMs.takeIf { ms -> ms > 0 }) }
            }
            detenerPorSueno()
        }
    }

    private fun programarFinDeCapitulo() {
        val inicio = playback.state.value.chapterIndex
        publicarSueno(TemporizadorApagado.FinDeCapitulo, null, false)
        sleepJob = viewModelScope.launch {
            playback.state.first { it.hasMedia && it.chapterIndex != inicio }
            detenerPorSueno()
        }
    }

    private fun programarFinDeFrase(endMs: Long) {
        val capitulo = playback.state.value.chapterIndex
        publicarSueno(TemporizadorApagado.FinDeFrase, null, false)
        sleepJob = viewModelScope.launch {
            playback.state.first { estado ->
                estado.hasMedia &&
                    (estado.chapterIndex != capitulo || estado.positionMs >= endMs)
            }
            detenerPorSueno()
        }
    }

    private fun detenerPorSueno() {
        if (playback.state.value.isPlaying) playback.toggle()
        restaurarVolumen()
        publicarSueno(TemporizadorApagado.Inactivo, null, false)
    }

    private fun publicarSueno(
        opcion: TemporizadorApagado,
        restanteMs: Long?,
        fade: Boolean,
    ) {
        _uiState.update {
            it.copy(sleepActivo = opcion, sleepRestanteMs = restanteMs, fadeActivo = fade)
        }
    }

    private fun restaurarVolumen() {
        if (!fadeAplicado) return
        fadeAplicado = false
        playback.setVolume(VOLUMEN_COMPLETO)
    }

    private fun normalizarVelocidad(speed: Float): Float {
        val pasos = (speed * PASOS_POR_UNIDAD).roundToInt()
            .coerceIn(PASOS_MINIMOS, PASOS_MAXIMOS)
        return pasos / PASOS_POR_UNIDAD
    }

    companion object {
        private const val SALTO_ATRAS_MS = 10_000L
        private const val SALTO_ADELANTE_MS = 30_000L
        private const val POCKET_REWIND_MS = 15_000L
        private const val MS_POR_SEGUNDO = 1_000L
        private const val MS_POR_MINUTO = 60_000L
        private const val TICK_MS = 1_000L
        private const val FADE_MS = 30_000L
        private const val VOLUMEN_COMPLETO = 1f

        /** Tope de espera a que la cola publique el capítulo de un inicio explícito. */
        private const val INICIO_TIMEOUT_MS = 10_000L
        private const val PASOS_POR_UNIDAD = 20f
        private val PASOS_MINIMOS =
            (AjustesDeReproduccion.VELOCIDAD_MINIMA * PASOS_POR_UNIDAD).roundToInt()
        private val PASOS_MAXIMOS =
            (AjustesDeReproduccion.VELOCIDAD_MAXIMA * PASOS_POR_UNIDAD).roundToInt()

        /** Cablea la pantalla con el contenedor de la app (producción). */
        fun factory(
            app: AureaApp,
            bookId: String,
            capituloInicial: Int? = null,
            posicionInicial: Long? = null,
        ): ViewModelProvider.Factory =
            viewModelFactory {
                initializer {
                    ReproductorViewModel(
                        bookId = bookId,
                        playback = app.playbackConnection,
                        chapters = app.chapters,
                        jobs = app.conversionJobs,
                        books = app.books,
                        ajustes = app.settings,
                        capituloInicial = capituloInicial,
                        posicionInicial = posicionInicial,
                    )
                }
            }
    }
}

private fun List<ChapterEntity>.aCapitulos(
    trabajos: List<ConversionJobEntity>,
): List<ChapterItem> {
    val porCapitulo = trabajos.associateBy { it.chapterIndex }
    return sortedBy { it.index }.map { chapter ->
        val job = porCapitulo[chapter.index]
        ChapterItem(
            index = chapter.index,
            title = chapter.title ?: "Capítulo ${chapter.index + 1}",
            state = job?.state,
            progress = job?.progress ?: 0,
            durationMs = chapter.durationMs,
        )
    }
}
