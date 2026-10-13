package com.artur282.audilibros.playback

import com.artur282.audilibros.data.settings.AjustesDeAudio
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Contrato JVM de las funciones puras que traducen los ajustes guardados al
 * vocabulario del dispositivo: cuántos presets ofrece y cuál se aplica, cómo se
 * llaman y cómo se recorta el realce de graves. El controlador real (con
 * `Equalizer`/`BassBoost`) se cubre en el instrumentado
 * [AudioEffectsControllerTest]; aquí no hace falta un dispositivo.
 */
class EfectosDeAudioTest {

    @Test
    fun elPresetGuardadoSeAcotaAlNumeroDelDispositivo() {
        assertEquals(4, presetEfectivo(indiceGuardado = 7, numeroDePresets = 5))
        assertEquals(0, presetEfectivo(indiceGuardado = -2, numeroDePresets = 5))
        assertEquals(2, presetEfectivo(indiceGuardado = 2, numeroDePresets = 5))
    }

    @Test
    fun sinDatosDelDispositivoSeRespetaElPresetGuardado() {
        assertEquals(3, presetEfectivo(indiceGuardado = 3, numeroDePresets = 0))
        assertEquals(0, presetEfectivo(indiceGuardado = -1, numeroDePresets = 0))
    }

    @Test
    fun losNombresDePresetSalenDelDispositivoConRelleno() {
        val nombres = nombresDePresets(numeroDePresets = 3) { indice ->
            if (indice == 1) null else "D$indice"
        }

        assertEquals(listOf("D0", "Perfil 2", "D2"), nombres)
    }

    @Test
    fun sinPresetsNoHayNombres() {
        assertTrue(nombresDePresets(numeroDePresets = 0) { "Perfil" }.isEmpty())
        assertTrue(nombresDePresets(numeroDePresets = -1) { "Perfil" }.isEmpty())
    }

    @Test
    fun elBassSeRecortaAlRangoDelEfecto() {
        assertEquals(AjustesDeAudio.BASS_MINIMO, bassEfectivo(-5))
        assertEquals(AjustesDeAudio.BASS_MAXIMO, bassEfectivo(AjustesDeAudio.BASS_MAXIMO + 1))
        assertEquals(400, bassEfectivo(400))
    }

    @Test
    fun sinSesionElEstadoNoBloqueaLaUiAntesDeReproducir() {
        assertTrue(EffectsState().available)
        assertTrue(EffectsState().presetNames.isEmpty())
    }
}
