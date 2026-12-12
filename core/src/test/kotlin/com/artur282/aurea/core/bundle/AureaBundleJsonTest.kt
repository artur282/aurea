package com.artur282.aurea.core.bundle

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull

class AureaBundleJsonTest {

    @Test
    fun parsea_metadatos_y_capitulos() {
        val metadata = AureaBundleJson.metadata(
            """{"version":1,"title":"El libro","author":"Ana","language":"es","voice":"es_ES-x"}""",
        )
        assertEquals("El libro", metadata.title)
        assertEquals("Ana", metadata.author)
        assertEquals("es", metadata.language)
        assertEquals("es_ES-x", metadata.voice)

        val marks = AureaBundleJson.marks(
            """{"duration_ms":9000,"chapters":[
                {"index":0,"title":"Uno","start_ms":0,"end_ms":4000,"sentences":[]},
                {"index":1,"title":"Dos","start_ms":4000,"end_ms":9000,"sentences":[]}
            ]}""",
        )
        assertEquals(9000, marks.durationMs)
        assertEquals(2, marks.chapters.size)
        assertEquals("Dos", marks.chapters[1].title)
        assertEquals(5000, marks.chapters[1].durationMs)
    }

    @Test
    fun rechaza_metadatos_sin_titulo_y_spans_invalidos() {
        assertFailsWith<IllegalArgumentException> {
            AureaBundleJson.metadata("""{"author":"Ana"}""")
        }
        assertFailsWith<IllegalArgumentException> {
            AureaBundleJson.marks(
                """{"duration_ms":1,"chapters":[{"index":0,"start_ms":10,"end_ms":10}]}""",
            )
        }
    }

    @Test
    fun tolera_campos_opcionales_ausentes() {
        val metadata = AureaBundleJson.metadata("""{"title":"Solo título"}""")
        assertNull(metadata.author)
        assertNull(metadata.language)
        assertNull(metadata.voice)
    }
}
