package com.artur282.audilibros.crash

import java.io.File
import java.nio.file.Files
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * Selección pura de destinos del informe: la carpeta interna siempre va
 * primero; la externa (`getExternalFilesDir("crashes")`) sólo entra si el
 * dispositivo la publica, y nunca se repite un destino.
 */
class CrashDestinationsTest {

    private val raiz = Files.createTempDirectory("crash-destinations-test").toFile()

    @After
    fun tearDown() {
        raiz.deleteRecursively()
    }

    @Test
    fun `sin carpeta externa solo queda la interna`() {
        val interna = File(raiz, "files/crashes")

        assertEquals(listOf(interna), crashDestinations(interna, externalDir = null))
    }

    @Test
    fun `con carpeta externa la interna va primero y la externa despues`() {
        val interna = File(raiz, "files/crashes")
        val externa = File(raiz, "external/crashes")

        assertEquals(listOf(interna, externa), crashDestinations(interna, externa))
    }

    @Test
    fun `no repite el destino cuando las dos rutas son la misma carpeta`() {
        val interna = File(raiz, "crashes")

        assertEquals(listOf(interna), crashDestinations(interna, interna))
    }
}
