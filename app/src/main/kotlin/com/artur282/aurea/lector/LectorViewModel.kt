package com.artur282.aurea.lector

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.artur282.aurea.AureaApp
import com.artur282.aurea.core.model.SidecarJson
import com.artur282.aurea.data.BookEntity
import com.artur282.aurea.data.BookFormat
import com.artur282.aurea.data.BookRepository
import com.artur282.aurea.data.ChapterRepository
import com.artur282.aurea.data.ConversionJobRepository
import com.artur282.aurea.data.ProgressRepository
import com.artur282.aurea.data.settings.AjustesDeLectura
import com.artur282.aurea.data.settings.PaletaLectura
import com.artur282.aurea.player.PlaybackController
import java.io.File
import java.io.IOException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Estado observable del modo lectura: metadatos de cabecera, índice de
 * capítulos para la hoja, párrafos del capítulo activo, tipografía (tamaño,
 * interlineado, margen y paleta), si el capítulo tiene audio y si ese audio
 * está sonando.
 */
data class LectorUiState(
    val titulo: String? = null,
    val capitulos: List<CapituloDeLectura> = emptyList(),
    val chapterIndex: Int = 0,
    val parrafos: List<String> = emptyList(),
    val cargando: Boolean = true,
    val error: String? = null,
    val tamanoSp: Int = AjustesDeLectura.TAMANO_POR_DEFECTO,
    val interlineado: Float = AjustesDeLectura.INTERLINEADO_POR_DEFECTO,
    val margenLateralDp: Int = AjustesDeLectura.MARGEN_POR_DEFECTO,
    val paleta: PaletaLectura = AjustesDeLectura.PALETA_POR_DEFECTO,
    val audioDisponible: Boolean = false,
    val reproduciendo: Boolean = false,
    /** Párrafo que suena ahora mismo en este capítulo, o null si no suena. */
    val parrafoActivo: Int? = null,
) {
    /** Hay un capítulo anterior/siguiente al que navegar. */
    val hayAnterior: Boolean get() = chapterIndex > 0
    val haySiguiente: Boolean get() = chapterIndex < capitulos.lastIndex
}

/**
 * Inicio en milisegundos del primer tramo de audio del párrafo [parrafo] del
 * sidecar [sidecarJson], o `null` si ese párrafo no tiene frases.
 *
 * Es una función pura (test JVM directo) y la garantía de alineación es la de
 * `BookSegmenter`: el `paragraphIndex` del sidecar numera la misma lista de
 * párrafos que extrae `EpubReader`, así que el índice de un párrafo del lector
 * es el del audio.
 */
internal fun startMsDelParrafo(sidecarJson: String, parrafo: Int): Long? =
    SidecarJson.parse(sidecarJson).utterances
        .firstOrNull { it.paragraphIndex == parrafo }
        ?.startMs

/** Tramo audible de un párrafo: de su primera frase al final de la última. */
internal data class TramoParrafo(val parrafo: Int, val startMs: Long, val endMs: Long)

/**
 * Tramos por párrafo del sidecar, en orden de audio. Agrupa las frases por
 * `paragraphIndex`, que numera la misma lista de párrafos que muestra el lector.
 */
internal fun tramosDelSidecar(sidecarJson: String): List<TramoParrafo> =
    SidecarJson.parse(sidecarJson).utterances
        .groupBy { it.paragraphIndex }
        .map { (parrafo, frases) ->
            TramoParrafo(
                parrafo = parrafo,
                startMs = frases.minOf { it.startMs },
                endMs = frases.maxOf { it.endMs },
            )
        }
        .sortedBy { it.startMs }

/**
 * Párrafo que cubre [positionMs], o null si la posición cae fuera del capítulo.
 *
 * Antes del primer tramo devuelve el primer párrafo (pre-roll del encoder); en
 * `tramos` vacíos devuelve null y el lector no resalta nada.
 */
internal fun parrafoEnMs(tramos: List<TramoParrafo>, positionMs: Long): Int? {
    if (tramos.isEmpty()) return null
    val indice = tramos.indexOfLast { it.startMs <= positionMs }
    return when {
        indice >= 0 -> tramos[indice].parrafo
        positionMs <= tramos.first().endMs -> tramos.first().parrafo
        else -> null
    }
}

/**
 * Dueño del modo lectura: extrae el texto original una vez por libro, lo
 * cachea por capítulo ([LectorTextCache]), pinta el capítulo activo y salta al
 * audio del párrafo tocado con `playFrom` cuando el capítulo tiene sidecar.
 *
 * Al abrir, el capítulo inicial es el de la ruta, o el de `progress`, o el 0.
 * Un PDF sin capa de texto deja el estado con un aviso honesto y sin párrafos
 * (no se promete OCR). No escribe progreso ni convierte nada.
 *
 * @param playback acceso perezoso al reproductor; sólo se consulta cuando el
 *   capítulo tiene audio, de modo que leer un PDF no engancha el servicio.
 * @param ioDispatcher dispatcher del trabajo de disco; inyectable en tests.
 */
class LectorViewModel(
    private val bookId: String,
    private val books: BookRepository,
    private val chapters: ChapterRepository,
    private val jobs: ConversionJobRepository,
    private val progress: ProgressRepository,
    private val settings: AjustesDeLectura,
    private val fuente: FuenteDeTextoDeLibro,
    private val cache: LectorTextCache,
    private val playback: () -> PlaybackController? = { null },
    private val capituloInicial: Int? = null,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
) : ViewModel() {

    private val _uiState = MutableStateFlow(LectorUiState())
    val uiState: StateFlow<LectorUiState> = _uiState.asStateFlow()

    private var libro: BookEntity? = null
    private var extraidos: List<CapituloDeLectura>? = null
    private var cargaJob: Job? = null
    private var playbackObservado = false

    /** Tramos de audio del capítulo abierto, para resaltar el párrafo que suena. */
    private var tramos: List<TramoParrafo> = emptyList()

    init {
        observarAjustes()
        viewModelScope.launch { cargarLibro() }
    }

    /** Abre el capítulo [index] si está dentro del índice del libro. */
    fun onCapitulo(index: Int) {
        if (index !in _uiState.value.capitulos.indices) return
        abrirCapitulo(index)
    }

    fun onAnterior() = onCapitulo(_uiState.value.chapterIndex - 1)

    fun onSiguiente() = onCapitulo(_uiState.value.chapterIndex + 1)

    /**
     * «Escuchar desde aquí»: busca el inicio del audio del párrafo tocado en el
     * sidecar del capítulo y pide al reproductor que suene desde ahí. Sin
     * sidecar o sin frases para ese párrafo no hace nada (no inventa posición).
     */
    fun onParrafoTap(indiceParrafo: Int) {
        val book = libro ?: return
        val chapterIndex = _uiState.value.chapterIndex
        viewModelScope.launch {
            val sidecarPath = withContext(ioDispatcher) {
                jobs.find(bookId, chapterIndex)?.sidecarPath
            }
            if (sidecarPath.isNullOrBlank()) return@launch
            val startMs = withContext(ioDispatcher) {
                try {
                    startMsDelParrafo(File(sidecarPath).readText(), indiceParrafo)
                } catch (_: IOException) {
                    null
                } catch (_: IllegalArgumentException) {
                    null
                }
            } ?: return@launch
            playback()?.playFrom(book.id, chapterIndex, startMs)
        }
    }

    /** Persiste el tamaño de texto elegido en la hoja «Lectura». */
    fun onTamanoTexto(sp: Int) {
        viewModelScope.launch { settings.setTamanoTextoSp(sp) }
    }

    /** Persiste el interlineado elegido en la hoja «Lectura». */
    fun onInterlineado(valor: Float) {
        viewModelScope.launch { settings.setInterlineado(valor) }
    }

    /** Persiste el margen lateral elegido en la hoja «Lectura». */
    fun onMargenLateral(dp: Int) {
        viewModelScope.launch { settings.setMargenLateral(dp) }
    }

    /** Persiste la paleta elegida en la hoja «Lectura». */
    fun onPaleta(paleta: PaletaLectura) {
        viewModelScope.launch { settings.setPaletaLectura(paleta) }
    }

    private fun abrirCapitulo(index: Int) {
        cargaJob?.cancel()
        cargaJob = viewModelScope.launch { prepararCapitulo(index) }
    }

    private suspend fun cargarLibro() {
        val book = withContext(ioDispatcher) { books.find(bookId) }
        if (book == null) {
            _uiState.update { it.copy(cargando = false, error = SIN_LIBRO) }
            return
        }
        libro = book
        _uiState.update { it.copy(titulo = book.title) }
        val capitulos = withContext(ioDispatcher) { capitulosDelLibro(book) }
        _uiState.update { it.copy(capitulos = capitulos) }
        if (capitulos.isEmpty()) {
            _uiState.update { it.copy(cargando = false, error = mensajeSinTexto(book)) }
            return
        }
        val guardado = withContext(ioDispatcher) { progress.find(bookId)?.chapterIndex }
        val inicial = (capituloInicial ?: guardado ?: 0).coerceIn(0, capitulos.lastIndex)
        prepararCapitulo(inicial)
    }

    /**
     * Capítulos que puede navegar el lector: las filas de Room (pasan la
     * prueba aunque todavía no se haya extraído el texto) o, si no hay filas,
     * la propia extracción. Sólo sus títulos e índices llegan al estado; los
     * párrafos se cargan capítulo a capítulo.
     */
    private suspend fun capitulosDelLibro(book: BookEntity): List<CapituloDeLectura> {
        val filas = chapters.forBook(bookId)
        if (filas.isNotEmpty()) {
            return filas.map { fila ->
                CapituloDeLectura(index = fila.index, title = fila.title, paragraphs = emptyList())
            }
        }
        return extraerTodo(book).map { it.copy(paragraphs = emptyList()) }
    }

    private suspend fun prepararCapitulo(index: Int) {
        val book = libro ?: return
        _uiState.update {
            it.copy(chapterIndex = index, parrafos = emptyList(), cargando = true, error = null)
        }
        val resultado = withContext(ioDispatcher) {
            try {
                Result.success(parrafosDe(index, book))
            } catch (cancelada: CancellationException) {
                throw cancelada
            } catch (error: Exception) {
                Result.failure(error)
            }
        }
        resultado.fold(
            onSuccess = { parrafos ->
                _uiState.update {
                    it.copy(
                        parrafos = parrafos,
                        cargando = false,
                        error = if (parrafos.isEmpty()) mensajeSinTexto(book) else null,
                    )
                }
            },
            onFailure = { error ->
                _uiState.update { it.copy(cargando = false, error = error.readableMessage()) }
            },
        )
        actualizarAudio(index)
    }

    /**
     * Párrafos de un capítulo: primero la caché; si falta, se extrae el libro
     * entero una vez y se escriben **todos** los capítulos en la caché.
     */
    private suspend fun parrafosDe(index: Int, book: BookEntity): List<String> {
        cache.leer(bookId, index)?.let { return it }
        val capitulos = extraidos?.let { extraidos } ?: extraerTodo(book)
        val capitulo = capitulos.firstOrNull { it.index == index } ?: return emptyList()
        cache.escribir(bookId, index, capitulo.paragraphs)
        return capitulo.paragraphs
    }

    private suspend fun extraerTodo(book: BookEntity): List<CapituloDeLectura> {
        val filas = chapters.forBook(bookId).associateBy { it.index }
        val capitulos = fuente.capitulosDe(book).map { capitulo ->
            capitulo.copy(title = capitulo.title ?: filas[capitulo.index]?.title)
        }
        capitulos.forEach { cache.escribir(bookId, it.index, it.paragraphs) }
        extraidos = capitulos
        return capitulos
    }

    private suspend fun actualizarAudio(index: Int) {
        val sidecarPath = withContext(ioDispatcher) {
            jobs.find(bookId, index)?.sidecarPath
        }
        val hayAudio = !sidecarPath.isNullOrBlank()
        tramos = if (hayAudio && sidecarPath != null) {
            withContext(ioDispatcher) {
                runCatching { tramosDelSidecar(File(sidecarPath).readText()) }
                    .getOrDefault(emptyList())
            }
        } else {
            emptyList()
        }
        _uiState.update { it.copy(audioDisponible = hayAudio, parrafoActivo = null) }
        if (hayAudio) observarPlayback()
    }

    /** Sólo engancha el reproductor cuando el primer capítulo con audio aparece. */
    private fun observarPlayback() {
        if (playbackObservado) return
        val controller = playback() ?: return
        playbackObservado = true
        viewModelScope.launch {
            controller.state
                .map { estado ->
                    val esEsteLibro = estado.bookId == bookId
                    val esEsteCapitulo = esEsteLibro &&
                        estado.chapterIndex == _uiState.value.chapterIndex
                    val activo = if (esEsteCapitulo) {
                        parrafoEnMs(tramos, estado.positionMs)
                    } else {
                        null
                    }
                    Pair(esEsteLibro && estado.isPlaying, activo)
                }
                .distinctUntilChanged()
                .collect { (sonando, activo) ->
                    _uiState.update {
                        it.copy(reproduciendo = sonando, parrafoActivo = activo)
                    }
                }
        }
    }

    private fun observarAjustes() {
        viewModelScope.launch {
            settings.tamanoTextoSp.collect { sp -> _uiState.update { it.copy(tamanoSp = sp) } }
        }
        viewModelScope.launch {
            settings.interlineado.collect { valor -> _uiState.update { it.copy(interlineado = valor) } }
        }
        viewModelScope.launch {
            settings.margenLateralDp.collect { dp ->
                _uiState.update { it.copy(margenLateralDp = dp) }
            }
        }
        viewModelScope.launch {
            settings.paletaLectura.collect { paleta ->
                _uiState.update { it.copy(paleta = paleta) }
            }
        }
    }

    private fun mensajeSinTexto(book: BookEntity): String = when (book.format) {
        BookFormat.PDF ->
            "Este PDF no tiene capa de texto: no hay texto que leer. " +
                "La conversión no está disponible en la v1 y no se promete OCR."
        BookFormat.AUREA_STUDIO ->
            "Este audiolibro ya viene convertido; el texto sincronizado está en el read-along."
        else -> "Este libro no tiene texto que mostrar."
    }

    private fun Throwable.readableMessage(): String =
        message?.takeIf { it.isNotBlank() } ?: this::class.java.simpleName

    companion object {

        /** Aviso de una fila de biblioteca que ya no existe. */
        const val SIN_LIBRO = "Este libro ya no está en la biblioteca."

        /** Cablea la pantalla con el contenedor de la app (producción). */
        fun factory(
            app: AureaApp,
            bookId: String,
            capituloInicial: Int? = null,
        ): ViewModelProvider.Factory = viewModelFactory {
            initializer {
                LectorViewModel(
                    bookId = bookId,
                    books = app.books,
                    chapters = app.chapters,
                    jobs = app.conversionJobs,
                    progress = app.progress,
                    settings = app.settings,
                    fuente = app.fuenteDeTextoDeLibro,
                    cache = app.lectorTextCache,
                    playback = { app.playbackConnection },
                    capituloInicial = capituloInicial,
                )
            }
        }
    }
}
