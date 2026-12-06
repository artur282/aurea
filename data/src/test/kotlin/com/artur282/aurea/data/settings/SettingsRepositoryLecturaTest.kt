package com.artur282.aurea.data.settings

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Contrato JVM de los ajustes de lectura de [SettingsRepository] sobre un
 * DataStore en memoria: por defecto 18 sp, 1,6 de interlineado, 16 dp de margen
 * y paleta Papel; lo escrito se relee tal cual; y un valor corrupto fuera de
 * rango —o una paleta desconocida— no envenena la pantalla.
 */
class SettingsRepositoryLecturaTest {

    @Test
    fun sinValoresGuardadosEmiteLosPorDefecto() = runBlocking {
        val repositorio = SettingsRepository(FakeDataStore())

        assertEquals(AjustesDeLectura.TAMANO_POR_DEFECTO, repositorio.tamanoTextoSp.first())
        assertEquals(AjustesDeLectura.INTERLINEADO_POR_DEFECTO, repositorio.interlineado.first())
        assertEquals(AjustesDeLectura.MARGEN_POR_DEFECTO, repositorio.margenLateralDp.first())
        assertEquals(AjustesDeLectura.PALETA_POR_DEFECTO, repositorio.paletaLectura.first())
    }

    @Test
    fun losAjustesDeLecturaSePersistenYSeReleen() = runBlocking {
        val dataStore = FakeDataStore()
        val repositorio = SettingsRepository(dataStore)

        repositorio.setTamanoTextoSp(24)
        repositorio.setInterlineado(1.8f)
        repositorio.setMargenLateral(24)
        repositorio.setPaletaLectura(PaletaLectura.SEPIA)

        val reabierto = SettingsRepository(dataStore)
        assertEquals(24, reabierto.tamanoTextoSp.first())
        assertEquals(1.8f, reabierto.interlineado.first())
        assertEquals(24, reabierto.margenLateralDp.first())
        assertEquals(PaletaLectura.SEPIA, reabierto.paletaLectura.first())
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

    @Test
    fun unMargenFueraDeRangoSeSaneaAlLeer() = runBlocking {
        val dataStore = FakeDataStore()
        dataStore.edit { preferencias ->
            preferencias[intPreferencesKey("lectura_margen_dp")] =
                AjustesDeLectura.MARGEN_MAXIMO + 1
        }

        assertEquals(
            AjustesDeLectura.MARGEN_POR_DEFECTO,
            SettingsRepository(dataStore).margenLateralDp.first(),
        )
    }

    @Test
    fun unaPaletaDesconocidaCaeAPapelAlLeer() = runBlocking {
        val dataStore = FakeDataStore()
        dataStore.edit { preferencias ->
            preferencias[stringPreferencesKey("lectura_paleta")] = "NEON"
        }

        assertEquals(
            AjustesDeLectura.PALETA_POR_DEFECTO,
            SettingsRepository(dataStore).paletaLectura.first(),
        )
    }

    @Test
    fun elMargenNoAdmiteValoresFueraDeRangoNiLosGuarda() = runBlocking {
        val repositorio = SettingsRepository(FakeDataStore())

        val fallo = runCatching {
            repositorio.setMargenLateral(AjustesDeLectura.MARGEN_MINIMO - 1)
        }

        assertTrue("Debe rechazar un margen fuera de rango", fallo.isFailure)
        assertEquals(AjustesDeLectura.MARGEN_POR_DEFECTO, repositorio.margenLateralDp.first())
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
