package com.artur282.aurea.player

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.artur282.aurea.R
import com.artur282.aurea.ui.kit.BotonContorno
import com.artur282.aurea.ui.kit.BotonPrimario
import com.artur282.aurea.ui.kit.ChipFiltro
import com.artur282.aurea.ui.kit.HojaBase

/** Tag del interruptor de fundido para los tests instrumentados. */
const val TAG_SWITCH_FUNDIDO = "fundido"

/**
 * Hoja del temporizador de apagado: dial con la cuenta atrás, presets
 * 5/15/30/45/60 minutos, parada al acabar el capítulo, parada al acabar la
 * frase activa del read-along y fundido gradual opcional en los últimos 30 s.
 * La cuenta atrás y la pausa viven en [ReproductorViewModel]; aquí sólo se
 * elige y se cierra.
 *
 * «Fin de frase» necesita el `endMs` de la frase que suena
 * ([finDeFraseMs]); sin sidecar o sin frase activa el chip queda atenuado y la
 * hoja explica que, por ahora, hay que usar fin de capítulo.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun HojaTemporizador(
    activo: TemporizadorApagado,
    restanteMs: Long?,
    fadeActivo: Boolean,
    onSleep: (TemporizadorApagado, Boolean) -> Unit,
    onCerrar: () -> Unit,
    contexto: String? = null,
    finDeFraseMs: Long? = null,
    onSleepFinDeFrase: (Long) -> Unit = { onSleep(TemporizadorApagado.FinDeCapitulo, false) },
) {
    var seleccion by remember { mutableStateOf(activo) }
    var fade by remember { mutableStateOf(fadeActivo) }

    HojaBase(onDismiss = onCerrar) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Temporizador de apagado",
                        style = MaterialTheme.typography.titleLarge,
                    )
                    contexto?.let {
                        Text(
                            text = it,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                        )
                    }
                }
                IconButton(onClick = onCerrar) {
                    Icon(
                        painter = painterResource(R.drawable.ic_close),
                        contentDescription = "Cerrar",
                    )
                }
            }
            DialTemporizador(
                seleccion = seleccion,
                activo = activo,
                restanteMs = restanteMs,
            )
            if (seleccion is TemporizadorApagado.Duracion) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { fade = !fade }
                        .padding(vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Icon(
                        painter = painterResource(R.drawable.ic_volume_down),
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(16.dp),
                    )
                    Text(
                        text = "Desvanecimiento gradual los últimos 30 s",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.weight(1f),
                    )
                    Switch(
                        checked = fade,
                        onCheckedChange = { activoFade -> fade = activoFade },
                        modifier = Modifier.testTag(TAG_SWITCH_FUNDIDO),
                    )
                }
            }
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                ChipFiltro(
                    texto = "Desactivado",
                    seleccionado = seleccion == TemporizadorApagado.Inactivo,
                    onClick = { seleccion = TemporizadorApagado.Inactivo },
                )
                TemporizadorApagado.Duracion.MINUTOS_VALIDOS.sorted().forEach { minutos ->
                    ChipFiltro(
                        texto = "$minutos min",
                        seleccionado = seleccion == TemporizadorApagado.Duracion(minutos),
                        onClick = { seleccion = TemporizadorApagado.Duracion(minutos) },
                    )
                }
                ChipFiltro(
                    texto = "Fin de capítulo",
                    seleccionado = seleccion == TemporizadorApagado.FinDeCapitulo,
                    onClick = { seleccion = TemporizadorApagado.FinDeCapitulo },
                )
                ChipFiltro(
                    texto = "Fin de frase",
                    seleccionado = seleccion == TemporizadorApagado.FinDeFrase,
                    onClick = {
                        if (finDeFraseMs != null) seleccion = TemporizadorApagado.FinDeFrase
                    },
                    modifier = Modifier
                        .alpha(if (finDeFraseMs != null) 1f else 0.38f)
                        .semantics { if (finDeFraseMs == null) disabled() },
                )
            }
            if (finDeFraseMs == null) {
                Text(
                    text = "Fin de frase necesita el texto sincronizado del capítulo; " +
                        "mientras tanto, usa Fin de capítulo.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                if (activo != TemporizadorApagado.Inactivo) {
                    BotonContorno(
                        texto = "Desactivar",
                        onClick = {
                            onSleep(TemporizadorApagado.Inactivo, false)
                            onCerrar()
                        },
                    )
                }
                BotonPrimario(
                    texto = textoIniciar(seleccion),
                    onClick = {
                        when (val opcion = seleccion) {
                            TemporizadorApagado.Inactivo -> Unit
                            is TemporizadorApagado.Duracion -> {
                                onSleep(opcion, fade)
                                onCerrar()
                            }

                            TemporizadorApagado.FinDeCapitulo -> {
                                onSleep(opcion, false)
                                onCerrar()
                            }

                            TemporizadorApagado.FinDeFrase -> finDeFraseMs?.let { fin ->
                                onSleepFinDeFrase(fin)
                                onCerrar()
                            }
                        }
                    },
                    icono = painterResource(R.drawable.ic_snooze),
                    habilitado = when (seleccion) {
                        TemporizadorApagado.Inactivo -> false
                        is TemporizadorApagado.Duracion -> true
                        TemporizadorApagado.FinDeCapitulo -> true
                        TemporizadorApagado.FinDeFrase -> finDeFraseMs != null
                    },
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}

/** Dial circular con la cuenta atrás (o la duración elegida) en el centro. */
@Composable
private fun DialTemporizador(
    seleccion: TemporizadorApagado,
    activo: TemporizadorApagado,
    restanteMs: Long?,
) {
    val fraccion = fraccionDelDial(seleccion, activo, restanteMs)
    val enCurso = activo is TemporizadorApagado.Duracion && restanteMs != null
    Box(
        modifier = Modifier.fillMaxWidth(),
        contentAlignment = Alignment.Center,
    ) {
        Box(modifier = Modifier.size(132.dp), contentAlignment = Alignment.Center) {
            CircularProgressIndicator(
                progress = { fraccion },
                modifier = Modifier.fillMaxSize(),
                color = MaterialTheme.colorScheme.primary,
                strokeWidth = 6.dp,
                trackColor = MaterialTheme.colorScheme.surfaceVariant,
                strokeCap = StrokeCap.Round,
            )
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    text = textoDelDial(seleccion, activo, restanteMs),
                    style = MaterialTheme.typography.headlineMedium,
                    textAlign = TextAlign.Center,
                    maxLines = 1,
                )
                Text(
                    text = etiquetaDelDial(seleccion, enCurso),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(top = 2.dp),
                )
            }
        }
    }
}

private fun fraccionDelDial(
    seleccion: TemporizadorApagado,
    activo: TemporizadorApagado,
    restanteMs: Long?,
): Float = when {
    activo is TemporizadorApagado.Duracion && restanteMs != null && activo.minutos > 0 ->
        (restanteMs.toFloat() / (activo.minutos * MS_POR_MINUTO).toFloat()).coerceIn(0f, 1f)

    seleccion is TemporizadorApagado.Duracion -> 1f
    seleccion == TemporizadorApagado.FinDeCapitulo -> 1f
    seleccion == TemporizadorApagado.FinDeFrase -> 1f
    else -> 0f
}

private fun textoDelDial(
    seleccion: TemporizadorApagado,
    activo: TemporizadorApagado,
    restanteMs: Long?,
): String = when {
    activo is TemporizadorApagado.Duracion && restanteMs != null -> formatearTiempo(restanteMs)
    seleccion is TemporizadorApagado.Duracion -> "%02d:00".format(seleccion.minutos)
    seleccion == TemporizadorApagado.FinDeCapitulo -> "Fin"
    seleccion == TemporizadorApagado.FinDeFrase -> "Frase"
    else -> "--:--"
}

private fun etiquetaDelDial(seleccion: TemporizadorApagado, enCurso: Boolean): String = when {
    seleccion is TemporizadorApagado.Duracion && enCurso -> "RESTANTES"
    seleccion is TemporizadorApagado.Duracion -> "MINUTOS"
    seleccion == TemporizadorApagado.FinDeCapitulo -> "AL ACABAR EL CAPÍTULO"
    seleccion == TemporizadorApagado.FinDeFrase -> "AL ACABAR LA FRASE"
    else -> "DESACTIVADO"
}

private fun textoIniciar(opcion: TemporizadorApagado): String = when (opcion) {
    TemporizadorApagado.Inactivo -> "Iniciar"
    is TemporizadorApagado.Duracion -> "Iniciar (${opcion.minutos} min)"
    TemporizadorApagado.FinDeCapitulo -> "Iniciar (fin de capítulo)"
    TemporizadorApagado.FinDeFrase -> "Iniciar (fin de frase)"
}

private const val MS_POR_MINUTO = 60_000L
