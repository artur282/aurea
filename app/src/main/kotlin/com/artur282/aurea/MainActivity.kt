package com.artur282.aurea

import android.os.Bundle
import android.util.Log
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Surface
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.core.view.WindowCompat
import androidx.lifecycle.lifecycleScope
import com.artur282.aurea.data.settings.ThemeMode
import com.artur282.aurea.ui.AureaAppShell
import com.artur282.aurea.ui.onboarding.PantallaPrimerArranque
import com.artur282.aurea.ui.theme.AureaTheme
import com.artur282.aurea.ui.theme.shouldUseDarkTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Punto de entrada. El primer arranque pasa por [PantallaPrimerArranque]
 * (bienvenida y permiso de notificaciones); después, la biblioteca es la
 * pantalla de inicio del [AureaAppShell]. El tema se lee de
 * [AureaApp.settings] (DataStore) y se aplica a toda la composición.
 *
 * En [onCreate] arranca la cola de conversión: recupera los capítulos que
 * quedaron `RUNNING` al morir el proceso y reanuda la cola pendiente. Se hace
 * aquí (y no en el proceso en segundo plano) para que abrir la app sea la señal
 * de reanudación.
 */
class MainActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        val app = application as AureaApp
        app.conversionQueue.start()
        reconciliarLibrosLegacy(app)
        setContent {
            val themeMode by app.settings.themeMode.collectAsState(initial = ThemeMode.OSCURO)
            val primerArranque by app.settings.primerArranqueCompletado
                .collectAsState(initial = null)
            // Con edge-to-edge las barras son transparentes sobre el fondo de
            // la app: sus iconos deben seguir el tema efectivo (oscuro/claro),
            // no el del sistema, o desaparecen en CLARO.
            val oscuro = shouldUseDarkTheme(themeMode, isSystemInDarkTheme())
            SideEffect {
                WindowCompat.getInsetsController(window, window.decorView).apply {
                    isAppearanceLightStatusBars = !oscuro
                    isAppearanceLightNavigationBars = !oscuro
                }
            }
            AureaTheme(themeMode = themeMode) {
                Surface(modifier = Modifier.fillMaxSize()) {
                    when (primerArranque) {
                        // DataStore aún no respondió: una espera visible es
                        // mejor que una Surface en blanco.
                        null -> Box(
                            modifier = Modifier.fillMaxSize(),
                            contentAlignment = Alignment.Center,
                        ) {
                            CircularProgressIndicator()
                        }
                        false -> PantallaPrimerArranque(
                            onCompletar = {
                                lifecycleScope.launch {
                                    app.settings.setPrimerArranqueCompletado(true)
                                }
                            },
                        )
                        true -> AureaAppShell(
                            themeMode = themeMode,
                            onThemeModeChange = { modo ->
                                lifecycleScope.launch { app.settings.setThemeMode(modo) }
                            },
                        )
                    }
                }
            }
        }
    }

    /**
     * La cola no encola capítulos con la app en segundo plano (Android 12+ no
     * deja arrancar ahí el FGS); al volver a primer plano este callback la
     * reanuda. `super.onStart()` primero para que el contador de actividades
     * del contenedor ya cuente esta actividad.
     */
    override fun onStart() {
        super.onStart()
        (application as AureaApp).conversionQueue.onAppForegrounded()
    }

    /**
     * Un solo pase de reconciliación al arrancar: las filas con id legacy (fase
     * 3, ids por nombre) se reescriben con el SHA-256 de su origen y, si ya
     * existía la canónica, se fusionan. Idempotente y en segundo plano.
     */
    private fun reconciliarLibrosLegacy(app: AureaApp) {
        lifecycleScope.launch {
            val absorbed = withContext(Dispatchers.IO) { app.books.reconcileLegacyBooks() }
            if (absorbed > 0) {
                Log.i(TAG, "Reconciliados $absorbed libros con id legacy contra su SHA-256")
            }
        }
    }

    private companion object {
        const val TAG = "MainActivity"
    }
}
