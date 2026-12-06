package com.artur282.aurea.data.settings

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.emptyPreferences
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Contrato JVM del interruptor del doble toque Bluetooth de
 * [SettingsRepository] sobre un DataStore en memoria: arranca activo sin valor
 * guardado y lo escrito se relee tal cual. El DataStore real en disco se cubre
 * en los tests instrumentados.
 */
class SettingsRepositoryBluetoothTest {

    @Test
    fun sinValorGuardadoElDobleToqueEstaActivo() = runBlocking {
        val repositorio = SettingsRepository(FakeDataStore())

        assertTrue(AjustesDeReproduccion.DOBLE_TOQUE_POR_DEFECTO)
        assertTrue(repositorio.dobleToqueBluetooth.first())
    }

    @Test
    fun elInterruptorSePersisteYSeRelee() = runBlocking {
        val dataStore = FakeDataStore()
        val repositorio = SettingsRepository(dataStore)

        repositorio.setDobleToqueBluetooth(false)
        assertFalse(SettingsRepository(dataStore).dobleToqueBluetooth.first())

        repositorio.setDobleToqueBluetooth(true)
        assertTrue(SettingsRepository(dataStore).dobleToqueBluetooth.first())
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
