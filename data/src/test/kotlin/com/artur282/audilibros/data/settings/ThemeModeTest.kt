package com.artur282.audilibros.data.settings

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * Mapeo puro texto guardado → [ThemeMode]: la UI nunca debe caer en un tema
 * roto porque el fichero de preferencias traiga un valor viejo o corrupto.
 */
class ThemeModeTest {

    @Test
    fun sinValorGuardadoElTemaPorDefectoEsOscuro() {
        assertEquals(ThemeMode.OSCURO, ThemeMode.fromStored(null))
        assertEquals(ThemeMode.OSCURO, ThemeMode.POR_DEFECTO)
    }

    @Test
    fun reconoceLosTresModosGuardados() {
        ThemeMode.entries.forEach { modo ->
            assertEquals(modo, ThemeMode.fromStored(modo.name))
        }
    }

    @Test
    fun unValorDesconocidoCaeAlTemaPorDefecto() {
        assertEquals(ThemeMode.OSCURO, ThemeMode.fromStored("MORADO"))
        assertEquals(ThemeMode.OSCURO, ThemeMode.fromStored(""))
    }
}
