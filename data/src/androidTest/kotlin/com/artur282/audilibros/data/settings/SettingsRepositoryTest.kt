package com.artur282.audilibros.data.settings

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStoreFile
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import java.io.File
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Persistencia real del tema sobre un DataStore en disco propio del test: el
 * singleton de la app (`settings`) no se toca, así la suite puede correr en
 * paralelo con el resto de instrumentados. Escrito, no ejecutado en esta tarea
 * (la oleada final corre los instrumentados).
 */
@RunWith(AndroidJUnit4::class)
class SettingsRepositoryTest {

    private val context: Context = InstrumentationRegistry.getInstrumentation().targetContext
    private lateinit var scope: CoroutineScope
    private lateinit var archivo: File
    private lateinit var dataStore: DataStore<Preferences>
    private lateinit var repositorio: SettingsRepository

    @Before
    fun setUp() {
        scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        archivo = context.preferencesDataStoreFile(NOMBRE_PRUEBA)
        archivo.delete()
        dataStore = PreferenceDataStoreFactory.create(scope = scope) { archivo }
        repositorio = SettingsRepository(dataStore)
    }

    @After
    fun tearDown() {
        scope.cancel()
        archivo.delete()
    }

    @Test
    fun sinValorGuardadoEmiteOscuro() = runBlocking {
        assertEquals(ThemeMode.OSCURO, repositorio.themeMode.first())
    }

    @Test
    fun elTemaElegidoPersisteEnDisco() = runBlocking {
        repositorio.setThemeMode(ThemeMode.CLARO)
        assertEquals(ThemeMode.CLARO, repositorio.themeMode.first())

        scope.cancel()
        scope.coroutineContext[Job]?.join()

        val segundoScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        try {
            val reabierto = SettingsRepository(
                PreferenceDataStoreFactory.create(scope = segundoScope) { archivo },
            )
            assertEquals(ThemeMode.CLARO, reabierto.themeMode.first())
        } finally {
            segundoScope.cancel()
            segundoScope.coroutineContext[Job]?.join()
        }
    }

    @Test
    fun unValorDesconocidoEmiteOscuro() = runBlocking {
        dataStore.edit { preferencias ->
            preferencias[stringPreferencesKey("tema")] = "MORADO"
        }

        assertEquals(ThemeMode.OSCURO, repositorio.themeMode.first())
    }

    @Test
    fun sinVozPorDefectoEmiteNull() = runBlocking {
        assertNull(repositorio.vozPorDefecto.first())
    }

    @Test
    fun laVozPorDefectoPersisteYSePuedeLimpiar() = runBlocking {
        repositorio.setVozPorDefecto("es_ES-davefx-medium")
        assertEquals("es_ES-davefx-medium", repositorio.vozPorDefecto.first())

        repositorio.setVozPorDefecto(null)
        assertNull(repositorio.vozPorDefecto.first())
    }

    @Test
    fun sinDiccionarioGuardadoEmiteElJsonVacio() = runBlocking {
        assertEquals("[]", repositorio.diccionarioPronunciacion.first())
    }

    @Test
    fun elDiccionarioDePronunciacionPersisteEnDisco() = runBlocking {
        val json = """[{"pattern":"Fulgrim","replacement":"Fúlgrim"}]"""

        repositorio.setDiccionarioPronunciacion(json)

        assertEquals(json, repositorio.diccionarioPronunciacion.first())
    }

    private companion object {
        const val NOMBRE_PRUEBA = "settings-test"
    }
}
