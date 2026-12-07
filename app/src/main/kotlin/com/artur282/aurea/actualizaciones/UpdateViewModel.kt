package com.artur282.aurea.actualizaciones

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.artur282.aurea.AureaApp
import com.artur282.aurea.BuildConfig
import com.artur282.aurea.core.update.ReleaseDeGitHub
import com.artur282.aurea.data.settings.SettingsRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

enum class FaseActualizacion {
    INACTIVA,
    COMPROBANDO,
    AL_DIA,
    DISPONIBLE,
    DESCARGANDO,
    INSTALANDO,
    ERROR,
}

data class UpdateUiState(
    val versionActual: String,
    val automaticas: Boolean = true,
    val fase: FaseActualizacion = FaseActualizacion.INACTIVA,
    val release: ReleaseDeGitHub? = null,
    val progreso: Float? = null,
    val mensaje: String? = null,
)

/** Estado de la sección Actualizaciones de Ajustes. */
class UpdateViewModel(
    application: Application,
    private val repo: UpdateRepository,
    private val settings: SettingsRepository,
    versionActual: String,
) : AndroidViewModel(application) {

    private val _uiState = MutableStateFlow(UpdateUiState(versionActual = versionActual))
    val uiState: StateFlow<UpdateUiState> = _uiState.asStateFlow()

    private var trabajo: Job? = null

    init {
        viewModelScope.launch {
            settings.actualizacionesAutomaticas.collect { activo ->
                _uiState.update { it.copy(automaticas = activo) }
            }
        }
    }

    fun buscar() {
        if (trabajo?.isActive == true) return
        trabajo = viewModelScope.launch {
            _uiState.update {
                it.copy(
                    fase = FaseActualizacion.COMPROBANDO,
                    progreso = null,
                    mensaje = null,
                    release = null,
                )
            }
            try {
                val release = repo.ultimaRelease()
                when {
                    release == null -> error("No se pudo leer la última release del repo.")
                    release.apk == null -> error("La última release no publica un APK.")
                    repo.hayActualizacion(release) -> _uiState.update {
                        it.copy(
                            fase = FaseActualizacion.DISPONIBLE,
                            release = release,
                            mensaje = "Nueva versión " + release.tag + " disponible.",
                        )
                    }
                    else -> _uiState.update {
                        it.copy(
                            fase = FaseActualizacion.AL_DIA,
                            mensaje = "Ya tenés la última versión.",
                        )
                    }
                }
            } catch (error: Exception) {
                _uiState.update {
                    it.copy(
                        fase = FaseActualizacion.ERROR,
                        mensaje = mensajeDe(error),
                    )
                }
            }
        }
    }

    fun descargarEInstalar() {
        val release = _uiState.value.release ?: return
        if (trabajo?.isActive == true) return
        trabajo = viewModelScope.launch {
            _uiState.update {
                it.copy(
                    fase = FaseActualizacion.DESCARGANDO,
                    progreso = 0f,
                    mensaje = null,
                )
            }
            try {
                val apk = repo.descargar(release) { bytes, total ->
                    _uiState.update { estado ->
                        estado.copy(
                            progreso = if (total > 0L) {
                                (bytes.toFloat() / total).coerceIn(0f, 1f)
                            } else {
                                null
                            },
                        )
                    }
                }
                _uiState.update {
                    it.copy(
                        fase = FaseActualizacion.INSTALANDO,
                        progreso = 1f,
                        mensaje = "Preparando la instalación…",
                    )
                }
                // Copiar 57 MB al instalador no puede bloquear el hilo principal.
                withContext(Dispatchers.IO) { repo.instalar(apk) }
                _uiState.update {
                    it.copy(mensaje = "Confirmá la instalación en el diálogo de Android.")
                }
            } catch (error: InstalacionNoPermitidaException) {
                _uiState.update {
                    it.copy(
                        fase = FaseActualizacion.ERROR,
                        mensaje = mensajeDe(error) +
                            " Habilitalo en Ajustes del sistema y volvé a intentar.",
                    )
                }
            } catch (error: Exception) {
                _uiState.update {
                    it.copy(fase = FaseActualizacion.ERROR, mensaje = mensajeDe(error))
                }
            }
        }
    }

    fun setAutomaticas(activo: Boolean) {
        viewModelScope.launch {
            settings.setActualizacionesAutomaticas(activo)
            _uiState.update { it.copy(automaticas = activo) }
            val app = getApplication<AureaApp>()
            if (activo) UpdateScheduler.programar(app) else UpdateScheduler.cancelar(app)
        }
    }

    fun abrirAjustesDeInstalacion() = repo.abrirAjustesDeInstalacion()

    private fun mensajeDe(error: Throwable): String =
        error.message?.takeIf { it.isNotBlank() }
            ?: "No se pudo completar la actualización."

    companion object {
        fun factory(app: AureaApp): ViewModelProvider.Factory =
            object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T =
                    UpdateViewModel(
                        application = app,
                        repo = app.actualizaciones,
                        settings = app.settings,
                        versionActual = BuildConfig.VERSION_NAME,
                    ) as T
            }
    }
}
