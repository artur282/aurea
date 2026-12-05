package com.artur282.aurea.ui.kit

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.artur282.aurea.R
import com.artur282.aurea.ui.theme.EstiloSello
import com.artur282.aurea.ui.theme.coloresAurea
import com.artur282.aurea.ui.theme.sombraDura

/** Radio de las tarjetas y carátulas de la biblioteca. */
val RadioTarjeta = 12.dp

/** Radio de las hojas modales. */
val RadioHoja = 24.dp

/** Trazo de tinta de la dirección Papel. */
val TrazoTinta = 1.5.dp

/** Etiqueta seleccionable del filtro: píldora con borde, seleccionada en tinta. */
@Composable
fun ChipFiltro(
    texto: String,
    seleccionado: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icono: Painter? = null,
) {
    val borde = MaterialTheme.coloresAurea.borde
    Surface(
        onClick = onClick,
        modifier = modifier,
        shape = CircleShape,
        color = if (seleccionado) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.surfaceContainer,
        contentColor = if (seleccionado) MaterialTheme.colorScheme.surface else MaterialTheme.colorScheme.onSurface,
        border = BorderStroke(TrazoTinta, if (seleccionado) MaterialTheme.colorScheme.onSurface else borde.copy(alpha = 0.45f)),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 13.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            if (icono != null) {
                Icon(icono, contentDescription = null, modifier = Modifier.size(14.dp))
            }
            Text(
                text = texto,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
            )
        }
    }
}

/** Badge compacto tipo sello: mono, con borde y sin relleno. */
@Composable
fun BadgeEstado(
    texto: String,
    color: Color,
    modifier: Modifier = Modifier,
    conFondo: Boolean = true,
) {
    Surface(
        shape = RoundedCornerShape(3.dp),
        color = if (conFondo) MaterialTheme.colorScheme.surfaceContainer.copy(alpha = 0.92f) else Color.Transparent,
        border = BorderStroke(TrazoTinta, color),
        modifier = modifier,
    ) {
        Text(
            text = texto.uppercase(),
            style = EstiloSello,
            color = color,
            maxLines = 1,
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp),
        )
    }
}

/** Barra de progreso fina y recta de la dirección Papel. */
@Composable
fun BarraProgreso(
    progreso: Float,
    modifier: Modifier = Modifier,
    altura: Dp = 4.dp,
    color: Color = MaterialTheme.colorScheme.primary,
    pista: Color = MaterialTheme.colorScheme.surfaceVariant,
) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(altura)
            .background(pista, RoundedCornerShape(2.dp)),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth(progreso.coerceIn(0f, 1f))
                .height(altura)
                .background(color, RoundedCornerShape(2.dp)),
        )
    }
}

/** Botón principal: verde bosque, borde y sombra dura. */
@Composable
fun BotonPrimario(
    texto: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icono: Painter? = null,
    habilitado: Boolean = true,
) {
    val forma = RoundedCornerShape(8.dp)
    Button(
        onClick = onClick,
        enabled = habilitado,
        modifier = modifier
            .sombraDura(
                color = MaterialTheme.coloresAurea.sombra,
                desplazamiento = 3.dp,
                radio = 8.dp,
            )
            .border(TrazoTinta, MaterialTheme.coloresAurea.borde, forma),
        shape = forma,
        elevation = ButtonDefaults.buttonElevation(0.dp, 0.dp, 0.dp, 0.dp, 0.dp),
        contentPadding = PaddingValues(horizontal = 18.dp, vertical = 12.dp),
        colors = ButtonDefaults.buttonColors(
            containerColor = MaterialTheme.colorScheme.primary,
            contentColor = MaterialTheme.colorScheme.onPrimary,
            disabledContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
            disabledContentColor = MaterialTheme.colorScheme.outline,
        ),
    ) {
        if (icono != null) {
            Icon(icono, contentDescription = null, modifier = Modifier.size(17.dp))
            Spacer(Modifier.width(8.dp))
        }
        Text(texto, style = MaterialTheme.typography.labelLarge)
    }
}

/** Botón secundario tonal: tarjeta clara con borde y texto de tinta. */
@Composable
fun BotonTonal(
    texto: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icono: Painter? = null,
    habilitado: Boolean = true,
) {
    val forma = RoundedCornerShape(8.dp)
    Button(
        onClick = onClick,
        enabled = habilitado,
        modifier = modifier
            .sombraDura(
                color = MaterialTheme.coloresAurea.sombra,
                desplazamiento = 3.dp,
                radio = 8.dp,
            )
            .border(TrazoTinta, MaterialTheme.coloresAurea.borde, forma),
        shape = forma,
        elevation = ButtonDefaults.buttonElevation(0.dp, 0.dp, 0.dp, 0.dp, 0.dp),
        contentPadding = PaddingValues(horizontal = 18.dp, vertical = 12.dp),
        colors = ButtonDefaults.buttonColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainer,
            contentColor = MaterialTheme.colorScheme.onSurface,
            disabledContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
            disabledContentColor = MaterialTheme.colorScheme.outline,
        ),
    ) {
        if (icono != null) {
            Icon(icono, contentDescription = null, modifier = Modifier.size(17.dp))
            Spacer(Modifier.width(8.dp))
        }
        Text(texto, style = MaterialTheme.typography.labelLarge)
    }
}

/** Botón de contorno para acciones neutras. */
@Composable
fun BotonContorno(
    texto: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icono: Painter? = null,
    habilitado: Boolean = true,
) {
    OutlinedButton(
        onClick = onClick,
        enabled = habilitado,
        modifier = modifier,
        shape = RoundedCornerShape(8.dp),
        border = BorderStroke(TrazoTinta, MaterialTheme.coloresAurea.borde),
        contentPadding = PaddingValues(horizontal = 18.dp, vertical = 12.dp),
        colors = ButtonDefaults.outlinedButtonColors(
            contentColor = MaterialTheme.colorScheme.onSurface,
        ),
    ) {
        if (icono != null) {
            Icon(icono, contentDescription = null, modifier = Modifier.size(17.dp))
            Spacer(Modifier.width(8.dp))
        }
        Text(texto, style = MaterialTheme.typography.labelLarge)
    }
}

/** Título de sección mono con filete y contador opcional. */
@Composable
fun CabeceraSeccion(
    titulo: String,
    modifier: Modifier = Modifier,
    contador: Int? = null,
    trailing: (@Composable () -> Unit)? = null,
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Text(
            text = titulo.uppercase(),
            style = EstiloSello,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Box(
            modifier = Modifier
                .weight(1f)
                .height(1.dp)
                .background(MaterialTheme.coloresAurea.borde.copy(alpha = 0.22f)),
        )
        if (contador != null) {
            Text(
                text = contador.toString(),
                style = EstiloSello,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        trailing?.invoke()
    }
}

/** Estado vacío o sin resultados: icono enmarcado, título y explicación. */
@Composable
fun EstadoVacio(
    icono: Painter,
    titulo: String,
    texto: String,
    modifier: Modifier = Modifier,
    accion: (@Composable () -> Unit)? = null,
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(32.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Surface(
            shape = RoundedCornerShape(10.dp),
            color = MaterialTheme.colorScheme.surfaceContainer,
            border = BorderStroke(TrazoTinta, MaterialTheme.coloresAurea.borde),
        ) {
            Icon(
                painter = icono,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier
                    .padding(18.dp)
                    .size(32.dp),
            )
        }
        Text(
            text = titulo,
            style = MaterialTheme.typography.headlineSmall,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(top = 16.dp),
        )
        Text(
            text = texto,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(top = 8.dp),
        )
        if (accion != null) {
            Spacer(Modifier.height(20.dp))
            accion()
        }
    }
}

/** Hoja modal estándar: tarjeta clara con borde y esquinas de 24 dp. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HojaBase(
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    contenido: @Composable ColumnScope.() -> Unit,
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        modifier = modifier,
        shape = RoundedCornerShape(topStart = RadioHoja, topEnd = RadioHoja),
        containerColor = MaterialTheme.colorScheme.surfaceContainer,
        dragHandle = { AsaDeArrastre() },
        content = contenido,
    )
}

/** Asa de la hoja: rectángulo de tinta. */
@Composable
fun AsaDeArrastre(modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .padding(top = 12.dp, bottom = 8.dp)
            .size(width = 32.dp, height = 3.dp)
            .background(MaterialTheme.coloresAurea.borde.copy(alpha = 0.5f), RoundedCornerShape(2.dp)),
    )
}

/** Tarjeta base: superficie de tarjeta, borde de tinta y sombra dura. */
@Composable
fun TarjetaSeccion(
    modifier: Modifier = Modifier,
    contenido: @Composable ColumnScope.() -> Unit,
) {
    Box(modifier = modifier.fillMaxWidth()) {
        Surface(
            shape = RoundedCornerShape(RadioTarjeta),
            color = MaterialTheme.colorScheme.surfaceContainer,
            border = BorderStroke(TrazoTinta, MaterialTheme.coloresAurea.borde),
            modifier = Modifier
                .fillMaxWidth()
                .sombraDura(
                    color = MaterialTheme.coloresAurea.sombra,
                    desplazamiento = 3.dp,
                    radio = RadioTarjeta,
                ),
        ) {
            Column(modifier = Modifier.padding(16.dp), content = contenido)
        }
    }
}

/** Icono de acción de la fila de herramientas del detalle. */
@Composable
fun AccionIcono(
    icono: Painter,
    etiqueta: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    tint: Color = MaterialTheme.colorScheme.onSurface,
) {
    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Surface(
            onClick = onClick,
            shape = RoundedCornerShape(8.dp),
            color = MaterialTheme.colorScheme.surfaceContainer,
            border = BorderStroke(TrazoTinta, MaterialTheme.coloresAurea.borde),
            modifier = Modifier
                .size(48.dp)
                .sombraDura(
                    color = MaterialTheme.coloresAurea.sombra,
                    desplazamiento = 2.dp,
                    radio = 8.dp,
                ),
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    painter = icono,
                    contentDescription = etiqueta,
                    tint = tint,
                    modifier = Modifier.size(21.dp),
                )
            }
        }
        Text(
            text = etiqueta.uppercase(),
            style = EstiloSello.copy(fontSize = 8.sp),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

/** Sello inclinado para estados ("EN CURSO · 42%"). */
@Composable
fun Sello(
    texto: String,
    modifier: Modifier = Modifier,
    color: Color = MaterialTheme.colorScheme.secondary,
    rotacion: Float = -2f,
) {
    Surface(
        shape = RoundedCornerShape(3.dp),
        color = Color.Transparent,
        border = BorderStroke(TrazoTinta, color),
        modifier = modifier.rotate(rotacion),
    ) {
        Text(
            text = texto.uppercase(),
            style = EstiloSello,
            color = color,
            modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp),
        )
    }
}

/** Filete horizontal de tinta tenue. */
@Composable
fun FileteTinta(modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(TrazoTinta)
            .background(MaterialTheme.coloresAurea.borde.copy(alpha = 0.18f)),
    )
}
