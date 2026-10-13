package com.artur282.audilibros.voz

import android.app.Application
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.artur282.audilibros.data.AudilibrosDatabase
import com.artur282.audilibros.data.VoiceRepository
import com.artur282.audilibros.data.settings.SettingsRepository
import com.artur282.audilibros.ui.theme.AudilibrosTheme
import java.io.File
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Contrato instrumentado de la pantalla de voces con raíces temporales, Room
 * en memoria y un DataStore propio del test (el singleton de la app no se
 * toca): registrar una voz de disco la anota en Room con idioma y tamaño, una
 * carpeta incompleta se lista sin fila, borrar pide confirmación con el tamaño
 * y quita carpeta y fila, y la voz por defecto se persiste.
 *
 * Escrito, no ejecutado en esta tarea (la oleada final corre los
 * instrumentados).
 */
@RunWith(AndroidJUnit4::class)
class PantallaVocesTest {

    @get:Rule
    val compose = createComposeRule()

    private val application: Application =
        InstrumentationRegistry.getInstrumentation().targetContext.applicationContext as Application

    private lateinit var database: AudilibrosDatabase
    private lateinit var dataStoreScope: CoroutineScope
    private lateinit var settingsFile: File
    private lateinit var dataStore: DataStore<Preferences>
    private lateinit var settings: SettingsRepository
    private lateinit var roots: File
    private lateinit var viewModelStore: ViewModelStore

    @Before
    fun montarElCatalogo() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        database = Room.inMemoryDatabaseBuilder(context, AudilibrosDatabase::class.java).build()
        dataStoreScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        settingsFile = File(context.cacheDir, "voces-settings-${System.nanoTime()}.preferences_pb")
        dataStore = PreferenceDataStoreFactory.create(scope = dataStoreScope) { settingsFile }
        settings = SettingsRepository(dataStore)
        roots = File(context.cacheDir, "voces-raices-${System.nanoTime()}").apply { mkdirs() }
        viewModelStore = ViewModelStore()
    }

    /**
     * Crea el ViewModel **después** de sembrar el disco: su `init` hace la
     * única reconciliación del test, de modo que esperar a `voces` garantiza
     * que no queda ninguna escritura en vuelo al cerrar la base.
     */
    private fun crearViewModel(): VocesViewModel {
        val creado = ViewModelProvider(
            viewModelStore,
            viewModelFactory {
                initializer {
                    VocesViewModel(
                        application = application,
                        voices = VoiceRepository(database.voiceDao()),
                        settings = settings,
                        roots = listOf(roots),
                        descargador = DescargadorDeVocesFalso(),
                        preview = ReproductorDeMuestraFalso(),
                    )
                }
            },
        )[VocesViewModel::class.java]
        return creado
    }

    @After
    fun limpiar() {
        viewModelStore.clear()
        database.close()
        dataStoreScope.cancel()
        settingsFile.delete()
        roots.deleteRecursively()
    }

    @Test
    fun registrarUnaVozDeDiscoLaAnotaEnRoomConIdiomaYTamano() = runBlocking {
        val tamano = crearVoz("es_ES-prueba-medium", completa = true)

        val viewModel = crearViewModel()
        esperar { viewModel.uiState.value.voces.any { it.id == "es_ES-prueba-medium" } }

        val fila = database.voiceDao().find("es_ES-prueba-medium")
        assertEquals("es-ES", fila?.language)
        assertEquals(tamano, fila?.sizeBytes)
        assertTrue(viewModel.uiState.value.voces.single().installed)
        assertEquals("es_ES-prueba-medium", settings.vozPorDefecto.first())
    }

    @Test
    fun unaCarpetaIncompletaSeListaSinAnotarseEnRoom() = runBlocking {
        crearVoz("es_ES-a-medias", completa = false)

        val viewModel = crearViewModel()
        esperar { viewModel.uiState.value.voces.any { it.id == "es_ES-a-medias" } }

        assertFalse(viewModel.uiState.value.voces.single().installed)
        assertNull(database.voiceDao().find("es_ES-a-medias"))
    }

    @Test
    fun borrarPideConfirmacionConElTamanoYQuitaCarpetaYFila() {
        runBlocking { crearVoz("voz-a-borrar", completa = true) }
        val viewModel = crearViewModel()
        compose.setContent {
            AudilibrosTheme {
                PantallaVoces(viewModel = viewModel, onProbarVoz = {})
            }
        }
        compose.waitUntil(TIMEOUT) { viewModel.uiState.value.voces.size == 1 }

        compose.onNodeWithContentDescription("Borrar voz-a-borrar").performClick()
        compose.onNodeWithText("Se borrarán", substring = true).assertIsDisplayed()
        compose.onNodeWithText("Borrar").performClick()

        compose.waitUntil(TIMEOUT) { viewModel.uiState.value.voces.isEmpty() }
        assertFalse(File(roots, "voz-a-borrar").exists())
        assertNull(runBlocking { database.voiceDao().find("voz-a-borrar") })
    }

    @Test
    fun laVozPredeterminadaSeCambiaYPersiste() = runBlocking {
        crearVoz("voz-uno", completa = true)
        crearVoz("voz-dos", completa = true)

        val viewModel = crearViewModel()
        esperar { viewModel.uiState.value.voces.size == 2 }

        viewModel.marcarPredeterminada("voz-uno")
        esperar { viewModel.uiState.value.predeterminada == "voz-uno" }
        assertEquals("voz-uno", settings.vozPorDefecto.first())
    }

    private suspend fun esperar(predicado: () -> Boolean) {
        withTimeout(TIMEOUT) {
            while (!predicado()) delay(POLL_MS)
        }
        assertTrue("La condición no se cumplió en $TIMEOUT ms", predicado())
    }

    /** Crea una voz en la raíz temporal; devuelve su tamaño real en disco. */
    private fun crearVoz(id: String, completa: Boolean): Long {
        val directorio = File(roots, id).apply { mkdirs() }
        File(directorio, "$id.onnx").writeBytes(ByteArray(2048))
        if (completa) {
            File(directorio, "tokens.txt").writeBytes(ByteArray(512))
            File(directorio, "espeak-ng-data").apply { mkdirs() }
            File(directorio, "espeak-ng-data/datos.bin").writeBytes(ByteArray(1024))
        }
        return VoiceCatalog.sizeInBytes(directorio)
    }

    private companion object {
        const val TIMEOUT = 10_000L
        const val POLL_MS = 25L
    }
}
