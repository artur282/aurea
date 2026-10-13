package com.artur282.audilibros.playback

import android.os.SystemClock
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.preferencesDataStoreFile
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.artur282.audilibros.data.settings.SettingsRepository
import java.io.File
import java.util.concurrent.atomic.AtomicReference
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Contrato instrumentado de [AudioEffectsController] sobre un `ExoPlayer` real:
 * el interruptor de silencios llega al player, un dispositivo sin motor de
 * efectos sólo deja [EffectsState.available] en `false` (sin tocar la
 * reproducción) y [AudioEffectsController.release] es seguro para el
 * `onDestroy` del servicio.
 *
 * El player se crea y se toca en el hilo principal porque Media3 verifica su
 * hilo de aplicación; el controlador usa el mismo `Dispatchers.Main.immediate`
 * que [PlaybackService]. Escrito, no ejecutado en esta tarea: la oleada final
 * corre los instrumentados.
 */
@RunWith(AndroidJUnit4::class)
@androidx.annotation.OptIn(UnstableApi::class)
class AudioEffectsControllerTest {

    private val context = InstrumentationRegistry.getInstrumentation().targetContext

    private lateinit var archivo: File
    private lateinit var dataStoreScope: CoroutineScope
    private lateinit var controladorScope: CoroutineScope
    private lateinit var repositorio: SettingsRepository
    private lateinit var player: ExoPlayer

    @Before
    fun setUp() {
        archivo = context.preferencesDataStoreFile(NOMBRE_PRUEBA)
        archivo.delete()
        dataStoreScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        controladorScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
        repositorio = SettingsRepository(
            PreferenceDataStoreFactory.create(scope = dataStoreScope) { archivo },
        )
        player = enPrincipal { ExoPlayer.Builder(context).build() }
    }

    @After
    fun tearDown() {
        enPrincipal { player.release() }
        controladorScope.cancel()
        dataStoreScope.cancel()
        archivo.delete()
    }

    @Test
    fun elFlagDeSaltarSilenciosLlegaAlPlayer() {
        val estado = MutableStateFlow(EffectsState())
        val controlador = enPrincipal {
            AudioEffectsController(player, repositorio, estado, controladorScope)
                .also { it.start() }
        }

        runBlocking { repositorio.setSaltarSilencios(true) }

        esperarHasta("El player no recibió setSkipSilenceEnabled(true)") {
            enPrincipal { player.skipSilenceEnabled }
        }

        enPrincipal { controlador.release() }
    }

    @Test
    fun sinSoporteDeEfectosDeshabilitaElEstadoSinRomperLaReproduccion() {
        val estado = MutableStateFlow(EffectsState())
        val controlador = enPrincipal {
            AudioEffectsController(
                player = player,
                settings = repositorio,
                state = estado,
                scope = controladorScope,
                createEqualizer = { throw UnsupportedOperationException("sin ecualizador") },
                createBassBoost = { throw RuntimeException("sin realce de graves") },
            ).also { it.start() }
        }

        enPrincipal { player.setAudioSessionId(SESION_DE_PRUEBA) }
        esperarHasta("El estado no se marcó como sin soporte") { !estado.value.available }

        assertTrue(estado.value.presetNames.isEmpty())
        assertEquals(Player.STATE_IDLE, enPrincipal { player.playbackState })
        enPrincipal { controlador.release() }
    }

    @Test
    fun releaseTrasArrancarSinSesionNoRompeElCierreDelServicio() {
        val estado = MutableStateFlow(EffectsState())
        val controlador = enPrincipal {
            AudioEffectsController(player, repositorio, estado, controladorScope)
                .also { it.start() }
        }

        enPrincipal { controlador.release() }
        enPrincipal { controlador.release() }

        assertEquals(Player.STATE_IDLE, enPrincipal { player.playbackState })
    }

    private fun <T> enPrincipal(bloque: () -> T): T {
        val resultado = AtomicReference<T>()
        InstrumentationRegistry.getInstrumentation().runOnMainSync {
            resultado.set(bloque())
        }
        return resultado.get()
    }

    private fun esperarHasta(
        mensaje: String,
        timeoutMs: Long = TIMEOUT,
        condicion: () -> Boolean,
    ) {
        val limite = SystemClock.uptimeMillis() + timeoutMs
        while (SystemClock.uptimeMillis() < limite) {
            if (condicion()) return
            Thread.sleep(25)
        }
        fail(mensaje)
    }

    private companion object {
        const val NOMBRE_PRUEBA = "audio-effects-test"
        const val SESION_DE_PRUEBA = 1_234
        const val TIMEOUT = 3_000L
    }
}
