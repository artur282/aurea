package com.artur282.audilibros.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.ReadOnlyComposable
import com.artur282.audilibros.data.settings.ThemeMode

/**
 * Tema de la app: M3 con la marca ámbar (`docs/diseno-ui.md` §2). El color
 * dinámico de Android queda fuera a propósito: la identidad es el ámbar.
 * [ThemeMode.SISTEMA] delega en el modo oscuro/claro del teléfono.
 */
@Composable
fun AudilibrosTheme(
    themeMode: ThemeMode = ThemeMode.POR_DEFECTO,
    content: @Composable () -> Unit,
) {
    val oscuro = shouldUseDarkTheme(themeMode, isSystemInDarkTheme())
    CompositionLocalProvider(
        LocalColoresAudilibros provides if (oscuro) ColoresOscuros else ColoresClaros,
    ) {
        MaterialTheme(
            colorScheme = if (oscuro) EsquemaOscuro else EsquemaClaro,
            typography = TipografiaAudilibros,
            content = content,
        )
    }
}

/** Tokens que M3 no cubre (éxito/info), resueltos por el tema activo. */
val MaterialTheme.coloresAudilibros: ColoresAudilibros
    @Composable
    @ReadOnlyComposable
    get() = LocalColoresAudilibros.current

internal fun shouldUseDarkTheme(themeMode: ThemeMode, sistemaOscuro: Boolean): Boolean =
    when (themeMode) {
        ThemeMode.OSCURO -> true
        ThemeMode.CLARO -> false
        ThemeMode.SISTEMA -> sistemaOscuro
    }
