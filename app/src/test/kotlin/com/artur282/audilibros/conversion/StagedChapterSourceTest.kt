package com.artur282.audilibros.conversion

import java.io.File
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

/**
 * Contrato de [StagedChapterSource]: lee el texto normalizado que la pantalla
 * deja en `<root>/conversion/<bookId>/<capítulo>.txt` (párrafos separados por
 * línea en blanco) y lo segmenta en frases con los offsets del capítulo.
 */
class StagedChapterSourceTest {

    @get:Rule
    val temporaryFolder = TemporaryFolder()

    @Test
    fun segmentaElTextoPreparadoDelCapituloEnFrases() = runBlocking {
        val storage = ConversionStorage(temporaryFolder.newFolder("files"))
        storage.stagedFile(BOOK_ID, CHAPTER_INDEX).apply {
            parentFile!!.mkdirs()
            writeText(TEXT)
        }

        val utterances = StagedChapterSource(storage).utterancesOf(BOOK_ID, CHAPTER_INDEX)

        assertEquals(3, utterances.size)
        assertTrue(utterances.all { it.chapterIndex == CHAPTER_INDEX })
        assertEquals(listOf(0, 0, 1), utterances.map { it.paragraphIndex })
        assertEquals("La primera frase.", utterances[0].text)
        assertEquals("La tercera frase.", utterances[2].text)
    }

    @Test
    fun sinTextoPreparadoFallaConLaRutaEsperada() {
        val storage = ConversionStorage(temporaryFolder.newFolder("files"))

        val error = assertThrows(IllegalStateException::class.java) {
            runBlocking { StagedChapterSource(storage).utterancesOf(BOOK_ID, 7) }
        }

        assertTrue(
            "El error debe nombrar el fichero que falta: ${error.message}",
            error.message!!.contains("7.txt"),
        )
    }

    private companion object {
        const val BOOK_ID = "libro-de-prueba"
        const val CHAPTER_INDEX = 2
        const val TEXT = "La primera frase. La segunda frase.\n\nLa tercera frase."
    }
}
