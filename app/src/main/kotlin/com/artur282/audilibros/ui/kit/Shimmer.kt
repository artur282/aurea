package com.artur282.audilibros.ui.kit

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.dp

/**
 * Brillo de carga (shimmer) sin dependencias: un degradado que barre la
 * superficie mientras llegan portadas o metadatos. Sustituye al difunto
 * Accompanist Placeholder.
 */
@Composable
fun Modifier.shimmer(
    shape: Shape = RoundedCornerShape(8.dp),
): Modifier {
    val transition = rememberInfiniteTransition(label = "shimmer")
    val avance by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1200, easing = LinearEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "shimmer-avance",
    )
    val base = MaterialTheme.colorScheme.surfaceContainerHigh
    val brillo = MaterialTheme.colorScheme.surfaceContainerHighest
    return background(
        brush = Brush.linearGradient(
            colors = listOf(base, brillo, base),
            start = Offset(x = avance * 900f - 450f, y = 0f),
            end = Offset(x = avance * 900f + 150f, y = 0f),
        ),
        shape = shape,
    )
}

/** Bloque rectangular con shimmer, para esqueletos de carga. */
@Composable
fun BloqueShimmer(
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(8.dp),
) {
    Box(modifier.shimmer(shape))
}
