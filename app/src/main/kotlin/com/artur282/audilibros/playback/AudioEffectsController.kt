package com.artur282.audilibros.playback

import android.media.audiofx.BassBoost
import android.media.audiofx.Equalizer
import android.util.Log
import androidx.media3.common.C
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import com.artur282.audilibros.data.settings.AjustesDeAudio
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * Estado de los efectos de audio que observa la pantalla de Ajustes.
 *
 * [available] arranca en `true` a propósito: antes de la primera sesión de
 * audio no hay forma de saber si el dispositivo soporta el motor de efectos, y
 * nacer deshabilitado castigaría a los dispositivos que sí lo soportan. En
 * cuanto una creación falla, el controlador lo pasa a `false` y la UI muestra
 * el aviso honesto; la reproducción nunca se toca.
 */
data class EffectsState(
    val available: Boolean = true,
    val presetNames: List<String> = emptyList(),
    val presetIndex: Int = 0,
    val bassPercent: Int = 0,
)

/**
 * Preset que se puede aplicar en un dispositivo con [numeroDePresets]
 * perfiles: fuera de rango cae al más cercano. Sin presets conocidos (todavía
 * no hay sesión de audio) se respeta el índice guardado para que la UI pinte
 * la selección persistida.
 */
internal fun presetEfectivo(indiceGuardado: Int, numeroDePresets: Int): Int =
    if (numeroDePresets <= 0) {
        indiceGuardado.coerceAtLeast(0)
    } else {
        indiceGuardado.coerceIn(0, numeroDePresets - 1)
    }

/**
 * Nombres de los presets del dispositivo; un nombre que el motor no sepa dar
 * cae a «Perfil N» (1-based) para que la lista nunca tenga huecos.
 */
internal fun nombresDePresets(
    numeroDePresets: Int,
    nombreDe: (Int) -> String?,
): List<String> = (0 until numeroDePresets.coerceAtLeast(0)).map { indice ->
    nombreDe(indice) ?: "Perfil ${indice + 1}"
}

/** Realce de graves recortado a la escala que acepta `BassBoost` (0..1000). */
internal fun bassEfectivo(porcentaje: Int): Int =
    porcentaje.coerceIn(AjustesDeAudio.BASS_MINIMO, AjustesDeAudio.BASS_MAXIMO)

/**
 * Aplica los ajustes de audio persistidos sobre el `ExoPlayer` del servicio:
 * saltar silencios con `setSkipSilenceEnabled` y, en la sesión de audio que el
 * player publique (`onAudioSessionIdChanged`), un `Equalizer` + `BassBoost`
 * propios (prioridad 0).
 *
 * Todo el motor `android.media.audiofx` va bajo `runCatching`: un dispositivo
 * sin efectos deja [EffectsState.available] en `false` con un aviso en el log,
 * pero ni lanza ni interrumpe la reproducción. Al cambiar de sesión los
 * efectos anteriores se liberan y se recrean sobre la nueva.
 *
 * [scope] debe compartir el hilo de aplicación del player (el del servicio):
 * así los ajustes se aplican y el estado se publica en el mismo hilo.
 */
@androidx.annotation.OptIn(UnstableApi::class)
class AudioEffectsController(
    private val player: ExoPlayer,
    private val settings: AjustesDeAudio,
    private val state: MutableStateFlow<EffectsState>,
    private val scope: CoroutineScope,
    private val createEqualizer: (Int) -> Equalizer = { sessionId -> Equalizer(0, sessionId) },
    private val createBassBoost: (Int) -> BassBoost = { sessionId -> BassBoost(0, sessionId) },
) {

    private var equalizer: Equalizer? = null
    private var bassBoost: BassBoost? = null
    private var settingsJob: Job? = null
    private var presetCount = 0
    private var appliedPreset = 0
    private var current = AjustesVigentes()

    private val listener = object : Player.Listener {
        override fun onAudioSessionIdChanged(audioSessionId: Int) {
            attachTo(audioSessionId)
        }
    }

    /** Empieza a observar los ajustes y la sesión de audio del player. */
    fun start() {
        player.addListener(listener)
        settingsJob = scope.launch {
            combine(
                settings.saltarSilencios,
                settings.ecualizadorActivo,
                settings.ecualizadorPreset,
                settings.bassBoost,
            ) { saltarSilencios, ecualizadorActivo, preset, bass ->
                AjustesVigentes(saltarSilencios, ecualizadorActivo, preset, bass)
            }.collect { ajustes ->
                current = ajustes
                applyCurrent()
            }
        }
        player.audioSessionId
            .takeIf { sessionId -> sessionId != C.AUDIO_SESSION_ID_UNSET }
            ?.let(::attachTo)
    }

    /**
     * Suelta los efectos y deja de observar; es idempotente y se llama antes
     * de liberar el player en `onDestroy`.
     */
    fun release() {
        settingsJob?.cancel()
        settingsJob = null
        player.removeListener(listener)
        releaseEffects()
    }

    private fun attachTo(audioSessionId: Int) {
        releaseEffects()
        val nuevoEcualizador = runCatching { createEqualizer(audioSessionId) }
            .onFailure { error ->
                Log.w(TAG, "Este dispositivo no ofrece ecualizador; la reproducción sigue", error)
            }
            .getOrNull()
        if (nuevoEcualizador == null) {
            markWithoutSupport()
            return
        }
        val nuevoBass = runCatching { createBassBoost(audioSessionId) }
            .onFailure { error ->
                Log.w(TAG, "Este dispositivo no ofrece realce de graves; la reproducción sigue", error)
            }
            .getOrNull()
        if (nuevoBass == null) {
            runCatching { nuevoEcualizador.release() }
            markWithoutSupport()
            return
        }
        equalizer = nuevoEcualizador
        bassBoost = nuevoBass
        presetCount = runCatching { nuevoEcualizador.numberOfPresets.toInt() }.getOrDefault(0)
        appliedPreset = runCatching { nuevoEcualizador.currentPreset.toInt() }.getOrDefault(0)
        state.update { actual ->
            actual.copy(
                available = true,
                presetNames = nombresDePresets(presetCount) { indice ->
                    runCatching { nuevoEcualizador.getPresetName(indice.toShort()) }.getOrNull()
                },
            )
        }
        applyCurrent()
    }

    private fun applyCurrent() {
        val ajustes = current
        runCatching { player.setSkipSilenceEnabled(ajustes.saltarSilencios) }
            .onFailure { error -> Log.w(TAG, "No se pudo aplicar saltar silencios", error) }
        val preset = presetEfectivo(ajustes.preset, presetCount)
        val bass = bassEfectivo(ajustes.bass)
        applyEqualizer(ajustes, preset)
        applyBass(ajustes.ecualizadorActivo, bass)
        state.update { actual -> actual.copy(presetIndex = preset, bassPercent = bass) }
    }

    private fun applyEqualizer(ajustes: AjustesVigentes, preset: Int) {
        val eq = equalizer ?: return
        runCatching {
            if (presetCount > 0 && preset != appliedPreset) {
                eq.usePreset(preset.toShort())
                appliedPreset = preset
            }
            eq.enabled = ajustes.ecualizadorActivo
        }.onFailure { error -> Log.w(TAG, "El ecualizador rechazó los ajustes", error) }
    }

    private fun applyBass(ecualizadorActivo: Boolean, fuerza: Int) {
        val bass = bassBoost ?: return
        runCatching {
            bass.setStrength(fuerza.toShort())
            bass.enabled = ecualizadorActivo && fuerza > AjustesDeAudio.BASS_MINIMO
        }.onFailure { error -> Log.w(TAG, "El realce de graves rechazó los ajustes", error) }
    }

    private fun releaseEffects() {
        runCatching { equalizer?.release() }
        runCatching { bassBoost?.release() }
        equalizer = null
        bassBoost = null
        presetCount = 0
        appliedPreset = 0
        state.update { actual -> actual.copy(presetNames = emptyList()) }
    }

    private fun markWithoutSupport() {
        state.update { actual -> actual.copy(available = false, presetNames = emptyList()) }
    }

    /** Última foto de los ajustes persistidos, aplicada al player y a los efectos. */
    private data class AjustesVigentes(
        val saltarSilencios: Boolean = AjustesDeAudio.SALTAR_SILENCIOS_POR_DEFECTO,
        val ecualizadorActivo: Boolean = AjustesDeAudio.ECUALIZADOR_ACTIVO_POR_DEFECTO,
        val preset: Int = AjustesDeAudio.PRESET_POR_DEFECTO,
        val bass: Int = AjustesDeAudio.BASS_POR_DEFECTO,
    )

    private companion object {
        const val TAG = "AudioEffects"
    }
}
