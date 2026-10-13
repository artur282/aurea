package com.artur282.audilibros.voz.catalogo

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * Parseo puro de los metadatos que no publica el release: país e idioma salen
 * del id oficial del asset y el género, cuando el nombre lo establece.
 */
class MetadatosDeVozTest {

    @Test
    fun `el pais sale del locale del id`() {
        assertEquals("es-AR", MetadatosDeVoz.paisDeId("es_AR-daniela-high"))
        assertEquals("es-ES", MetadatosDeVoz.paisDeId("es_ES-mls_9972-low"))
        assertEquals("es-MX", MetadatosDeVoz.paisDeId("es_MX-ald-medium-int8"))
        assertEquals("es-ES", MetadatosDeVoz.paisDeId("es_ES-davefx-medium-fp16"))
    }

    @Test
    fun `un id sin locale se queda sin pais y con idioma generico`() {
        assertNull(MetadatosDeVoz.paisDeId("es-glados-medium"))
        assertNull(MetadatosDeVoz.paisDeId("en_US-amy-medium"))
        assertEquals("es", MetadatosDeVoz.idiomaDeId("es-glados-medium"))
        assertEquals("es-AR", MetadatosDeVoz.idiomaDeId("es_AR-daniela-high"))
    }

    @Test
    fun `el genero solo se etiqueta cuando el nombre lo establece`() {
        assertEquals(GeneroDeVoz.MUJER, MetadatosDeVoz.generoDeId("es_AR-daniela-high"))
        assertEquals(GeneroDeVoz.HOMBRE, MetadatosDeVoz.generoDeId("es_ES-davefx-medium"))
        assertEquals(GeneroDeVoz.HOMBRE, MetadatosDeVoz.generoDeId("es_ES-carlfm-x_low"))
    }

    @Test
    fun `los nombres sin dato no se inventan`() {
        listOf(
            "es_ES-sharvard-medium",
            "es_MX-claude-high",
            "es_MX-ald-medium",
            "es_ES-miro-high",
            "es-glados-medium",
            "es_ES-mls_9972-low",
        ).forEach { id ->
            assertEquals(id, GeneroDeVoz.SIN_DATO, MetadatosDeVoz.generoDeId(id))
        }
    }

    @Test
    fun `las variantes heredan pais y genero del modelo base`() {
        listOf("es_AR-daniela-high-fp16", "es_AR-daniela-high-int8").forEach { id ->
            assertEquals(id, "es-AR", MetadatosDeVoz.paisDeId(id))
            assertEquals(id, GeneroDeVoz.MUJER, MetadatosDeVoz.generoDeId(id))
        }
    }

    @Test
    fun `las etiquetas del genero son las de la UI`() {
        assertEquals("Hombre", GeneroDeVoz.HOMBRE.etiqueta)
        assertEquals("Mujer", GeneroDeVoz.MUJER.etiqueta)
        assertEquals("Sin dato", GeneroDeVoz.SIN_DATO.etiqueta)
    }
}
