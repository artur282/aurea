package com.artur282.aurea.biblioteca

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

class AureaBundleFilesTest {

    @Test
    fun localiza_la_raiz_y_parsea_audio_y_sidecars() {
        val staging = File.createTempFile("aurea-bundle", "").apply { delete(); mkdirs() }
        val root = File(staging, "el-libro").apply { mkdirs() }
        writeBundle(root)
        assertEquals(root, AureaBundleFiles.locateRoot(staging))

        val bundle = AureaBundleFiles.parse(root)
        assertEquals("El libro", bundle.metadata.title)
        assertEquals(1, bundle.marks.chapters.size)
        assertEquals(1, bundle.sidecars.size)
        assertEquals("Hola.", bundle.sidecars.getValue(0).utterances.single().text)
        staging.deleteRecursively()
    }

    @Test
    fun rechaza_un_bundle_sin_audio_por_capitulo() {
        val root = File.createTempFile("aurea-bundle", "").apply { delete(); mkdirs() }
        writeBundle(root, withAudio = false)
        try {
            AureaBundleFiles.parse(root)
            fail("se esperaba un error por falta de audio")
        } catch (error: IllegalArgumentException) {
            assertTrue(error.message.orEmpty().contains("audio"))
        }
        root.deleteRecursively()
    }

    private fun writeBundle(root: File, withAudio: Boolean = true) {
        File(root, "metadata.json").writeText(
            """{"title":"El libro","author":"Ana","language":"es","voice":"es_ES-x"}""",
        )
        File(root, "book.marks.json").writeText(
            """{"duration_ms":1000,"chapters":[{"index":0,"title":"Uno","start_ms":0,"end_ms":1000}]}""",
        )
        File(root, "book.opus").writeBytes(byteArrayOf(1, 2, 3))
        File(root, "android").mkdirs()
        File(root, "android/audio").mkdirs()
        if (withAudio) File(root, "android/audio/chapter_00000.opus").writeBytes(byteArrayOf(4, 5))
        File(root, "android/chapter_00000.json").writeText(
            """{"chapter":0,"durationMs":1000,"voice":"es_ES-x","utterances":[{"i":0,"para":0,"startMs":0,"endMs":1000,"text":"Hola.","charStart":0,"charEnd":5}]}""",
        )
    }
}
