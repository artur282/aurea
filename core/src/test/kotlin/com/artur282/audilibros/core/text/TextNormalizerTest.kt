package com.artur282.audilibros.core.text

import kotlin.test.Test
import kotlin.test.assertEquals

/**
 * Tests del normalizador de texto. Cada regla del plan de fase 1 tiene aquí su
 * caso; el módulo es Kotlin/JVM puro, así que corren en el PC.
 */
class TextNormalizerTest {

    @Test
    fun `colapsa espacios y recorta los extremos`() {
        assertEquals("Hola mundo", TextNormalizer.normalize("  Hola \t mundo \n"))
    }

    @Test
    fun `convierte espacios duros y elimina guiones blandos`() {
        assertEquals("Hola mundo", TextNormalizer.normalize("Hola\u00A0mun\u00ADdo"))
    }

    @Test
    fun `une palabras partidas por un guion de fin de linea`() {
        assertEquals("El camino comenzó ayer", TextNormalizer.normalize("El camino comen-\nzó ayer"))
    }

    @Test
    fun `une tambien si hay espacios alrededor del salto`() {
        assertEquals("El camino comenzó ayer", TextNormalizer.normalize("El camino comen- \n  zó ayer"))
    }

    @Test
    fun `convierte cardinales basicos`() {
        assertEquals("cero", TextNormalizer.normalize("0"))
        assertEquals("uno", TextNormalizer.normalize("1"))
        assertEquals("quince", TextNormalizer.normalize("15"))
        assertEquals("veintiuno", TextNormalizer.normalize("21"))
        assertEquals("treinta y uno", TextNormalizer.normalize("31"))
        assertEquals("cien", TextNormalizer.normalize("100"))
        assertEquals("ciento uno", TextNormalizer.normalize("101"))
        assertEquals("quinientos", TextNormalizer.normalize("500"))
    }

    @Test
    fun `convierte millares con punto y apocope`() {
        assertEquals("mil", TextNormalizer.normalize("1.000"))
        assertEquals("veintiún mil", TextNormalizer.normalize("21.000"))
    }

    @Test
    fun `convierte millares separados por espacios`() {
        assertEquals("cuarenta mil", TextNormalizer.normalize("40 000"))
        assertEquals("un millón ciento cincuenta mil", TextNormalizer.normalize("1 150 000"))
    }

    @Test
    fun `usa un millon en singular`() {
        assertEquals("un millón", TextNormalizer.normalize("1.000.000"))
    }

    @Test
    fun `lee decimales con coma`() {
        assertEquals("tres coma cinco", TextNormalizer.normalize("3,5"))
        assertEquals("cero coma cero cinco", TextNormalizer.normalize("0,05"))
    }

    @Test
    fun `lee decimales con punto como coma decimal`() {
        assertEquals("tres coma cinco", TextNormalizer.normalize("3.5"))
        assertEquals("doce coma tres cuatro", TextNormalizer.normalize("12.34"))
    }

    @Test
    fun `mantiene millares con punto y decimal con coma`() {
        assertEquals("mil", TextNormalizer.normalize("1.000"))
        assertEquals(
            "un millón doscientos treinta y cuatro mil quinientos sesenta y siete",
            TextNormalizer.normalize("1.234.567"),
        )
        assertEquals("mil coma cinco cero", TextNormalizer.normalize("1.000,50"))
    }

    @Test
    fun `convierte fechas con barra`() {
        assertEquals(
            "once de septiembre de dos mil veintiséis",
            TextNormalizer.normalize("11/09/2026"),
        )
    }

    @Test
    fun `convierte fechas con guion`() {
        assertEquals(
            "once de septiembre de dos mil veintiséis",
            TextNormalizer.normalize("11-09-2026"),
        )
    }

    @Test
    fun `convierte porcentajes con y sin espacio`() {
        assertEquals("veinticinco por ciento", TextNormalizer.normalize("25%"))
        assertEquals("veinticinco por ciento", TextNormalizer.normalize("25 %"))
    }

    @Test
    fun `convierte simbolos de moneda y ampersand`() {
        assertEquals("veinticinco euros y diez dólares", TextNormalizer.normalize("25 € y 10 $"))
        assertEquals("Tom y Jerry", TextNormalizer.normalize("Tom & Jerry"))
    }

    @Test
    fun `separa simbolos de moneda pegados al numero`() {
        assertEquals("veinticinco dólares", TextNormalizer.normalize("$25"))
        assertEquals("veinticinco euros", TextNormalizer.normalize("€25"))
        assertEquals("veinticinco euros", TextNormalizer.normalize("25€"))
        assertEquals("veinticinco euros", TextNormalizer.normalize("25 €"))
    }

    @Test
    fun `ampersand pegado separa palabras`() {
        assertEquals("Tom y Jerry", TextNormalizer.normalize("Tom&Jerry"))
        assertEquals("A y B", TextNormalizer.normalize("A & B"))
    }

    @Test
    fun `no trata como porcentaje si le sigue una letra`() {
        assertEquals("veinticinco%abc", TextNormalizer.normalize("25%abc"))
    }

    @Test
    fun `apocope no se aplica ante sustantivo (limitacion conocida)`() {
        assertEquals("veintiuno años", TextNormalizer.normalize("21 años"))
    }

    @Test
    fun `expande abreviaturas de tratamiento`() {
        assertEquals("El señor García llegó", TextNormalizer.normalize("El Sr. García llegó"))
        assertEquals(
            "La señora Pérez, la señorita Ruiz, el doctor House y la doctora Grey",
            TextNormalizer.normalize("La Sra. Pérez, la Srta. Ruiz, el Dr. House y la Dra. Grey"),
        )
        assertEquals("El profesor Snape", TextNormalizer.normalize("El Prof. Snape"))
    }

    @Test
    fun `expande abreviaturas de referencia`() {
        assertEquals("Estados Unidos", TextNormalizer.normalize("EE. UU."))
        assertEquals("etcétera", TextNormalizer.normalize("etc."))
        assertEquals("por ejemplo", TextNormalizer.normalize("p. ej."))
        assertEquals("página tres", TextNormalizer.normalize("pág. 3"))
        assertEquals("número cuatro", TextNormalizer.normalize("núm. 4"))
        assertEquals("capítulo dos", TextNormalizer.normalize("cap. 2"))
        assertEquals("artículo cinco", TextNormalizer.normalize("art. 5"))
        assertEquals("aproximadamente diez", TextNormalizer.normalize("aprox. 10"))
        assertEquals("usted y usted", TextNormalizer.normalize("Ud. y Vd."))
    }

    @Test
    fun `aplica el diccionario al final`() {
        val dictionary = PronunciationDictionary(listOf(Regex("Fulgrim") to "Fúlgrim"))
        assertEquals("Fúlgrim", TextNormalizer.normalize("Fulgrim", dictionary))
    }

    @Test
    fun `sin diccionario no cambia la pronunciacion`() {
        assertEquals("Fulgrim", TextNormalizer.normalize("Fulgrim"))
    }

    @Test
    fun `el diccionario ve el texto ya normalizado`() {
        val dictionary = PronunciationDictionary(listOf(Regex("veinticinco") to "binticinco"))
        assertEquals("binticinco por ciento", TextNormalizer.normalize("25 %", dictionary))
    }

    @Test
    fun `no toca numeros pegados a letras ni ordinales`() {
        assertEquals("PG345", TextNormalizer.normalize("PG345"))
        assertEquals("la 670ª Flota", TextNormalizer.normalize("la 670ª Flota"))
    }

    @Test
    fun `no fusiona dos numeros seguidos separados por espacios`() {
        assertEquals(
            "mil novecientos cuarenta y cinco cien soldados",
            TextNormalizer.normalize("1945 100 soldados"),
        )
    }
}
