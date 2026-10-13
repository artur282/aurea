package com.artur282.audilibros.core.pdf

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue

/**
 * Tests del armado de libros PDF: cabeceras y pies repetidos, palabras
 * partidas por guion, párrafos y capítulos desde el outline.
 *
 * La implementación real del proveedor (pdfbox-android) vivirá en `:app`;
 * aquí se usa el contrato [PdfTextProvider] con documentos escritos a mano.
 */
class PdfBookBuilderTest {

    @Test
    fun `el indice de pagina y el pageIndex del outline comparten numeracion`() {
        val baseCero = documento(
            paginas = listOf(pagina(0, ROMA, COMERCIO), pagina(1, LEGIONES, MERCADERES)),
            outline = listOf(PdfOutlineEntry("Segundo capítulo", 1, 0)),
        )
        val baseUno = documento(
            paginas = listOf(pagina(1, ROMA, COMERCIO), pagina(2, LEGIONES, MERCADERES)),
            outline = listOf(PdfOutlineEntry("Segundo capítulo", 2, 0)),
        )

        val libroCero = libroDe(baseCero)
        val libroUno = libroDe(baseUno)

        assertEquals(libroCero, libroUno)
        assertEquals(listOf(null, "Segundo capítulo"), libroCero.chapters.map { it.title })
    }

    @Test
    fun `el contrato PdfTextProvider admite una lambda`() {
        val extraido = PdfTextDocument(pages = emptyList(), outline = emptyList())
        val proveedor = PdfTextProvider { extraido }

        assertEquals(extraido, proveedor.extract(byteArrayOf(0x25, 0x50)))
    }

    @Test
    fun `el libro extraido no inventa metadatos`() {
        val libro = libroDe(documento(paginas = listOf(pagina(0, ROMA, COMERCIO))))

        assertEquals("", libro.title)
        assertEquals(null, libro.author)
        assertEquals(null, libro.language)
    }

    @Test
    fun `elimina la cabecera repetida enmascarando los digitos`() {
        val paginas = listOf(
            pagina(0, "Historia de Roma — capítulo 1", ROMA, FIN_PRIMERA),
            pagina(1, "Historia de Roma — capítulo 2", COMERCIO, FIN_SEGUNDA),
            pagina(2, "Historia de Roma — capítulo 3", PRINCIPADO, FIN_TERCERA),
            pagina(3, "Historia de Roma — capítulo 4", DERECHO, FIN_CUARTA),
        )

        val parrafos = libroDe(documento(paginas = paginas)).chapters.single().paragraphs

        assertEquals(
            listOf(
                "$ROMA $FIN_PRIMERA",
                "$COMERCIO $FIN_SEGUNDA",
                "$PRINCIPADO $FIN_TERCERA",
                "$DERECHO $FIN_CUARTA",
            ),
            parrafos,
        )
    }

    @Test
    fun `conserva una linea repetida por debajo del umbral`() {
        val paginas = listOf(
            pagina(0, ROMA, FIN_DEL_CAPITULO),
            pagina(1, COMERCIO, FIN_DEL_CAPITULO),
            pagina(2, LEGIONES),
            pagina(3, MERCADERES),
        )

        val parrafos = libroDe(documento(paginas = paginas)).chapters.single().paragraphs

        assertEquals(
            listOf("$ROMA $FIN_DEL_CAPITULO", "$COMERCIO $FIN_DEL_CAPITULO", "$LEGIONES $MERCADERES"),
            parrafos,
        )
    }

    @Test
    fun `une la palabra partida por guion si la siguiente linea empieza en minuscula`() {
        val paginas = listOf(
            pagina(
                0,
                "El caballo galo-",
                "paba por el prado mientras el jinete cantaba una canción antigua y hermosa.",
                "Después volvió a casa con una historia que nadie creyó jamás en la aldea.",
            ),
        )

        val parrafos = libroDe(documento(paginas = paginas)).chapters.single().paragraphs

        assertEquals(
            listOf(
                "El caballo galopaba por el prado mientras el jinete cantaba una canción " +
                    "antigua y hermosa. Después volvió a casa con una historia que nadie creyó " +
                    "jamás en la aldea.",
            ),
            parrafos,
        )
    }

    @Test
    fun `no quita el guion si la siguiente linea no empieza en minuscula`() {
        val paginas = listOf(
            pagina(
                0,
                "El tratado firmado por los Estados-",
                "Unidos se celebró en Washington.",
                "Todos volvieron a casa contentos después de la firma del acuerdo.",
            ),
        )

        val parrafos = libroDe(documento(paginas = paginas)).chapters.single().paragraphs

        assertEquals(
            listOf(
                "El tratado firmado por los Estados- Unidos se celebró en Washington. " +
                    "Todos volvieron a casa contentos después de la firma del acuerdo.",
            ),
            parrafos,
        )
    }

    @Test
    fun `corta el parrafo tras una linea corta`() {
        val paginas = listOf(
            pagina(
                0,
                "Los viajeros atravesaron el desierto con pocas provisiones y mucha sed.",
                "Al llegar a la ciudad encontraron agua fresca y un mercado lleno de gente.",
                "Así termina la travesía.",
                "Al día siguiente partieron de nuevo hacia las montañas del norte lejano.",
                "Nadie recordaba un invierno tan duro como el que les esperaba en el paso.",
            ),
        )

        val parrafos = libroDe(documento(paginas = paginas)).chapters.single().paragraphs

        assertEquals(
            listOf(
                "Los viajeros atravesaron el desierto con pocas provisiones y mucha sed. " +
                    "Al llegar a la ciudad encontraron agua fresca y un mercado lleno de gente. " +
                    "Así termina la travesía.",
                "Al día siguiente partieron de nuevo hacia las montañas del norte lejano. " +
                    "Nadie recordaba un invierno tan duro como el que les esperaba en el paso.",
            ),
            parrafos,
        )
    }

    @Test
    fun `nunca corta el parrafo por salto de pagina`() {
        val paginas = listOf(
            pagina(0, ROMA, COMERCIO),
            pagina(1, LEGIONES),
        )

        assertEquals(
            listOf("$ROMA $COMERCIO $LEGIONES"),
            libroDe(documento(paginas = paginas)).chapters.single().paragraphs,
        )
    }

    @Test
    fun `ordena el outline por pagina y abre un capitulo por entrada`() {
        val paginas = listOf(
            pagina(0, PROLOGO),
            pagina(1, PRIMER_CAPITULO),
            pagina(2, TRAVESIA),
            pagina(3, SEGUNDO_CAPITULO),
            pagina(4, COSTUMBRES),
        )
        val outline = listOf(
            PdfOutlineEntry("Segundo capítulo", 3, 0),
            PdfOutlineEntry("Primero", 1, 1),
            PdfOutlineEntry("Duplicada", 1, 1),
        )

        val libro = libroDe(documento(paginas = paginas, outline = outline))

        assertEquals(listOf(null, "Primero", "Segundo capítulo"), libro.chapters.map { it.title })
        assertEquals(listOf(0, 1, 2), libro.chapters.map { it.index })
        assertEquals(
            listOf(
                listOf(PROLOGO),
                listOf("$PRIMER_CAPITULO $TRAVESIA"),
                listOf("$SEGUNDO_CAPITULO $COSTUMBRES"),
            ),
            libro.chapters.map { it.paragraphs },
        )
    }

    @Test
    fun `sin outline todo el documento es un unico capitulo con titulo nulo`() {
        val libro = libroDe(documento(paginas = listOf(pagina(0, PROLOGO), pagina(1, PRIMER_CAPITULO))))

        assertEquals(1, libro.chapters.size)
        assertEquals(null, libro.chapters.single().title)
        assertEquals(listOf("$PROLOGO $PRIMER_CAPITULO"), libro.chapters.single().paragraphs)
    }

    @Test
    fun `sin alfanumericos en ninguna pagina produce NeedsOcr`() {
        val soloSimbolos = documento(
            paginas = listOf(pagina(0, "***", "---"), pagina(1, "···", "§§§")),
        )
        val sinPaginas = documento(paginas = emptyList())

        assertIs<PdfExtractionResult.NeedsOcr>(PdfBookBuilder.build(soloSimbolos))
        assertIs<PdfExtractionResult.NeedsOcr>(PdfBookBuilder.build(sinPaginas))
    }

    @Test
    fun `las paginas vacias no rompen la extraccion y quedan fuera`() {
        val paginas = listOf(
            pagina(0, PRINCIPADO, DERECHO),
            pagina(1),
            pagina(2, "   ", ""),
            pagina(3, MERCADERES),
        )

        val libro = libroDe(documento(paginas = paginas))

        assertEquals(1, libro.chapters.size)
        assertEquals(null, libro.chapters.single().title)
        assertEquals(listOf("$PRINCIPADO $DERECHO $MERCADERES"), libro.chapters.single().paragraphs)
        assertTrue(libro.chapters.single().paragraphs.none { it.isBlank() })
    }

    @Test
    fun `un documento con solo numeros de pagina se arma sin capitulos`() {
        val paginas = (0..3).map { pagina(it, "${it + 1}") }

        val libro = libroDe(documento(paginas = paginas))

        assertTrue(libro.chapters.isEmpty())
    }

    @Test
    fun `descarta los capitulos sin parrafos y reindexa los siguientes`() {
        val paginas = listOf(
            pagina(0, PROLOGO),
            pagina(1),
            pagina(2, PRIMER_CAPITULO),
        )
        val outline = listOf(
            PdfOutlineEntry("Primero", 0, 0),
            PdfOutlineEntry("Vacío", 1, 0),
            PdfOutlineEntry("Segundo", 2, 0),
        )

        val libro = libroDe(documento(paginas = paginas, outline = outline))

        assertEquals(listOf("Primero", "Segundo"), libro.chapters.map { it.title })
        assertEquals(listOf(0, 1), libro.chapters.map { it.index })
        assertEquals(
            listOf(listOf(PROLOGO), listOf(PRIMER_CAPITULO)),
            libro.chapters.map { it.paragraphs },
        )
    }

    @Test
    fun `una entrada de outline fuera de rango no crea capitulo`() {
        val paginas = listOf(pagina(0, ROMA), pagina(1, COMERCIO))
        val outline = listOf(PdfOutlineEntry("Fuera de rango", 99, 0))

        val libro = libroDe(documento(paginas = paginas, outline = outline))

        assertEquals(listOf(null), libro.chapters.map { it.title })
        assertEquals(listOf("$ROMA $COMERCIO"), libro.chapters.single().paragraphs)
    }

    @Test
    fun `elimina la linea repetida justo en el umbral del treinta por ciento`() {
        val paginas = paginasConMarca(total = 11, conMarca = 4)

        val parrafos = libroDe(documento(paginas = paginas)).chapters.single().paragraphs

        assertTrue(parrafos.none { FIN_DEL_CAPITULO in it })
    }

    @Test
    fun `conserva la linea repetida una pagina por debajo del umbral del treinta por ciento`() {
        val paginas = paginasConMarca(total = 11, conMarca = 3)

        val parrafos = libroDe(documento(paginas = paginas)).chapters.single().paragraphs

        assertTrue(parrafos.any { FIN_DEL_CAPITULO in it })
    }

    private fun paginasConMarca(total: Int, conMarca: Int): List<PdfPage> =
        (0 until total).map { indice ->
            val lineas = mutableListOf(contenidoUnico(indice))
            if (indice < conMarca) lineas += FIN_DEL_CAPITULO
            pagina(indice, *lineas.toTypedArray())
        }

    private fun contenidoUnico(indice: Int): String =
        "La palabra ${PALABRAS_DISTINTAS[indice]} distingue esta pagina del resto del manuscrito."

    private fun documento(
        paginas: List<PdfPage>,
        outline: List<PdfOutlineEntry> = emptyList(),
    ) = PdfTextDocument(pages = paginas, outline = outline)

    private fun pagina(index: Int, vararg lineas: String) = PdfPage(index = index, lines = lineas.toList())

    private fun libroDe(documento: PdfTextDocument) = assertIs<PdfExtractionResult.Extracted>(
        PdfBookBuilder.build(documento),
    ).book

    private companion object {
        const val ROMA = "Roma dominó el Mediterráneo durante siglos y transformó todas sus provincias."
        const val COMERCIO = "El comercio creció sin precedentes y las calzadas unieron el imperio entero."
        const val LEGIONES = "Las legiones cruzaron los ríos del norte con una disciplina admirable y temida."
        const val MERCADERES = "Los mercaderes trajeron especias, sedas y noticias de tierras lejanas."
        const val PRINCIPADO = "La república cayó tras las guerras civiles y Augusto instauró el principado."
        const val DERECHO = "El derecho romano se estudia todavía en las facultades de medio mundo."

        const val FIN_DEL_CAPITULO = "Fin del capítulo"
        const val FIN_PRIMERA = "Fin de la primera parte."
        const val FIN_SEGUNDA = "Fin de la segunda parte."
        const val FIN_TERCERA = "Fin de la tercera parte."
        const val FIN_CUARTA = "Fin de la cuarta parte."

        const val PROLOGO = "El prólogo presenta a los protagonistas de esta historia tan antigua."
        const val PRIMER_CAPITULO = "El primer capítulo narra el viaje por mar hacia tierras desconocidas."
        const val TRAVESIA = "La travesía continúa con una tormenta que pone a prueba a la tripulación."
        const val SEGUNDO_CAPITULO = "El segundo capítulo describe la llegada a un puerto lleno de mercaderes."
        const val COSTUMBRES = "Los personajes descubren costumbres extrañas y aprenden nuevas palabras."

        val PALABRAS_DISTINTAS = listOf(
            "alba", "brisa", "campo", "duna", "estrella", "faro",
            "granito", "huella", "isla", "jara", "loma",
        )
    }
}
