package com.artur282.aurea.biblioteca

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import com.artur282.aurea.R
import com.artur282.aurea.voz.catalogo.VocesRemotas
import com.artur282.aurea.ui.kit.BarraProgreso
import com.artur282.aurea.ui.kit.BotonContorno
import com.artur282.aurea.ui.kit.TrazoTinta
import com.artur282.aurea.ui.theme.coloresAurea
import com.artur282.aurea.ui.theme.sombraDura
import com.artur282.aurea.voz.EstadoProvisionalVoz
import com.artur282.aurea.voz.descarga.FaseDeDescarga
import com.artur282.aurea.voz.descarga.ProgresoDeDescarga

/**
 * Aviso de la voz por defecto: la app la descarga sola al arrancar sin ninguna
 * instalada. Muestra el progreso y permite reintentar si falla; la conversión
 * queda bloqueada hasta que termine.
 */
@Composable
fun AvisoDeVoz(
    estado: EstadoProvisionalVoz,
    onReintentar: () -> Unit,
    modifier: Modifier = Modifier,
) {
    if (estado is EstadoProvisionalVoz.Instalada) return
    val esError = estado is EstadoProvisionalVoz.Error
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(TrazoTinta, MaterialTheme.coloresAurea.borde),
        modifier = modifier
            .fillMaxWidth()
            .sombraDura(
                color = MaterialTheme.coloresAurea.sombra,
                desplazamiento = 2.dp,
                radio = 12.dp,
            ),
    ) {
        Row(
            modifier = Modifier.padding(12.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.Top,
        ) {
            Box(
                modifier = Modifier.size(38.dp),
                contentAlignment = Alignment.Center,
            ) {
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    border = BorderStroke(
                        TrazoTinta,
                        if (esError) {
                            MaterialTheme.colorScheme.error
                        } else {
                            MaterialTheme.coloresAurea.borde
                        },
                    ),
                    modifier = Modifier.size(38.dp),
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            painter = painterResource(
                                if (esError) R.drawable.ic_warning else R.drawable.ic_graphic_eq,
                            ),
                            contentDescription = null,
                            tint = if (esError) {
                                MaterialTheme.colorScheme.error
                            } else {
                                MaterialTheme.colorScheme.secondary
                            },
                            modifier = Modifier.size(20.dp),
                        )
                    }
                }
            }
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text(
                    text = when {
                        esError -> "No se pudo preparar la voz"
                        estado is EstadoProvisionalVoz.SinInstalar -> "Falta la voz"
                        else -> "Preparando la voz"
                    },
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                    text = textoDe(estado),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                val porcentaje = porcentajeDe(estado)
                if (porcentaje != null) {
                    BarraProgreso(
                        progreso = porcentaje / 100f,
                        altura = 4.dp,
                        color = MaterialTheme.colorScheme.secondary,
                        modifier = Modifier.padding(top = 2.dp),
                    )
                }
                if (esError) {
                    BotonContorno(
                        texto = "Reintentar",
                        onClick = onReintentar,
                        modifier = Modifier.padding(top = 4.dp),
                    )
                } else if (estado is EstadoProvisionalVoz.SinInstalar) {
                    Text(
                        text = "Se descarga una sola vez (~" +
                            tamanoPredeterminadoMb() +
                            " MB). Conviene usar Wi-Fi.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    BotonContorno(
                        texto = "Descargar voz",
                        onClick = onReintentar,
                        modifier = Modifier.padding(top = 4.dp),
                    )
                } else {
                    Text(
                        text = "Se descarga una sola vez.",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.outline,
                    )
                }
            }
        }
    }
}

private fun textoDe(estado: EstadoProvisionalVoz): String = when (estado) {
    EstadoProvisionalVoz.Comprobando -> "Comprobando la voz instalada…"
    EstadoProvisionalVoz.SinInstalar -> "La conversión se habilita al descargarla."
    is EstadoProvisionalVoz.Descargando -> textoDeProgreso(estado.progreso)
    is EstadoProvisionalVoz.Error -> estado.mensaje
    EstadoProvisionalVoz.Instalada -> ""
}

private fun textoDeProgreso(progreso: ProgresoDeDescarga): String {
    val porcentaje = porcentajeDe(progreso)
    return when (progreso.fase) {
        FaseDeDescarga.DESCARGANDO -> if (porcentaje != null) {
            "Descargando la voz · " + porcentaje + " %"
        } else {
            "Descargando la voz…"
        }
        FaseDeDescarga.VERIFICANDO -> "Verificando el paquete…"
        FaseDeDescarga.EXTRAYENDO -> if (progreso.archivosTotales > 0) {
            "Extrayendo la voz · " + progreso.archivosHechos + "/" + progreso.archivosTotales
        } else {
            "Extrayendo la voz…"
        }
    }
}

private fun porcentajeDe(estado: EstadoProvisionalVoz): Int? = when (estado) {
    is EstadoProvisionalVoz.Descargando -> porcentajeDe(estado.progreso)
    else -> null
}

private fun porcentajeDe(progreso: ProgresoDeDescarga): Int? = when {
    progreso.hayTotal -> ((progreso.bytes * 100) / progreso.totalBytes).toInt().coerceIn(0, 100)
    progreso.archivosTotales > 0 ->
        (progreso.archivosHechos * 100 / progreso.archivosTotales).coerceIn(0, 100)
    else -> null
}

/**
 * Tamaño del paquete de voz predeterminado en MB, leído del catálogo.
 *
 * El aviso anunciaba «~126 MB», el tamaño del paquete Kokoro que ya no se
 * instala. Leerlo del catálogo evita que el texto vuelva a quedar viejo.
 */
internal fun tamanoPredeterminadoMb(): Long =
    (VocesRemotas.TODAS.firstOrNull()?.sizeBytes ?: 0L) / (1024 * 1024)
