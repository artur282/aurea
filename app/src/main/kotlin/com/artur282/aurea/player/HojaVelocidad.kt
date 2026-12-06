package com.artur282.aurea.player

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.artur282.aurea.R
import com.artur282.aurea.data.settings.AjustesDeReproduccion
import com.artur282.aurea.ui.kit.BotonPrimario
import com.artur282.aurea.ui.kit.ChipFiltro
import com.artur282.aurea.ui.kit.HojaBase
import kotlin.math.roundToInt

/** Velocidades de acceso rápido de la lámina, de 0,5× a 3×. */
private val VELOCIDADES_RAPIDAS = listOf(0.5f, 1f, 1.25f, 1.5f, 2f, 3f)

/**
 * Hoja de velocidad y rebobinado: indicador grande, deslizador 0,5×–3× con
 * paso de 0,05×, micro-ajustes, chips de acceso rápido y la elección del
 * rebobinado manual al abrir el libro (5/10/15/30 s). El rebobinado
 * inteligente de las pausas largas lo decide [SmartRewindPolicy]. Todo lo
 * aplica y persiste [ReproductorViewModel]; la hoja sólo cierra.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun HojaVelocidad(
    velocidadActual: Float,
    rebobinadoActual: Int,
    onSpeed: (Float) -> Unit,
    onRebobinar: (Int) -> Unit,
    onCerrar: () -> Unit,
) {
    var velocidad by remember { mutableFloatStateOf(velocidadActual) }
    val velocidadInicial = velocidadActual
    val rebobinadoInicial = rebobinadoActual
    val haptics = LocalHapticFeedback.current
    val stepOf: (Float) -> Int = { valor -> (valor * STEPS_PER_UNIT).roundToInt() }
    // La háptica marca cada paso de 0,05×, también cuando el deslizador salta
    // varios pasos de golpe: una vibración por cruce, no por evento.
    val applyStep: (Float) -> Unit = { nueva ->
        if (stepOf(nueva) != stepOf(velocidad)) {
            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        }
        velocidad = nueva
        onSpeed(nueva)
    }

    HojaBase(onDismiss = onCerrar) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("Velocidad", style = MaterialTheme.typography.titleLarge)
                Text(
                    text = formatearVelocidad(velocidad),
                    style = MaterialTheme.typography.displaySmall,
                    color = MaterialTheme.colorScheme.primary,
                )
            }
            Slider(
                value = velocidad,
                onValueChange = { nueva ->
                    if (stepOf(nueva) != stepOf(velocidad)) {
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    }
                    velocidad = nueva
                },
                onValueChangeFinished = { onSpeed(velocidad) },
                valueRange = AjustesDeReproduccion.VELOCIDAD_MINIMA..AjustesDeReproduccion.VELOCIDAD_MAXIMA,
                colors = SliderDefaults.colors(
                    thumbColor = MaterialTheme.colorScheme.primary,
                    activeTrackColor = MaterialTheme.colorScheme.primary,
                    inactiveTrackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                ),
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                AjusteFino(
                    icono = R.drawable.ic_remove,
                    etiqueta = "-0.05×",
                    onClick = { applyStep(ajustarVelocidad(velocidad, -PASO_FINO)) },
                )
                AjusteFino(
                    icono = R.drawable.ic_restart_alt,
                    etiqueta = "Reset",
                    onClick = { applyStep(1f) },
                )
                AjusteFino(
                    icono = R.drawable.ic_add,
                    etiqueta = "+0.05×",
                    onClick = { applyStep(ajustarVelocidad(velocidad, PASO_FINO)) },
                )
            }
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                VELOCIDADES_RAPIDAS.forEach { rapida ->
                    ChipFiltro(
                        texto = formatearVelocidad(rapida),
                        seleccionado = velocidad == rapida,
                        onClick = { applyStep(rapida) },
                    )
                }
            }
            Text("Rebobinar al reanudar", style = MaterialTheme.typography.titleMedium)
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                AjustesDeReproduccion.REBOBINADOS_VALIDOS.sorted().forEach { segundos ->
                    ChipFiltro(
                        texto = "$segundos s",
                        seleccionado = rebobinadoActual == segundos,
                        onClick = { onRebobinar(segundos) },
                    )
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                TextButton(
                    onClick = {
                        onSpeed(velocidadInicial)
                        onRebobinar(rebobinadoInicial)
                        onCerrar()
                    },
                ) {
                    Text("Cancelar")
                }
                BotonPrimario(
                    texto = "Listo",
                    onClick = onCerrar,
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}

/** Píldora de micro-ajuste: icono + etiqueta, con rizo al pulsar. */
@Composable
private fun AjusteFino(icono: Int, etiqueta: String, onClick: () -> Unit) {
    Surface(
        shape = CircleShape,
        color = MaterialTheme.colorScheme.surfaceContainer,
        modifier = Modifier
            .padding(horizontal = 4.dp)
            .clickable(onClick = onClick),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Icon(
                painter = painterResource(icono),
                contentDescription = null,
                modifier = Modifier.size(18.dp),
            )
            Text(
                text = etiqueta,
                style = MaterialTheme.typography.labelLarge,
                textAlign = TextAlign.Center,
            )
        }
    }
}

private const val PASO_FINO = 0.05f

/** Pasos de 0,05× por unidad de velocidad: el mismo paso que persiste el ViewModel. */
private const val STEPS_PER_UNIT = 20f

private fun ajustarVelocidad(actual: Float, delta: Float): Float =
    (actual + delta)
        .coerceIn(
            AjustesDeReproduccion.VELOCIDAD_MINIMA,
            AjustesDeReproduccion.VELOCIDAD_MAXIMA,
        )

/** "1.25×" o "1×": sin decimales cuando la velocidad es entera. */
internal fun formatearVelocidad(velocidad: Float): String {
    val redondeada = (velocidad * 100f).roundToInt() / 100f
    val texto = if (redondeada % 1f == 0f) {
        redondeada.roundToInt().toString()
    } else {
        redondeada.toString()
    }
    return "$texto×"
}
