package com.artur282.audilibros.lector

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

/**
 * Contrato de [LectorTextCache] sobre directorios temporales: ida y vuelta
 * exacta (acentos, comillas, barras y saltos de línea), un capítulo sin
 * párrafos se distingue de un capítulo no cacheado, el `.part` a medias no se
 * lee y [LectorTextCache.invalidar] borra sólo el libro pedido.
 */
class LectorTextCacheTest {

    @get:Rule
    val temporal = TemporaryFolder()

    private val cache: LectorTextCache by lazy { LectorTextCache(temporal.root) }

    @Test
    fun `ida y vuelta conserva los parrafos y sus caracteres especiales`() {
        val parrafos = listOf(
            "Primer párrafo «con comillas» y acentos: ñ, ü, ¿qué?",
            "Segundo\ncon salto de línea",
            "",
            "Cuarto con barra invertida \\ y comilla \" suelta",
        )

        cache.escribir(BOOK_ID, index = 3, paragraphs = parrafos)

        assertEquals(parrafos, cache.leer(BOOK_ID, index = 3))
    }

    @Test
    fun `un capitulo sin parrafos se lee como lista vacia`() {
        cache.escribir(BOOK_ID, index = 0, paragraphs = emptyList())

        assertEquals(emptyList<String>(), cache.leer(BOOK_ID, index = 0))
    }

    @Test
    fun `lo que no se escribio no se lee`() {
        assertNull(cache.leer(BOOK_ID, index = 7))
    }

    @Test
    fun `cada libro y capitulo tiene su propio fichero`() {
        cache.escribir("libro-a", 0, listOf("de a cero"))
        cache.escribir("libro-b", 0, listOf("de b cero"))
        cache.escribir("libro-a", 1, listOf("de a uno"))

        assertEquals(listOf("de a cero"), cache.leer("libro-a", 0))
        assertEquals(listOf("de b cero"), cache.leer("libro-b", 0))
        assertEquals(listOf("de a uno"), cache.leer("libro-a", 1))
    }

    @Test
    fun `un part a medias no se lee`() {
        val parcial = File(temporal.root, "$BOOK_ID/0.json.part").apply {
            parentFile?.mkdirs()
            writeText("[\"a medias\"]")
        }

        assertNull(cache.leer(BOOK_ID, index = 0))
        assertFalse(parcial.length() == 0L)
    }

    @Test
    fun `escribir no deja el temporal tras publicar`() {
        cache.escribir(BOOK_ID, index = 0, paragraphs = listOf("listo"))

        assertFalse(File(temporal.root, "$BOOK_ID/0.json.part").exists())
    }

    @Test
    fun `un fichero corrupto no se lee`() {
        File(temporal.root, "$BOOK_ID/2.json").apply {
            parentFile?.mkdirs()
            writeText("{esto no es una lista}")
        }

        assertNull(cache.leer(BOOK_ID, index = 2))
    }

    @Test
    fun `invalidar borra solo el libro pedido`() {
        cache.escribir("libro-a", 0, listOf("x"))
        cache.escribir("libro-b", 0, listOf("y"))

        cache.invalidar("libro-a")

        assertNull(cache.leer("libro-a", 0))
        assertEquals(listOf("y"), cache.leer("libro-b", 0))
    }

    @Test
    fun `invalidar un libro sin cache no falla`() {
        cache.invalidar(BOOK_ID)
    }

    private companion object {
        const val BOOK_ID = "a1b2c3"
    }
}
