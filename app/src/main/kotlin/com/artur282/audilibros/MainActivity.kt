package com.artur282.audilibros

import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.artur282.audilibros.core.text.SentenceSegmenter

/**
 * Pantalla de la fase 0.
 *
 * No es una app: es una prueba de continuidad. Demuestra tres cosas de un
 * vistazo en el teléfono: que el esqueleto de 4 módulos compila, que `:app` ve
 * el código de `:core` (Kotlin/JVM puro, sin Android) y que el teléfono es el
 * que esperábamos.
 */
class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MaterialTheme {
                Surface(modifier = Modifier.fillMaxSize()) {
                    PantallaFase0(appId = packageName)
                }
            }
        }
    }
}

private const val TEXTO_DE_PRUEBA =
    "El Sr. García salió a las 3.5 de la tarde, p. ej. así. ¿Volverá? ¡Quién sabe!"

@Composable
private fun PantallaFase0(appId: String) {
    val frases = SentenceSegmenter.split(TEXTO_DE_PRUEBA)

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(24.dp),
    ) {
        Text(text = "Audilibros", style = MaterialTheme.typography.headlineMedium)
        Text(
            text = "Fase 0 — el esqueleto compila y corre en el teléfono.",
            style = MaterialTheme.typography.bodyMedium,
        )

        Spacer(Modifier.height(20.dp))

        Text(text = "Dispositivo", style = MaterialTheme.typography.titleMedium)
        Text(text = "${Build.MANUFACTURER} ${Build.MODEL}")
        Text(text = "Android ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})")

        Spacer(Modifier.height(20.dp))

        Text(
            text = ":core responde — ${frases.size} frases del texto de prueba",
            style = MaterialTheme.typography.titleMedium,
        )
        Spacer(Modifier.height(8.dp))
        frases.forEachIndexed { i, frase ->
            Text(text = "${i + 1}. $frase")
        }

        Spacer(Modifier.height(20.dp))
        Text(
            text = "app id: $appId",
            style = MaterialTheme.typography.bodySmall,
        )
    }
}
