package com.artur282.aurea.conversion

import android.app.Application
import android.net.Uri
import android.provider.OpenableColumns
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.artur282.aurea.AureaApp
import com.artur282.aurea.data.ConversionJobEntity
import com.artur282.aurea.data.ConversionJobRepository
import com.artur282.aurea.data.JobState
import com.artur282.aurea.voz.MENSAJE_VOZ_EN_PREPARACION
import com.artur282.aurea.voz.VoiceResolver
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** Un capítulo tal y como lo pinta [PantallaConversion]. */
data class ChapterUi(
    val index: Int,
    val title: String?,
    val state: JobState,
    val progress: Int,
    val error: String?,
)

/** Estado observable de la pantalla de conversión. */
data class ConversionUiState(
    val title: String? = null,
    val importing: Boolean = false,
    val error: String? = null,
    val chapters: List<ChapterUi> = emptyList(),
) {
    /** Capítulos terminados. */
    val doneCount: Int get() = chapters.count { it.state == JobState.DONE }

    /** Progreso medio 0..100 de todos los capítulos dados de alta. */
    val overallProgress: Int
        get() = if (chapters.isEmpty()) 0 else chapters.sumOf { it.progress } / chapters.size

    /** `true` si hay un libro importado en pantalla. */
    val hasBook: Boolean get() = title != null || chapters.isNotEmpty()

    /** Hay algún capítulo pendiente o en curso: se puede cancelar. */
    val hasActiveChapters: Boolean
        get() = chapters.any { it.state == JobState.PENDING || it.state == JobState.RUNNING }

    /** Hay algún capítulo fallido: se puede reintentar. */
    val hasFailedChapters: Boolean get() = chapters.any { it.state == JobState.FAILED }
}

/**
 * Dueño del alta del libro y de la cola de conversión que pinta la pantalla.
 *
 * Todo el trabajo de disco (leer el EPUB elegido, copiarlo, dar de alta los
 * capítulos) va en [Dispatchers.IO]; la UI sólo observa [state]. La lista de
 * capítulos viene del `Flow` de Room del libro importado, así que los estados y
 * el progreso son los que el Worker persiste, no una copia en memoria. Antes de
 * leer el fichero en memoria se comprueba el tamaño que declara el proveedor
 * SAF, para rechazar con un error normal los ficheros enormes en vez de
 * arriesgar un `OutOfMemoryError`.
 *
 * Sólo se observa un libro a la vez: importar otro cancela la observación
 * anterior pero no toca la cola, que sigue convirtiendo lo que quedara
 * pendiente (un capítulo cada vez).
 */
class ConversionViewModel internal constructor(
    application: Application,
    private val repository: ConversionJobRepository,
    private val queue: ConversionQueue,
    private val intake: BookIntake,
    private val vozDisponible: () -> Boolean = { true },
) : AndroidViewModel(application) {

    /**
     * Constructor de producción: resuelve las dependencias en el contenedor de
     * la app. La variante con dependencias explícitas la usan los tests
     * instrumentados para montar el mismo cableado con Room en memoria.
     */
    constructor(application: Application) : this(
        application,
        (application as AureaApp).conversionJobs,
        application.conversionQueue,
        application.bookIntake,
        vozDisponible = { VoiceResolver.resolve(application) != null },
    )

    private val _state = MutableStateFlow(ConversionUiState())
    val state: StateFlow<ConversionUiState> = _state.asStateFlow()

    @Volatile
    private var importedBook: ImportedBook? = null

    @Volatile
    private var chapterTitles: List<String?> = emptyList()

    private var observeJob: Job? = null

    /** Importa el EPUB elegido con SAF y lo da de alta en la cola. */
    fun importar(uri: Uri) {
        if (_state.value.importing) return
        _state.update { it.copy(importing = true, error = null) }
        viewModelScope.launch(Dispatchers.IO) {
            try {
                val imported = intake.import(readBytes(uri), nombreDe(uri))
                importedBook = imported
                chapterTitles = imported.chapterTitles
                observeJobs(imported.bookId)
                _state.update { it.copy(title = imported.title, importing = false) }
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                _state.update { it.copy(importing = false, error = error.readableMessage()) }
            }
        }
    }

    /** El usuario cerró el error: se limpia el mensaje. */
    fun onErrorVisto() {
        _state.update { it.copy(error = null) }
    }

    /** Reanuda la conversión del libro; los capítulos hechos no se reconvierten. */
    fun convertir() {
        if (!vozDisponible()) {
            _state.update { it.copy(error = MENSAJE_VOZ_EN_PREPARACION) }
            return
        }
        withBook { book -> queue.enqueueBook(book.bookId, book.chapterIndices) }
    }

    /** Cancela los trabajos activos del libro; los capítulos quedan PENDING. */
    fun cancelar() = withBook { book -> queue.cancelBook(book.bookId) }

    /** Devuelve a PENDING los capítulos fallidos y reanuda la cola. */
    fun reintentar() {
        if (!vozDisponible()) {
            _state.update { it.copy(error = MENSAJE_VOZ_EN_PREPARACION) }
            return
        }
        withBook { book -> queue.retryBook(book.bookId) }
    }

    private fun withBook(action: suspend (ImportedBook) -> Unit) {
        val book = importedBook ?: return
        _state.update { it.copy(error = null) }
        viewModelScope.launch(Dispatchers.IO) {
            try {
                action(book)
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                _state.update { it.copy(error = error.readableMessage()) }
            }
        }
    }

    private fun observeJobs(bookId: String) {
        observeJob?.cancel()
        observeJob = viewModelScope.launch {
            repository.observeJobsForBook(bookId).collect { jobs -> publishChapters(jobs) }
        }
    }

    private fun publishChapters(jobs: List<ConversionJobEntity>) {
        val titles = chapterTitles
        _state.update { current ->
            current.copy(
                chapters = jobs.map { job ->
                    ChapterUi(
                        index = job.chapterIndex,
                        title = titles.getOrNull(job.chapterIndex),
                        state = job.state,
                        progress = job.progress,
                        error = job.error,
                    )
                },
            )
        }
    }

    /** Nombre visible del documento: da título al PDF (no usa sus metadatos). */
    private fun nombreDe(uri: Uri): String? = runCatching {
        getApplication<Application>().contentResolver.query(uri, null, null, null, null)?.use { cursor ->
            val columna = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
            if (columna >= 0 && cursor.moveToFirst()) cursor.getString(columna) else null
        }
    }.getOrNull()

    private fun readBytes(uri: Uri): ByteArray {
        requireImportableSize(uri)
        return getApplication<Application>().contentResolver.openInputStream(uri)
            ?.use { it.readBytes() }
            ?: error("No se pudo abrir el archivo elegido")
    }

    private fun requireImportableSize(uri: Uri) {
        val size = reportedSize(uri) ?: return
        require(size <= MAX_EPUB_BYTES) {
            "El EPUB elegido pesa ${megabytes(size)} MB y el máximo es " +
                "${megabytes(MAX_EPUB_BYTES)} MB"
        }
    }

    private fun reportedSize(uri: Uri): Long? {
        val resolver = getApplication<Application>().contentResolver
        return resolver.query(uri, arrayOf(OpenableColumns.SIZE), null, null, null)?.use { cursor ->
            val sizeColumn = cursor.getColumnIndex(OpenableColumns.SIZE)
            if (sizeColumn < 0 || !cursor.moveToFirst() || cursor.isNull(sizeColumn)) {
                null
            } else {
                cursor.getLong(sizeColumn)
            }
        }
    }

    private fun megabytes(bytes: Long): Long = (bytes + BYTES_PER_MB - 1) / BYTES_PER_MB

    private fun Throwable.readableMessage(): String =
        message?.takeIf { it.isNotBlank() } ?: this::class.java.simpleName

    private companion object {
        const val MAX_EPUB_BYTES = 200L * 1024 * 1024
        const val BYTES_PER_MB = 1024L * 1024
    }
}
