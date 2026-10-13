package com.artur282.audilibros.gutendex

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.artur282.audilibros.AudilibrosApp
import com.artur282.audilibros.core.online.LibroGutendex
import com.artur282.audilibros.descargas.DescargadorDeLibros
import com.artur282.audilibros.descargas.EstadoDeDescarga
import com.artur282.audilibros.descargas.ProgresoDeDescarga
import com.artur282.audilibros.descargas.ResultadoDeDescarga
import com.artur282.audilibros.red.MensajeDeRed
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Fichero ya descargado, pendiente de «Guardar en…» si la copia falló. */
data class ArchivoDescargado(val nombre: String, val ruta: String)

/** Estado observable de la pantalla de búsqueda en Gutenberg. */
data class GutenbergUiState(
    val consulta: String = "",
    val idioma: String? = ConsultaGutendex.ESPANOL,
    val tema: String = "",
    val orden: OrdenGutendex = OrdenGutendex.POPULAR,
    val buscando: Boolean = false,
    val resultados: List<LibroGutendex> = emptyList(),
    val seleccionado: LibroGutendex? = null,
    val siguiente: String? = null,
    val cargandoMas: Boolean = false,
    val descargando: ProgresoDeDescarga? = null,
    val informe: String? = null,
    val error: String? = null,
    val errorDeDescarga: Boolean = false,
    val archivoDescargado: ArchivoDescargado? = null,
) {
    /** El seleccionado se puede descargar sólo si el catálogo le da EPUB. */
    val descargable: Boolean
        get() = seleccionado?.epubUrl != null

    /** Hay más páginas que pedir con «Cargar más». */
    val hayMas: Boolean
        get() = siguiente != null && !buscando
}

/**
 * Dueño de la búsqueda en Gutendex (Project Gutenberg): teclea con debounce
 * (400 ms), busca con filtros de idioma (es por defecto), tema y orden, pagina
 * con «Cargar más» siguiendo el `next` del catálogo, y descarga el EPUB
 * seleccionado con progreso cancelable.
 *
 * La descarga la orquesta [com.artur282.audilibros.descargas.BookDownloader];
 * aquí sólo se publica el estado y el informe («Añadido a la biblioteca y
 * guardado en Download/Audilibros»).
 */
class GutenbergViewModel(
    private val cliente: ClienteGutendex,
    private val descargador: DescargadorDeLibros,
    private val debounceMs: Long = DEBOUNCE_MS,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
) : ViewModel() {

    private val _uiState = MutableStateFlow(GutenbergUiState())
    val uiState: StateFlow<GutenbergUiState> = _uiState.asStateFlow()

    private var busquedaJob: Job? = null
    private var cargarMasJob: Job? = null
    private var descargaJob: Job? = null

    /** Texto del campo de búsqueda: actualiza el estado y programa la búsqueda. */
    fun onConsulta(nueva: String) {
        _uiState.update { it.copy(consulta = nueva, error = null, errorDeDescarga = false) }
        programarBusqueda(retardo = debounceMs)
    }

    /** Tema (`topic`) de la búsqueda; se aplica con el mismo debounce. */
    fun onTema(nuevo: String) {
        _uiState.update { it.copy(tema = nuevo, error = null, errorDeDescarga = false) }
        programarBusqueda(retardo = debounceMs)
    }

    /** Idioma del filtro (`null` = todos) y busca ya con el filtro nuevo. */
    fun onIdioma(nuevo: String?) {
        if (nuevo == _uiState.value.idioma) return
        _uiState.update { it.copy(idioma = nuevo, error = null, errorDeDescarga = false) }
        programarBusqueda(retardo = 0)
    }

    /** Orden de resultados y busca ya con el orden nuevo. */
    fun onOrden(nuevo: OrdenGutendex) {
        if (nuevo == _uiState.value.orden) return
        _uiState.update { it.copy(orden = nuevo, error = null, errorDeDescarga = false) }
        programarBusqueda(retardo = 0)
    }

    /** Búsqueda explícita (acción «Buscar» del teclado o botón). */
    fun onBuscar() = programarBusqueda(retardo = 0)

    /** Pide la siguiente página de resultados y la añade a la lista. */
    fun onCargarMas() {
        val url = _uiState.value.siguiente ?: return
        if (_uiState.value.cargandoMas || _uiState.value.buscando) return
        _uiState.update { it.copy(cargandoMas = true, error = null, errorDeDescarga = false) }
        cargarMasJob = viewModelScope.launch {
            try {
                val pagina = withContext(ioDispatcher) { cliente.siguiente(url) }
                _uiState.update {
                    it.copy(
                        cargandoMas = false,
                        resultados = it.resultados + pagina.libros,
                        siguiente = pagina.siguiente,
                    )
                }
            } catch (cancelada: CancellationException) {
                throw cancelada
            } catch (error: Exception) {
                _uiState.update {
                    it.copy(
                        cargandoMas = false,
                        error = MensajeDeRed.desde(error),
                        errorDeDescarga = false,
                    )
                }
            }
        }
    }

    /** Marca el libro seleccionado (la ficha que descargará el botón). */
    fun onSeleccionar(libro: LibroGutendex) {
        _uiState.update {
            it.copy(seleccionado = libro, informe = null, error = null, errorDeDescarga = false)
        }
    }

    /** Selecciona y descarga el EPUB de [libro] en un solo gesto. */
    fun onDescargar(libro: LibroGutendex) {
        onSeleccionar(libro)
        onDescargarSeleccionado()
    }

    /** Descarga el EPUB seleccionado con progreso y cancelación. */
    fun onDescargarSeleccionado() {
        val libro = _uiState.value.seleccionado ?: return
        if (descargaJob?.isActive == true) return
        _uiState.update {
            it.copy(
                informe = null,
                error = null,
                errorDeDescarga = false,
                archivoDescargado = null,
            )
        }
        descargaJob = viewModelScope.launch {
            try {
                val resultado = withContext(ioDispatcher) {
                    descargador.descargar(libro) { progreso ->
                        _uiState.update { it.copy(descargando = progreso) }
                    }
                }
                _uiState.update {
                    it.copy(
                        descargando = null,
                        informe = informeDe(resultado),
                        archivoDescargado = ArchivoDescargado(
                            nombre = resultado.nombreFichero,
                            ruta = resultado.rutaLocal,
                        ),
                    )
                }
            } catch (cancelada: CancellationException) {
                throw cancelada
            } catch (error: Exception) {
                _uiState.update {
                    it.copy(
                        descargando = null,
                        error = MensajeDeRed.desde(error),
                        errorDeDescarga = true,
                    )
                }
            } finally {
                _uiState.update { it.copy(descargando = null) }
            }
        }
    }

    /** Cancela la descarga en curso; el `.part` queda reanudable en disco. */
    fun onCancelarDescarga() {
        descargaJob?.cancel()
    }

    /** El usuario ya leyó el informe o el error; se limpian. */
    fun onInformeVisto() {
        _uiState.update { it.copy(informe = null) }
    }

    fun onErrorVisto() {
        _uiState.update { it.copy(error = null, errorDeDescarga = false) }
    }

    /** El usuario ya guardó la copia manual con «Guardar en…». */
    fun onGuardadoEn() {
        _uiState.update { it.copy(archivoDescargado = null) }
    }

    private fun programarBusqueda(retardo: Long) {
        busquedaJob?.cancel()
        cargarMasJob?.cancel()
        val consulta = _uiState.value.consultaActual()
        if (consulta.texto.isBlank() && consulta.tema.isBlank()) {
            _uiState.update {
                it.copy(
                    buscando = false,
                    cargandoMas = false,
                    resultados = emptyList(),
                    seleccionado = null,
                    siguiente = null,
                )
            }
            return
        }
        _uiState.update { it.copy(buscando = true, cargandoMas = false) }
        busquedaJob = viewModelScope.launch {
            if (retardo > 0) delay(retardo)
            buscar(consulta)
        }
    }

    private suspend fun buscar(consulta: ConsultaGutendex) {
        try {
            val pagina = withContext(ioDispatcher) { cliente.buscar(consulta) }
            _uiState.update {
                it.copy(
                    buscando = false,
                    resultados = pagina.libros,
                    seleccionado = null,
                    siguiente = pagina.siguiente,
                )
            }
        } catch (cancelada: CancellationException) {
            throw cancelada
        } catch (error: Exception) {
            _uiState.update {
                it.copy(
                    buscando = false,
                    resultados = emptyList(),
                    siguiente = null,
                    error = MensajeDeRed.desde(error),
                    errorDeDescarga = false,
                )
            }
        }
    }

    private fun GutenbergUiState.consultaActual(): ConsultaGutendex = ConsultaGutendex(
        texto = consulta,
        idioma = idioma,
        tema = tema,
        orden = orden,
    )

    private fun informeDe(resultado: ResultadoDeDescarga): String = when (resultado.estado) {
        EstadoDeDescarga.IMPORTADO -> if (resultado.copiaPublica) {
            "Añadido a la biblioteca y guardado en Download/Audilibros"
        } else {
            "Añadido a la biblioteca (no se pudo copiar a Download/Audilibros)"
        }

        EstadoDeDescarga.DUPLICADO -> if (resultado.copiaPublica) {
            "Ya estaba en la biblioteca; copia guardada en Download/Audilibros"
        } else {
            "Ya estaba en la biblioteca"
        }
    }

    companion object {
        private const val DEBOUNCE_MS = 400L

        /** Cablea la pantalla con el contenedor de la app (producción). */
        fun factory(app: AudilibrosApp): ViewModelProvider.Factory = viewModelFactory {
            initializer {
                GutenbergViewModel(
                    cliente = app.clienteGutendex,
                    descargador = app.bookDownloader,
                )
            }
        }
    }
}
