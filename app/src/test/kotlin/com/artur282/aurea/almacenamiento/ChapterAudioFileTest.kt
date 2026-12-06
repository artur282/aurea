package com.artur282.aurea.almacenamiento

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

/**
 * Resolución del audio publicado por capítulo: el nombre es el índice y el
 * sidecar `.json` u otros índices no se confunden.
 */
class ChapterAudioFileTest {

    @get:Rule
    val temporaryFolder = TemporaryFolder()

    @Test
    fun `resuelve el audio por indice e ignora sidecars y otros indices`() {
        val bookAudioDir = bookAudioDir(temporaryFolder.newFolder("audio"), "libro")
        bookAudioDir.mkdirs()
        File(bookAudioDir, "0.ogg").writeText("ogg")
        File(bookAudioDir, "1.json").writeText("{}")
        File(bookAudioDir, "2.m4a").writeText("m4a")
        File(bookAudioDir, "10.ogg").writeText("ogg")

        assertEquals("0.ogg", chapterAudioFile(bookAudioDir, 0)?.name)
        assertEquals("2.m4a", chapterAudioFile(bookAudioDir, 2)?.name)
        assertEquals("10.ogg", chapterAudioFile(bookAudioDir, 10)?.name)
        assertNull(chapterAudioFile(bookAudioDir, 1))
        assertNull(chapterAudioFile(bookAudioDir, 3))
    }

    @Test
    fun `bookAudioDir cuelga de la raiz de audio`() {
        val audioRoot = temporaryFolder.newFolder("root")

        assertEquals(File(audioRoot, "abc"), bookAudioDir(audioRoot, "abc"))
    }
}
