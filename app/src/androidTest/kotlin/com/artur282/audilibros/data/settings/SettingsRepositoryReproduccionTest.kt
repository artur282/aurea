package com.artur282.audilibros.data.settings

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import java.io.File
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Contrato instrumentado de los ajustes de reproducción: velocidad por defecto
 * y rebobinado al reanudar se persisten en DataStore y se releen; los valores
 * fuera del catálogo se rechazan antes de escribir.
 *
 * Escrito, no ejecutado en esta tarea: la oleada final corre los
 * instrumentados.
 */
@RunWith(AndroidJUnit4::class)
class SettingsRepositoryReproduccionTest {

    private lateinit var scope: CoroutineScope
    private lateinit var dataStore: DataStore<Preferences>
    private lateinit var settings: SettingsRepository

    @Before
    fun montar() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        val fichero = File(context.cacheDir, "reproductor-settings-${System.nanoTime()}.preferences_pb")
        dataStore = PreferenceDataStoreFactory.create(scope = scope) { fichero }
        settings = SettingsRepository(dataStore)
    }

    @After
    fun limpiar() {
        scope.cancel()
    }

    @Test
    fun laVelocidadYElRebobinadoSePersistenYSereleen() = runBlocking {
        assertEquals(AjustesDeReproduccion.VELOCIDAD_POR_DEFECTO, settings.velocidadPorDefecto.first())
        assertEquals(AjustesDeReproduccion.REBOBINADO_POR_DEFECTO, settings.rebobinadoSegundos.first())

        settings.setVelocidadPorDefecto(1.25f)
        settings.setRebobinadoSegundos(30)

        assertEquals(1.25f, settings.velocidadPorDefecto.first())
        assertEquals(30, settings.rebobinadoSegundos.first())
    }

    @Test
    fun losValoresFueraDeCatalogoSeRechazan() = runBlocking {
        val velocidadRechazada = lanza {
            settings.setVelocidadPorDefecto(AjustesDeReproduccion.VELOCIDAD_MAXIMA + 0.5f)
        }
        val rebobinadoRechazado = lanza { settings.setRebobinadoSegundos(7) }

        assertTrue(velocidadRechazada is IllegalArgumentException)
        assertTrue(rebobinadoRechazado is IllegalArgumentException)
        assertEquals(AjustesDeReproduccion.VELOCIDAD_POR_DEFECTO, settings.velocidadPorDefecto.first())
        assertEquals(AjustesDeReproduccion.REBOBINADO_POR_DEFECTO, settings.rebobinadoSegundos.first())
    }

    private suspend fun lanza(bloque: suspend () -> Unit): Throwable? = try {
        bloque()
        null
    } catch (error: Exception) {
        error
    }
}
