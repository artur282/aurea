package com.artur282.audilibros.data.settings

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.longPreferencesKey
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * Contrato JVM del límite de caché de [SettingsRepository] sobre un DataStore
 * en memoria: sin valor guardado manda el de por defecto (4 GB), lo escrito se
 * relee tal cual y un valor corrupto no desaloja audio a ciegas.
 */
class SettingsRepositoryCacheTest {

    @Test
    fun sinValorGuardadoEmiteElLimiteDeCuatroGigas() = runBlocking {
        val repositorio = SettingsRepository(FakeDataStore())

        assertEquals(
            AjustesDeCache.LIMITE_POR_DEFECTO,
            repositorio.cacheLimitBytes.first(),
        )
    }

    @Test
    fun elLimiteSePersisteYSeRelee() = runBlocking {
        val dataStore = FakeDataStore()
        val repositorio = SettingsRepository(dataStore)

        repositorio.setCacheLimitBytes(8 * AjustesDeCache.GIB)

        assertEquals(8 * AjustesDeCache.GIB, SettingsRepository(dataStore).cacheLimitBytes.first())
    }

    @Test
    fun unLimiteNoPositivoSeSaneaAlLeer() = runBlocking {
        val dataStore = FakeDataStore()
        dataStore.edit { preferencias ->
            preferencias[longPreferencesKey("cache_limit_bytes")] = 0
        }

        assertEquals(
            AjustesDeCache.LIMITE_POR_DEFECTO,
            SettingsRepository(dataStore).cacheLimitBytes.first(),
        )
    }

    @Test(expected = IllegalArgumentException::class)
    fun elLimiteNoAdmiteValoresNoPositivos() = runBlocking {
        SettingsRepository(FakeDataStore()).setCacheLimitBytes(0)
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
