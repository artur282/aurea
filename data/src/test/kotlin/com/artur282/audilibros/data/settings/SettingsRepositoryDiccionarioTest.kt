package com.artur282.audilibros.data.settings

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.emptyPreferences
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * Contrato JVM de [SettingsRepository.diccionarioPronunciacion] sobre un
 * DataStore en memoria: sin valor guardado emite el diccionario vacío y lo que
 * se escribe se relee tal cual. El DataStore real en disco se cubre en el
 * instrumentado [SettingsRepositoryTest].
 */
class SettingsRepositoryDiccionarioTest {

    @Test
    fun sinDiccionarioGuardadoEmiteElVacio() = runBlocking {
        val repositorio = SettingsRepository(FakeDataStore())

        assertEquals("[]", repositorio.diccionarioPronunciacion.first())
    }

    @Test
    fun elDiccionarioSePersisteYSeRelee() = runBlocking {
        val dataStore = FakeDataStore()
        val repositorio = SettingsRepository(dataStore)
        val json = """[{"pattern":"Fulgrim","replacement":"Fúlgrim"}]"""

        repositorio.setDiccionarioPronunciacion(json)

        assertEquals(json, repositorio.diccionarioPronunciacion.first())
        assertEquals(
            json,
            SettingsRepository(dataStore).diccionarioPronunciacion.first(),
        )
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
