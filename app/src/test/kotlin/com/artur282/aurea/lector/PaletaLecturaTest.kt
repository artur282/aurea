package com.artur282.aurea.lector

import androidx.compose.ui.graphics.Color
import com.artur282.aurea.data.settings.PaletaLectura
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * Contrato de la paleta de lectura: cada opción mapea su fondo y su tinta, y
 * la etiqueta de la hoja es la que ve el usuario. OLED exige negro puro de
 * fondo; alto contraste, blanco y negro sin matices.
 */
class PaletaLecturaTest {

    @Test
    fun `cada paleta mapea su fondo y su tinta`() {
        val papel = coloresDeLectura(PaletaLectura.PAPEL)
        assertEquals(Color(0xFFEFE6D6), papel.fondo)
        assertEquals(Color(0xFF1B1712), papel.texto)

        val oled = coloresDeLectura(PaletaLectura.OLED)
        assertEquals(Color(0xFF000000), oled.fondo)
        assertEquals(Color(0xFFE8E4DC), oled.texto)

        val sepia = coloresDeLectura(PaletaLectura.SEPIA)
        assertEquals(Color(0xFFF4ECD8), sepia.fondo)
        assertEquals(Color(0xFF5B4636), sepia.texto)

        val altoContraste = coloresDeLectura(PaletaLectura.ALTO_CONTRASTE)
        assertEquals(Color(0xFFFFFFFF), altoContraste.fondo)
        assertEquals(Color(0xFF000000), altoContraste.texto)
    }

    @Test
    fun `la hoja nombra cada paleta en castellano`() {
        assertEquals("Papel", etiquetaPaleta(PaletaLectura.PAPEL))
        assertEquals("OLED puro", etiquetaPaleta(PaletaLectura.OLED))
        assertEquals("Sepia", etiquetaPaleta(PaletaLectura.SEPIA))
        assertEquals("Alto contraste", etiquetaPaleta(PaletaLectura.ALTO_CONTRASTE))
    }

    @Test
    fun `una paleta guardada desconocida cae a papel`() {
        assertEquals(PaletaLectura.PAPEL, PaletaLectura.desdeGuardado(null))
        assertEquals(PaletaLectura.PAPEL, PaletaLectura.desdeGuardado("NEON"))
        assertEquals(PaletaLectura.SEPIA, PaletaLectura.desdeGuardado("SEPIA"))
    }
}
