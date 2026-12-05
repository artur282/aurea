package com.artur282.aurea.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.ReadOnlyComposable
import com.artur282.aurea.data.settings.ThemeMode

/**
 * Tema de la app: dirección "Papel" (docs/prototipos-rediseno/). El modo claro
 * es papel cálido; el oscuro es papel nocturno. El color dinámico de Android
 * queda fuera a propósito: la identidad es la tinta y el verde bosque.
 */
@Composable
fun AureaTheme(
    themeMode: ThemeMode = ThemeMode.POR_DEFECTO,
    content: @Composable () -> Unit,
) {
    val oscuro = shouldUseDarkTheme(themeMode, isSystemInDarkTheme())
    CompositionLocalProvider(
        LocalColoresAurea provides if (oscuro) ColoresOscuros else ColoresClaros,
    ) {
        MaterialTheme(
            colorScheme = if (oscuro) EsquemaOscuro else EsquemaClaro,
            typography = TipografiaAurea,
            shapes = FormasAurea,
            content = content,
        )
    }
}

/** Tokens que M3 no cubre (éxito/info, borde y sombra de Papel). */
val MaterialTheme.coloresAurea: ColoresAurea
    @Composable
    @ReadOnlyComposable
    get() = LocalColoresAurea.current

internal fun shouldUseDarkTheme(themeMode: ThemeMode, sistemaOscuro: Boolean): Boolean =
    when (themeMode) {
        ThemeMode.OSCURO -> true
        ThemeMode.CLARO -> false
        ThemeMode.SISTEMA -> sistemaOscuro
    }
