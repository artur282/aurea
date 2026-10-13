package com.artur282.audilibros.data.settings

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.intPreferencesKey
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Contrato JVM de los ajustes de audio de [SettingsRepository] sobre un
 * DataStore en memoria: por defecto los silencios no se saltan, el ecualizador
 * arranca apagado y sin realce de graves; lo escrito se relee tal cual; y un
 * valor corrupto fuera de rango no envenena el reproductor. El DataStore real
 * en disco se cubre en el instrumentado [SettingsRepositoryTest].
 */
class SettingsRepositoryAudioTest {

    @Test
    fun sinValoresGuardadosEmiteLosPorDefecto() = runBlocking {
        val repositorio = SettingsRepository(FakeDataStore())

        assertFalse(repositorio.saltarSilencios.first())
        assertFalse(repositorio.ecualizadorActivo.first())
        assertEquals(AjustesDeAudio.PRESET_POR_DEFECTO, repositorio.ecualizadorPreset.first())
        assertEquals(AjustesDeAudio.BASS_POR_DEFECTO, repositorio.bassBoost.first())
    }

    @Test
    fun losAjustesDeAudioSePersistenYSeReleen() = runBlocking {
        val dataStore = FakeDataStore()
        val repositorio = SettingsRepository(dataStore)

        repositorio.setSaltarSilencios(true)
        repositorio.setEcualizadorActivo(true)
        repositorio.setEcualizadorPreset(3)
        repositorio.setBassBoost(650)

        val reabierto = SettingsRepository(dataStore)
        assertTrue(reabierto.saltarSilencios.first())
        assertTrue(reabierto.ecualizadorActivo.first())
        assertEquals(3, reabierto.ecualizadorPreset.first())
        assertEquals(650, reabierto.bassBoost.first())
    }

    @Test
    fun unBassFueraDeRangoSeSaneaAlLeer() = runBlocking {
        val dataStore = FakeDataStore()
        dataStore.edit { preferencias ->
            preferencias[intPreferencesKey("bass_boost")] = AjustesDeAudio.BASS_MAXIMO + 1
        }

        assertEquals(
            AjustesDeAudio.BASS_POR_DEFECTO,
            SettingsRepository(dataStore).bassBoost.first(),
        )
    }

    @Test
    fun unPresetNegativoSeSaneaAlLeer() = runBlocking {
        val dataStore = FakeDataStore()
        dataStore.edit { preferencias ->
            preferencias[intPreferencesKey("ecualizador_preset")] = -4
        }

        assertEquals(
            AjustesDeAudio.PRESET_POR_DEFECTO,
            SettingsRepository(dataStore).ecualizadorPreset.first(),
        )
    }

    @Test(expected = IllegalArgumentException::class)
    fun elBassNoAdmiteValoresFueraDeRango() = runBlocking {
        SettingsRepository(FakeDataStore()).setBassBoost(AjustesDeAudio.BASS_MAXIMO + 1)
    }

    @Test(expected = IllegalArgumentException::class)
    fun elPresetNoAdmiteIndicesNegativos() = runBlocking {
        SettingsRepository(FakeDataStore()).setEcualizadorPreset(-1)
    }

    private class FakeDataStore(
        initial: Preferences = emptyPreferences(),
    ) : DataStore<Preferences> {

        private val state = MutableStateFlow(initial)

        override val data: Flow<Preferences> = state

        override suspend fun updateData(
            transform: suspend (Preferences) -> Preferences,
        ): Preferences {
            val updated = transform(state.value)
            state.value = updated
            return updated
        }
    }
}
