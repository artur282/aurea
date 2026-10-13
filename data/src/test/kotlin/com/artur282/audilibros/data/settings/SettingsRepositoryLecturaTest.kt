package com.artur282.audilibros.data.settings

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * Contrato JVM de los ajustes de lectura de [SettingsRepository] sobre un
 * DataStore en memoria: por defecto 18 sp y 1,6 de interlineado; lo escrito se
 * relee tal cual; y un valor corrupto fuera de rango no envenena la pantalla.
 */
class SettingsRepositoryLecturaTest {

    @Test
    fun sinValoresGuardadosEmiteLosPorDefecto() = runBlocking {
        val repositorio = SettingsRepository(FakeDataStore())

        assertEquals(AjustesDeLectura.TAMANO_POR_DEFECTO, repositorio.tamanoTextoSp.first())
        assertEquals(AjustesDeLectura.INTERLINEADO_POR_DEFECTO, repositorio.interlineado.first())
    }

    @Test
    fun losAjustesDeLecturaSePersistenYSeReleen() = runBlocking {
        val dataStore = FakeDataStore()
        val repositorio = SettingsRepository(dataStore)

        repositorio.setTamanoTextoSp(24)
        repositorio.setInterlineado(1.8f)

        val reabierto = SettingsRepository(dataStore)
        assertEquals(24, reabierto.tamanoTextoSp.first())
        assertEquals(1.8f, reabierto.interlineado.first())
    }

    @Test
    fun unTamanoFueraDeRangoSeSaneaAlLeer() = runBlocking {
        val dataStore = FakeDataStore()
        dataStore.edit { preferencias ->
            preferencias[intPreferencesKey("lectura_tamano_sp")] =
                AjustesDeLectura.TAMANO_MAXIMO + 1
        }

        assertEquals(
            AjustesDeLectura.TAMANO_POR_DEFECTO,
            SettingsRepository(dataStore).tamanoTextoSp.first(),
        )
    }

    @Test
    fun unInterlineadoFueraDeRangoSeSaneaAlLeer() = runBlocking {
        val dataStore = FakeDataStore()
        dataStore.edit { preferencias ->
            preferencias[floatPreferencesKey("lectura_interlineado")] = 9f
        }

        assertEquals(
            AjustesDeLectura.INTERLINEADO_POR_DEFECTO,
            SettingsRepository(dataStore).interlineado.first(),
        )
    }

    @Test(expected = IllegalArgumentException::class)
    fun elTamanoNoAdmiteValoresFueraDeRango() = runBlocking {
        SettingsRepository(FakeDataStore()).setTamanoTextoSp(AjustesDeLectura.TAMANO_MINIMO - 1)
    }

    @Test(expected = IllegalArgumentException::class)
    fun elInterlineadoNoAdmiteValoresFueraDeRango() = runBlocking {
        SettingsRepository(FakeDataStore()).setInterlineado(AjustesDeLectura.INTERLINEADO_MAXIMO + 1)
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
