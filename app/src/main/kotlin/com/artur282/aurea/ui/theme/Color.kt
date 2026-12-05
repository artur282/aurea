package com.artur282.aurea.ui.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

/**
 * Dirección "Papel" (docs/prototipos-rediseno/prototipo-b-papel.html):
 * papel cálido, tinta, verde bosque y terracota. El modo claro es el defecto;
 * el oscuro es "papel nocturno" con los mismos acentos.
 */
internal val EsquemaClaro: ColorScheme = lightColorScheme(
    primary = Color(0xFF26453A),
    onPrimary = Color(0xFFF4EDDD),
    primaryContainer = Color(0xFFD7E3D6),
    onPrimaryContainer = Color(0xFF10251C),
    inversePrimary = Color(0xFF9CBF9E),
    secondary = Color(0xFFC0502E),
    onSecondary = Color(0xFFFFF3EC),
    secondaryContainer = Color(0xFFF3D9CF),
    onSecondaryContainer = Color(0xFF3A1106),
    tertiary = Color(0xFF8A6A00),
    onTertiary = Color(0xFFFFF8E1),
    tertiaryContainer = Color(0xFFF7E4B0),
    onTertiaryContainer = Color(0xFF2E2200),
    background = Color(0xFFEFE6D6),
    onBackground = Color(0xFF1B1712),
    surface = Color(0xFFEFE6D6),
    onSurface = Color(0xFF1B1712),
    surfaceVariant = Color(0xFFD8CEB6),
    onSurfaceVariant = Color(0xFF6F6352),
    surfaceTint = Color(0xFF26453A),
    inverseSurface = Color(0xFF1B1712),
    inverseOnSurface = Color(0xFFF4EDDD),
    error = Color(0xFFB3261E),
    onError = Color(0xFFFFFFFF),
    errorContainer = Color(0xFFF9DEDC),
    onErrorContainer = Color(0xFF410E0B),
    outline = Color(0xFF8A7D68),
    outlineVariant = Color(0xFFC9BEA8),
    scrim = Color(0xFF1B1712),
    surfaceBright = Color(0xFFFBF6EA),
    surfaceDim = Color(0xFFE3D8C4),
    surfaceContainerLowest = Color(0xFFFBF6EA),
    surfaceContainerLow = Color(0xFFF6EEDF),
    surfaceContainer = Color(0xFFFBF6EA),
    surfaceContainerHigh = Color(0xFFF0E6D4),
    surfaceContainerHighest = Color(0xFFE6DAC4),
)

internal val EsquemaOscuro: ColorScheme = darkColorScheme(
    primary = Color(0xFFB7D3AE),
    onPrimary = Color(0xFF10251C),
    primaryContainer = Color(0xFF2E4A3B),
    onPrimaryContainer = Color(0xFFD7E3D6),
    inversePrimary = Color(0xFF26453A),
    secondary = Color(0xFFE8A08A),
    onSecondary = Color(0xFF3A1106),
    secondaryContainer = Color(0xFF5A2A1E),
    onSecondaryContainer = Color(0xFFF3D9CF),
    tertiary = Color(0xFFE8C170),
    onTertiary = Color(0xFF2E2200),
    tertiaryContainer = Color(0xFF5A4410),
    onTertiaryContainer = Color(0xFFF7E4B0),
    background = Color(0xFF17130F),
    onBackground = Color(0xFFF1E7D8),
    surface = Color(0xFF17130F),
    onSurface = Color(0xFFF1E7D8),
    surfaceVariant = Color(0xFF3D3327),
    onSurfaceVariant = Color(0xFFC4B6A1),
    surfaceTint = Color(0xFFB7D3AE),
    inverseSurface = Color(0xFFF1E7D8),
    inverseOnSurface = Color(0xFF17130F),
    error = Color(0xFFFFB4AB),
    onError = Color(0xFF690005),
    errorContainer = Color(0xFF93000A),
    onErrorContainer = Color(0xFFFFDAD6),
    outline = Color(0xFF8A7D68),
    outlineVariant = Color(0xFF3D3327),
    scrim = Color(0xFF17130F),
    surfaceBright = Color(0xFF3B3227),
    surfaceDim = Color(0xFF17130F),
    surfaceContainerLowest = Color(0xFF100D0A),
    surfaceContainerLow = Color(0xFF1D1812),
    surfaceContainer = Color(0xFF211B15),
    surfaceContainerHigh = Color(0xFF2B241C),
    surfaceContainerHighest = Color(0xFF372E24),
)

/**
 * Tokens que M3 no modela: estado de conversión/listo (éxito) e información,
 * más el borde y la sombra dura de la dirección Papel.
 */
@Immutable
data class ColoresAurea(
    val exito: Color,
    val info: Color,
    val borde: Color,
    val sombra: Color,
)

internal val ColoresClaros = ColoresAurea(
    exito = Color(0xFF2E6B3E),
    info = Color(0xFF1C5C8A),
    borde = Color(0xFF1B1712),
    sombra = Color(0xFF1B1712),
)

internal val ColoresOscuros = ColoresAurea(
    exito = Color(0xFFA9D6A6),
    info = Color(0xFF8CC4F0),
    borde = Color(0xFF6B5D4A),
    sombra = Color(0xFF000000),
)

internal val LocalColoresAurea = staticCompositionLocalOf { ColoresClaros }
