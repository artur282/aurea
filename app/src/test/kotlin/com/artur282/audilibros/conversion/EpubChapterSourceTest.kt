package com.artur282.audilibros.conversion

import com.artur282.audilibros.core.text.PronunciationDictionary
import com.artur282.audilibros.core.text.PronunciationDictionaryJson
import com.artur282.audilibros.core.text.TextNormalizer
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

/**
 * Contrato de [EpubChapterSource]: lee el EPUB guardado en
 * `sources/<bookId>.epub` y devuelve las frases normalizadas del capítulo
 * pedido, con offsets que apuntan al texto normalizado del capítulo.
 */
class EpubChapterSourceTest {

    @get:Rule
    val temporaryFolder = TemporaryFolder()

    @Test
    fun devuelveLasFrasesNormalizadasDelCapituloPedido() = runBlocking {
        val source = EpubChapterSource(storageWith(EPUB))

        val utterances = source.utterancesOf(BOOK_ID, SECOND_CHAPTER)

        assertTrue("El capítulo no produjo frases", utterances.isNotEmpty())
        assertTrue(utterances.all { it.chapterIndex == SECOND_CHAPTER })
        assertTrue(
            "La normalización no tocó los números: ${utterances.map { it.text }}",
            utterances.none { it.text.contains("1984") || it.text.contains("25 %") },
        )
        assertTrue(
            "Falta la fecha normalizada: ${utterances.map { it.text }}",
            utterances.any { it.text.contains("mil novecientos ochenta y cuatro") },
        )
        val chapterText = normalizedChapterText(SECOND_CHAPTER)
        utterances.forEach { utterance ->
            assertEquals(
                "Los offsets no apuntan al texto normalizado: ${utterance.text}",
                utterance.text,
                chapterText.substring(utterance.charStart, utterance.charEnd),
            )
        }
    }

    @Test
    fun dosLecturasDelMismoEpubDanLasMismasFrases() = runBlocking {
        val source = EpubChapterSource(storageWith(EPUB))

        assertEquals(source.utterancesOf(BOOK_ID, 0), source.utterancesOf(BOOK_ID, 0))
    }

    @Test
    fun sinEpubEnDiscoFallaConLaRutaEsperada() {
        val storage = ConversionStorage(temporaryFolder.newFolder("files"))

        val error = assertThrows(IllegalStateException::class.java) {
            runBlocking { EpubChapterSource(storage).utterancesOf(BOOK_ID, 0) }
        }

        assertTrue(
            "El error debe nombrar el EPUB que falta: ${error.message}",
            error.message!!.contains("$BOOK_ID.epub"),
        )
    }

    @Test
    fun unCapituloInexistenteFallaConUnMensajeUtil() {
        val source = EpubChapterSource(storageWith(EPUB))

        val error = assertThrows(IllegalStateException::class.java) {
            runBlocking { source.utterancesOf(BOOK_ID, SECOND_CHAPTER + 1) }
        }

        assertTrue(
            "El error debe decir qué capítulo falta y cuántos hay: ${error.message}",
            error.message!!.contains("${SECOND_CHAPTER + 1}") && error.message!!.contains("2"),
        )
    }

    @Test
    fun laReglaDelDiccionarioLlegaAlTextoNormalizadoQueSirveLaFuente() = runBlocking {
        val source = EpubChapterSource(storageWith(EPUB_DICCIONARIO)) {
            PronunciationDictionary.of(
                PronunciationDictionaryJson.parse(
                    """[{"pattern":"Fulgrim","replacement":"Fúlgrim"}]""",
                ),
            )
        }

        val utterances = source.utterancesOf(BOOK_ID, 0)

        assertTrue(
            "El diccionario no llegó al texto: ${utterances.map { it.text }}",
            utterances.any { it.text.contains("Fúlgrim") },
        )
        assertTrue(
            "El texto original no debería quedar: ${utterances.map { it.text }}",
            utterances.none { it.text.contains("Fulgrim") },
        )
    }

    private fun storageWith(epub: ByteArray): ConversionStorage {
        val storage = ConversionStorage(temporaryFolder.newFolder("files"))
        storage.sourceFile(BOOK_ID).apply {
            parentFile!!.mkdirs()
            writeBytes(epub)
        }
        return storage
    }

    private fun normalizedChapterText(chapterIndex: Int): String =
        CHAPTERS[chapterIndex].joinToString("\n\n") { TextNormalizer.normalize(it) }

    private companion object {
        const val BOOK_ID = "libro-de-prueba"
        const val SECOND_CHAPTER = 1

        val CHAPTERS = listOf(
            listOf("Capítulo uno sin nada que normalizar."),
            listOf(
                "El año 1984 marcó al 25 % de la gente.",
                "Segundo párrafo del capítulo.",
            ),
        )
        val EPUB = TestEpub.build(chapters = CHAPTERS)
        val EPUB_DICCIONARIO = TestEpub.build(
            chapters = listOf(listOf("Fulgrim llegó a la fortaleza.")),
        )
    }
}
