package com.artur282.audilibros.ui.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

/**
 * Tokens de color de `docs/diseno-ui.md` §2. El oscuro copia el DESIGN.md de
 * las láminas; el claro deriva de la misma paleta ámbar (no hay láminas claras:
 * la marca manda) para la opción «Claro» de Ajustes.
 */
internal val EsquemaOscuro: ColorScheme = darkColorScheme(
    primary = Color(0xFFF5BE58),
    onPrimary = Color(0xFF432C00),
    primaryContainer = Color(0xFF594100),
    onPrimaryContainer = Color(0xFFFFDEA6),
    inversePrimary = Color(0xFF7A5900),
    secondary = Color(0xFFD8C6A5),
    onSecondary = Color(0xFF3B2E15),
    secondaryContainer = Color(0xFF53462B),
    onSecondaryContainer = Color(0xFFF5DFBD),
    tertiary = Color(0xFFE0C38B),
    onTertiary = Color(0xFF402D04),
    tertiaryContainer = Color(0xFF5A4317),
    onTertiaryContainer = Color(0xFFFCE1AC),
    background = Color(0xFF12100D),
    onBackground = Color(0xFFE9E2D8),
    surface = Color(0xFF1C1813),
    onSurface = Color(0xFFE9E2D8),
    surfaceVariant = Color(0xFF4E443B),
    onSurfaceVariant = Color(0xFFCFC3B5),
    surfaceTint = Color(0xFFF5BE58),
    inverseSurface = Color(0xFFE9E2D8),
    inverseOnSurface = Color(0xFF201B14),
    error = Color(0xFFFFB4AB),
    onError = Color(0xFF690005),
    errorContainer = Color(0xFF93000A),
    onErrorContainer = Color(0xFFFFDAD6),
    outline = Color(0xFF9C8E80),
    outlineVariant = Color(0xFF4E443B),
    scrim = Color(0xA612100D),
    surfaceBright = Color(0xFF3D342B),
    surfaceDim = Color(0xFF12100D),
    surfaceContainerLowest = Color(0xFF0D0B09),
    surfaceContainerLow = Color(0xFF211C16),
    surfaceContainer = Color(0xFF26211A),
    surfaceContainerHigh = Color(0xFF312A22),
    surfaceContainerHighest = Color(0xFF3D342B),
)

internal val EsquemaClaro: ColorScheme = lightColorScheme(
    primary = Color(0xFF7A5900),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFFFDEA6),
    onPrimaryContainer = Color(0xFF261A00),
    inversePrimary = Color(0xFFF5BE58),
    secondary = Color(0xFF6E5C3C),
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFF8DFB9),
    onSecondaryContainer = Color(0xFF261A00),
    tertiary = Color(0xFF755B2A),
    onTertiary = Color(0xFFFFFFFF),
    tertiaryContainer = Color(0xFFFFE0A6),
    onTertiaryContainer = Color(0xFF271900),
    background = Color(0xFFFFF8F1),
    onBackground = Color(0xFF201B14),
    surface = Color(0xFFFFF8F1),
    onSurface = Color(0xFF201B14),
    surfaceVariant = Color(0xFFEFE0CD),
    onSurfaceVariant = Color(0xFF50453A),
    surfaceTint = Color(0xFF7A5900),
    inverseSurface = Color(0xFF35302A),
    inverseOnSurface = Color(0xFFFAF0E6),
    error = Color(0xFFBA1A1A),
    onError = Color(0xFFFFFFFF),
    errorContainer = Color(0xFFFFDAD6),
    onErrorContainer = Color(0xFF410002),
    outline = Color(0xFF837568),
    outlineVariant = Color(0xFFD5C4B3),
    scrim = Color(0xA612100D),
    surfaceBright = Color(0xFFFFF8F1),
    surfaceDim = Color(0xFFE2D8CB),
    surfaceContainerLowest = Color(0xFFFFFFFF),
    surfaceContainerLow = Color(0xFFFBF2E6),
    surfaceContainer = Color(0xFFF5EDE0),
    surfaceContainerHigh = Color(0xFFEFE6D8),
    surfaceContainerHighest = Color(0xFFE9E0D2),
)

/**
 * Tokens semánticos que M3 no modela: estado de conversión/listo (éxito) e
 * información. Viven en paralelo al [ColorScheme] porque T4 los necesita para
 * los badges y cambian con el tema.
 */
@Immutable
data class ColoresAudilibros(
    val exito: Color,
    val info: Color,
)

internal val ColoresOscuros = ColoresAudilibros(
    exito = Color(0xFF85D78C),
    info = Color(0xFF6DBBFF),
)

internal val ColoresClaros = ColoresAudilibros(
    exito = Color(0xFF1B6B32),
    info = Color(0xFF0B5FA5),
)

internal val LocalColoresAudilibros = staticCompositionLocalOf { ColoresOscuros }
