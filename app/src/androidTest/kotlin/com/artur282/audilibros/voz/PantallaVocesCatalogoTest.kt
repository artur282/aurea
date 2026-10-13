package com.artur282.audilibros.voz

import android.app.Application
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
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
import com.artur282.audilibros.voz.catalogo.FuenteDeVoz
import com.artur282.audilibros.voz.catalogo.MuestraDeVoz
import com.artur282.audilibros.voz.catalogo.OrigenDeVoz
import com.artur282.audilibros.voz.catalogo.VozRemota
import com.artur282.audilibros.voz.descarga.DescargadorDeVoces
import java.io.File
import java.io.IOException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Contrato instrumentado de la sección «Voces en línea»: la tarjeta lista
 * idioma/tamaño y marca las instaladas (sin botón de descarga), la descarga
 * publica su progreso y al terminar deja la voz reconciliada, la muestra
 * alterna con Detener a través del reproductor, y un fallo de GitHub ofrece
 * «Probar desde HuggingFace». Los fakes de [DoblesDeVoz] aíslan la red.
 *
 * Escrito, no ejecutado en esta tarea (la oleada final corre los
 * instrumentados).
 */
@RunWith(AndroidJUnit4::class)
class PantallaVocesCatalogoTest {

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
        settingsFile = File(context.cacheDir, "voces-online-${System.nanoTime()}.preferences_pb")
        dataStore = PreferenceDataStoreFactory.create(scope = dataStoreScope) { settingsFile }
        settings = SettingsRepository(dataStore)
        roots = File(context.cacheDir, "voces-online-raiz-${System.nanoTime()}").apply { mkdirs() }
        viewModelStore = ViewModelStore()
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
    fun laSeccionEnLineaListaIdiomaTamanoYLaInstaladaSinDescargar() {
        runBlocking { crearVozEnDisco(VOZ_INSTALADA.id) }
        val viewModel = crearViewModel()

        compose.setContent {
            AudilibrosTheme {
                PantallaVoces(viewModel = viewModel, onProbarVoz = {})
            }
        }
        esperarEstado(viewModel) { estado ->
            estado.catalogoRemoto.size == 2 && estado.catalogoRemoto.any { it.instalada }
        }

        compose.onNodeWithTag(TAG_LISTA_VOCES)
            .performScrollToNode(hasTestTag(tagDescargarVoz(VOZ_GITHUB.id)))
        compose.onNodeWithTag(tagDescargarVoz(VOZ_GITHUB.id)).assertExists()
        compose.onNodeWithTag(tagDescargarVoz(VOZ_INSTALADA.id)).assertDoesNotExist()

        compose.onNodeWithTag(TAG_LISTA_VOCES)
            .performScrollToNode(hasTestTag(tagMuestraDeVoz(MUESTRA_URL)))
        compose.onNodeWithText(
            "es-ES · ${formatVoiceSize(VOZ_GITHUB.sizeBytes)}",
        ).assertExists()
    }

    @Test
    fun descargarUnaVozRemotaLaDejaInstaladaYSinBoton() {
        val descargador = DescargadorDeVocesFalso(
            alInstalar = { voz -> crearVozEnDisco(voz.id).let { File(roots, voz.id) } },
        )
        val viewModel = crearViewModel(descargador = descargador)

        compose.setContent {
            AudilibrosTheme {
                PantallaVoces(viewModel = viewModel, onProbarVoz = {})
            }
        }
        esperarEstado(viewModel) { it.catalogoRemoto.size == 2 }

        compose.onNodeWithTag(TAG_LISTA_VOCES)
            .performScrollToNode(hasTestTag(tagDescargarVoz(VOZ_GITHUB.id)))
        compose.onNodeWithTag(tagDescargarVoz(VOZ_GITHUB.id)).performClick()

        esperarEstado(viewModel) { estado ->
            estado.catalogoRemoto.any { it.voz.id == VOZ_GITHUB.id && it.instalada }
        }
        assertEquals(1, descargador.llamadas)
        assertEquals(OrigenDeVoz.GITHUB_TARBZ2, descargador.ultimaFuente?.origen)
        compose.onNodeWithTag(tagDescargarVoz(VOZ_GITHUB.id)).assertDoesNotExist()
    }

    @Test
    fun laMuestraAlternaEntreMuestraYDetener() {
        val preview = ReproductorDeMuestraFalso()
        val viewModel = crearViewModel(preview = preview)

        compose.setContent {
            AudilibrosTheme {
                PantallaVoces(viewModel = viewModel, onProbarVoz = {})
            }
        }
        esperarEstado(viewModel) { it.catalogoRemoto.size == 2 }

        compose.onNodeWithTag(TAG_LISTA_VOCES)
            .performScrollToNode(hasTestTag(tagMuestraDeVoz(MUESTRA_URL)))
        compose.onNodeWithTag(tagMuestraDeVoz(MUESTRA_URL)).performClick()
        esperarEstado(viewModel) { it.muestraSonando == MUESTRA_URL }
        compose.onNodeWithText("Detener").assertExists()

        compose.onNodeWithTag(tagMuestraDeVoz(MUESTRA_URL)).performClick()
        esperarEstado(viewModel) { it.muestraSonando == null }
        compose.onNodeWithText("Muestra").assertExists()
    }

    @Test
    fun unFalloDeGitHubOfreceProbarLaFuenteAlternativa() {
        val descargador = DescargadorDeVocesFalso(error = IOException("sin red"))
        val viewModel = crearViewModel(descargador = descargador)

        compose.setContent {
            AudilibrosTheme {
                PantallaVoces(viewModel = viewModel, onProbarVoz = {})
            }
        }
        esperarEstado(viewModel) { it.catalogoRemoto.size == 2 }

        compose.onNodeWithTag(TAG_LISTA_VOCES)
            .performScrollToNode(hasTestTag(tagDescargarVoz(VOZ_GITHUB.id)))
        compose.onNodeWithTag(tagDescargarVoz(VOZ_GITHUB.id)).performClick()
        esperarEstado(viewModel) { estado ->
            estado.catalogoRemoto.any { it.voz.id == VOZ_GITHUB.id && it.error != null }
        }
        assertTrue(
            viewModel.uiState.value.catalogoRemoto
                .single { it.voz.id == VOZ_GITHUB.id }
                .ofreceAlternativa,
        )

        compose.onNodeWithTag(TAG_LISTA_VOCES)
            .performScrollToNode(hasTestTag(TAG_SECCION_ONLINE))
        compose.onNodeWithText("Probar desde HuggingFace").performClick()

        compose.waitUntil(5_000) { descargador.llamadas == 2 }
        assertEquals(OrigenDeVoz.HUGGINGFACE_ARCHIVOS, descargador.ultimaFuente?.origen)
        assertFalse(File(roots, VOZ_GITHUB.id).exists())
    }

    @Test
    fun unFalloSePuedeReintentarSinCambiarDeFuente() {
        val descargador = DescargadorDeVocesFalso(error = IOException("sin red"))
        val viewModel = crearViewModel(descargador = descargador)

        compose.setContent {
            AudilibrosTheme {
                PantallaVoces(viewModel = viewModel, onProbarVoz = {})
            }
        }
        esperarEstado(viewModel) { it.catalogoRemoto.size == 2 }

        compose.onNodeWithTag(TAG_LISTA_VOCES)
            .performScrollToNode(hasTestTag(tagDescargarVoz(VOZ_GITHUB.id)))
        compose.onNodeWithTag(tagDescargarVoz(VOZ_GITHUB.id)).performClick()
        esperarEstado(viewModel) { estado ->
            estado.catalogoRemoto.any { it.voz.id == VOZ_GITHUB.id && it.error != null }
        }

        compose.onNodeWithTag(TAG_LISTA_VOCES)
            .performScrollToNode(hasText("Reintentar"))
        compose.onNodeWithText("Reintentar").performClick()

        compose.waitUntil(5_000) { descargador.llamadas == 2 }
        assertEquals(OrigenDeVoz.GITHUB_TARBZ2, descargador.ultimaFuente?.origen)
    }

    private fun crearViewModel(
        catalogo: List<VozRemota> = listOf(VOZ_GITHUB, VOZ_INSTALADA),
        descargador: DescargadorDeVoces = DescargadorDeVocesFalso(),
        preview: ReproductorDeMuestra = ReproductorDeMuestraFalso(),
    ): VocesViewModel = ViewModelProvider(
        viewModelStore,
        viewModelFactory {
            initializer {
                VocesViewModel(
                    application = application,
                    voices = VoiceRepository(database.voiceDao()),
                    settings = settings,
                    roots = listOf(roots),
                    catalogo = catalogo,
                    descargador = descargador,
                    preview = preview,
                )
            }
        },
    )[VocesViewModel::class.java]

    private fun esperarEstado(viewModel: VocesViewModel, condicion: (VocesUiState) -> Boolean) {
        compose.waitUntil(TIMEOUT) { condicion(viewModel.uiState.value) }
    }

    /** Crea una voz completa en [roots]; devuelve la carpeta. */
    private fun crearVozEnDisco(id: String): File {
        val directorio = File(roots, id).apply { mkdirs() }
        File(directorio, "$id.onnx").writeBytes(ByteArray(2048))
        File(directorio, "tokens.txt").writeBytes(ByteArray(512))
        File(directorio, "espeak-ng-data").apply { mkdirs() }
        File(directorio, "espeak-ng-data/datos.bin").writeBytes(ByteArray(1024))
        return directorio
    }

    private companion object {
        const val TIMEOUT = 10_000L
        const val MUESTRA_URL =
            "https://huggingface.co/rhasspy/piper-voices/resolve/main/es/es_ES/davefx/" +
                "medium/samples/speaker_0.mp3"

        val VOZ_GITHUB = VozRemota(
            id = "es_ES-davefx-medium",
            nombre = "DaveFX · medium",
            idioma = "es-ES",
            speakerId = null,
            sizeBytes = 67_184_952,
            muestras = listOf(MuestraDeVoz("Muestra", MUESTRA_URL, 0)),
            fuentes = listOf(
                FuenteDeVoz(
                    origen = OrigenDeVoz.GITHUB_TARBZ2,
                    url = "https://github.com/k2-fsa/sherpa-onnx/releases/download/" +
                        "tts-models/vits-piper-es_ES-davefx-medium.tar.bz2",
                    sha256 = "a3f6beb54a9cb893279f72978a22f807a4d9fc9c7848157b524d5cc7b7f58b22",
                    sizeBytes = 67_184_952,
                ),
                FuenteDeVoz(
                    origen = OrigenDeVoz.HUGGINGFACE_ARCHIVOS,
                    url = "https://huggingface.co/csukuangfj/vits-piper-es_ES-davefx-medium",
                    sha256 = null,
                    sizeBytes = 81_203_135,
                ),
            ),
        )

        val VOZ_INSTALADA = VozRemota(
            id = "voz-ya-instalada",
            nombre = "Voz instalada",
            idioma = "es-ES",
            speakerId = null,
            sizeBytes = 2_048,
            muestras = emptyList(),
            fuentes = listOf(
                FuenteDeVoz(
                    origen = OrigenDeVoz.GITHUB_TARBZ2,
                    url = "https://github.com/k2-fsa/sherpa-onnx/releases/download/" +
                        "tts-models/vits-piper-voz-ya-instalada.tar.bz2",
                    sha256 = "b".repeat(64),
                    sizeBytes = 2_048,
                ),
            ),
        )
    }
}
