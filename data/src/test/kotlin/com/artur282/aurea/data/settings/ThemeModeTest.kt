package com.artur282.aurea.data.settings

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * Mapeo puro texto guardado → [ThemeMode]: la UI nunca debe caer en un tema
 * roto porque el fichero de preferencias traiga un valor viejo o corrupto.
 */
class ThemeModeTest {

    @Test
    fun sinValorGuardadoElTemaPorDefectoEsPapel() {
        assertEquals(ThemeMode.CLARO, ThemeMode.fromStored(null))
        assertEquals(ThemeMode.CLARO, ThemeMode.POR_DEFECTO)
    }

    @Test
    fun reconoceLosTresModosGuardados() {
        ThemeMode.entries.forEach { modo ->
            assertEquals(modo, ThemeMode.fromStored(modo.name))
        }
    }

    @Test
    fun unValorDesconocidoCaeAlTemaPorDefecto() {
        assertEquals(ThemeMode.CLARO, ThemeMode.fromStored("MORADO"))
        assertEquals(ThemeMode.CLARO, ThemeMode.fromStored(""))
    }
}
