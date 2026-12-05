package com.artur282.aurea.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Shapes
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** Esquinas de la dirección Papel: rectas y de radio chico, nunca píldora. */
val FormasAurea = Shapes(
    extraSmall = RoundedCornerShape(4.dp),
    small = RoundedCornerShape(6.dp),
    medium = RoundedCornerShape(10.dp),
    large = RoundedCornerShape(14.dp),
    extraLarge = RoundedCornerShape(20.dp),
)

/**
 * Sombra dura de riso: un rectángulo redondeado desplazado detrás del
 * contenido, sin blur. Se dibuja fuera de los bounds para que el offset se vea.
 */
fun Modifier.sombraDura(
    color: Color,
    desplazamiento: Dp = 3.dp,
    radio: Dp = 10.dp,
): Modifier = drawBehind {
    val d = desplazamiento.toPx()
    val r = radio.toPx()
    drawRoundRect(
        color = color,
        topLeft = Offset(d, d),
        size = Size(size.width, size.height),
        cornerRadius = CornerRadius(r, r),
    )
}
