package com.artur282.audilibros.ui.theme

import com.artur282.audilibros.data.settings.ThemeMode
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Mapeo puro preferencia → esquema oscuro/claro. La resolución real de
 * `isSystemInDarkTheme()` queda fuera: aquí solo se comprueba la regla.
 */
class TemaTest {

    @Test
    fun oscuroEsOscuroAunqueElTelefonoEsteEnClaro() {
        assertTrue(shouldUseDarkTheme(ThemeMode.OSCURO, sistemaOscuro = false))
        assertTrue(shouldUseDarkTheme(ThemeMode.OSCURO, sistemaOscuro = true))
    }

    @Test
    fun claroEsClaroAunqueElTelefonoEsteEnOscuro() {
        assertFalse(shouldUseDarkTheme(ThemeMode.CLARO, sistemaOscuro = true))
        assertFalse(shouldUseDarkTheme(ThemeMode.CLARO, sistemaOscuro = false))
    }

    @Test
    fun sistemaSigueAlTelefono() {
        assertTrue(shouldUseDarkTheme(ThemeMode.SISTEMA, sistemaOscuro = true))
        assertFalse(shouldUseDarkTheme(ThemeMode.SISTEMA, sistemaOscuro = false))
    }
}
