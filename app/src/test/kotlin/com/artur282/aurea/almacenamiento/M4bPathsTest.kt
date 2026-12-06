package com.artur282.aurea.almacenamiento

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

/**
 * La pantalla de detalle no recibe `ConversionStorage`; resuelve los ficheros
 * publicados con estas funciones a partir de `ConversionStorage.audioRoot`.
 */
class M4bPathsTest {

    @get:Rule
    val temporaryFolder = TemporaryFolder()

    @Test
    fun `arma la carpeta del libro dentro de la raíz de audio`() {
        val audioRoot = File(temporaryFolder.newFolder("files"), "audio")

        assertEquals(
            File(audioRoot, "libro"),
            bookAudioDir(audioRoot, "libro"),
        )
    }

    @Test
    fun `devuelve null si el capítulo no tiene audio`() {
        val dir = temporaryFolder.newFolder("audio")

        assertNull(chapterAudioFile(dir, 7))
    }

    @Test
    fun `encuentra la extensión publicada y prefiere m4a`() {
        val dir = temporaryFolder.newFolder("audio")

        File(dir, "0.ogg").writeText("opus")
        assertEquals(File(dir, "0.ogg"), chapterAudioFile(dir, 0))

        File(dir, "1.m4a").writeText("aac")
        File(dir, "1.ogg").writeText("opus")
        assertEquals(File(dir, "1.m4a"), chapterAudioFile(dir, 1))

        File(dir, "2.opus").writeText("opus")
        assertEquals(File(dir, "2.opus"), chapterAudioFile(dir, 2))
    }
}
