package com.artur282.aurea.ui.onboarding

import android.Manifest
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.border
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.artur282.aurea.R
import com.artur282.aurea.ui.kit.BotonPrimario
import com.artur282.aurea.ui.kit.TrazoTinta
import com.artur282.aurea.ui.theme.coloresAurea
import com.artur282.aurea.ui.kit.BotonTonal

/** Tag de la pantalla de primer arranque para los tests instrumentados. */
const val TAG_PRIMER_ARRANQUE = "primer-arranque"

/** Tag del botón «Empezar a escuchar» para los tests instrumentados. */
const val TAG_EMPEZAR = "empezar-a-escuchar"

/**
 * Primer arranque según la lámina `primer_arranque_y_permisos`: bienvenida con
 * las tres promesas del motor local y, en el segundo paso, el permiso de
 * notificaciones (controles multimedia y aviso de síntesis). Completar el
 * segundo paso marca el arranque como hecho en DataStore.
 */
@Composable
fun PantallaPrimerArranque(
    onCompletar: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var paso by rememberSaveable { mutableIntStateOf(0) }
    var permisoDenegado by rememberSaveable { mutableStateOf(false) }
    // Atrás en el paso de permisos vuelve a la bienvenida en vez de cerrar la
    // app a mitad del onboarding.
    BackHandler(enabled = paso == 1) { paso = 0 }
    val permiso = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { concedido ->
        if (concedido) {
            onCompletar()
        } else {
            permisoDenegado = true
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .systemBarsPadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 24.dp)
            .testTag(TAG_PRIMER_ARRANQUE),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        when (paso) {
            0 -> PasoBienvenida(onContinuar = { paso = 1 })
            else -> PasoPermisos(
                permisoDenegado = permisoDenegado,
                pedirPermiso = {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        permiso.launch(Manifest.permission.POST_NOTIFICATIONS)
                    } else {
                        // Sin permiso en tiempo de ejecución no hay nada que
                        // preguntar: continuar es la única acción posible.
                        onCompletar()
                    }
                },
                onEmpezar = onCompletar,
            )
        }
        IndicadorDePaso(paso = paso, modifier = Modifier.padding(top = 20.dp))
    }
}

@Composable
private fun PasoBienvenida(onContinuar: () -> Unit) {
    Image(
        painter = painterResource(R.drawable.logo_aurea),
        contentDescription = null,
        modifier = Modifier
            .padding(top = 8.dp)
            .size(120.dp)
            .clip(RoundedCornerShape(20.dp))
            .border(TrazoTinta, MaterialTheme.coloresAurea.borde, RoundedCornerShape(20.dp)),
    )
    Text(
        text = "MOTOR NEURONAL AUTÓNOMO",
        style = MaterialTheme.typography.labelMedium,
        color = MaterialTheme.colorScheme.primary,
        fontWeight = FontWeight.SemiBold,
        modifier = Modifier.padding(top = 16.dp),
    )
    Text(
        text = "Tus libros, ahora con voz propia",
        style = MaterialTheme.typography.headlineSmall,
        fontWeight = FontWeight.SemiBold,
        textAlign = TextAlign.Center,
        modifier = Modifier.padding(top = 8.dp),
    )
    Text(
        text = "Convierte tus EPUB y PDF en audiolibros fluidos con síntesis " +
            "neuronal 100 % en tu dispositivo, sin servidores ni suscripciones.",
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        textAlign = TextAlign.Center,
        modifier = Modifier.padding(top = 8.dp, bottom = 20.dp),
    )
    Promesa(
        icono = R.drawable.ic_bolt,
        titulo = "Síntesis local",
        texto = "Tu privacidad intacta: el texto nunca sale del teléfono ni gasta datos.",
    )
    Promesa(
        icono = R.drawable.ic_headphones,
        titulo = "Lectura sincronizada",
        texto = "Sigue la narración frase por frase con resaltado mientras suena.",
    )
    Promesa(
        icono = R.drawable.ic_schedule,
        titulo = "Procesamiento en segundo plano",
        texto = "Convierte capítulos enteros con la pantalla apagada, sin cortar la escucha.",
    )
    BotonPrimario(
        texto = "Continuar",
        onClick = onContinuar,
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 24.dp),
    )
}

@Composable
private fun PasoPermisos(
    permisoDenegado: Boolean,
    pedirPermiso: () -> Unit,
    onEmpezar: () -> Unit,
) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = androidx.compose.foundation.BorderStroke(
            TrazoTinta,
            MaterialTheme.coloresAurea.borde,
        ),
        modifier = Modifier.padding(top = 8.dp),
    ) {
        Icon(
            painter = painterResource(R.drawable.ic_notifications_active),
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onPrimaryContainer,
            modifier = Modifier
                .padding(18.dp)
                .size(28.dp),
        )
    }
    Text(
        text = "¿Permitir que Áurea te envíe notificaciones?",
        style = MaterialTheme.typography.headlineSmall,
        fontWeight = FontWeight.SemiBold,
        textAlign = TextAlign.Center,
        modifier = Modifier.padding(top = 16.dp),
    )
    Text(
        text = "Áurea usa este permiso para mostrar los controles multimedia en " +
            "la pantalla de bloqueo y avisarte cuando termine la síntesis de tus " +
            "capítulos en segundo plano.",
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        textAlign = TextAlign.Center,
        modifier = Modifier.padding(top = 8.dp, bottom = 16.dp),
    )
    VistaDeNotificacion()
    BotonTonal(
        texto = "Permitir notificaciones",
        onClick = pedirPermiso,
        icono = painterResource(R.drawable.ic_notifications_active),
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 20.dp),
    )
    if (permisoDenegado) {
        Text(
            text = "Sin permiso no verás los controles en la pantalla de bloqueo. " +
                "Podés habilitarlo más tarde desde Ajustes del sistema.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.error,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(top = 8.dp),
        )
    }
    TextButton(onClick = onEmpezar, modifier = Modifier.padding(top = 4.dp)) {
        Text(if (permisoDenegado) "Continuar sin permiso" else "Ahora no")
    }
    BotonPrimario(
        texto = "Empezar a escuchar",
        onClick = onEmpezar,
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 12.dp)
            .testTag(TAG_EMPEZAR),
        icono = painterResource(R.drawable.ic_play_arrow_fill1),
    )
}

/** Vista compacta de cómo se verá la notificación del motor. */
@Composable
private fun VistaDeNotificacion() {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLowest,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    painter = painterResource(R.drawable.ic_graphic_eq),
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(16.dp),
                )
                Text(
                    text = "Áurea · Segundo plano",
                    style = MaterialTheme.typography.labelSmall,
                    modifier = Modifier.padding(start = 6.dp),
                )
                Spacer(Modifier.weight(1f))
                Text(
                    text = "ahora",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.outline,
                )
            }
            Text(
                text = "Ficciones — Cap. 12",
                style = MaterialTheme.typography.titleSmall,
                modifier = Modifier.padding(top = 8.dp),
            )
            Text(
                text = "Sintetizando voz neuronal (85 %)",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun Promesa(icono: Int, titulo: String, texto: String) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = Modifier
            .fillMaxWidth()
            .padding(bottom = 8.dp),
    ) {
        Row(
            modifier = Modifier.padding(12.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Surface(shape = RoundedCornerShape(8.dp), color = MaterialTheme.colorScheme.surfaceContainerHigh) {
                Icon(
                    painter = painterResource(icono),
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier
                        .padding(8.dp)
                        .size(20.dp),
                )
            }
            Column {
                Text(text = titulo, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                Text(
                    text = texto,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun IndicadorDePaso(paso: Int, modifier: Modifier = Modifier) {
    Row(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        repeat(2) { indice ->
            Box(
                modifier = Modifier
                    .size(if (indice == paso) 20.dp else 8.dp, 8.dp)
                    .background(
                        color = if (indice == paso) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.surfaceContainerHighest
                        },
                        shape = CircleShape,
                    ),
            )
        }
    }
}
