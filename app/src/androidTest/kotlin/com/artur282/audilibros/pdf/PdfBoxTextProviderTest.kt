package com.artur282.audilibros.pdf

import android.app.UiAutomation
import android.content.Context
import android.util.Log
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.artur282.audilibros.core.pdf.PdfBookBuilder
import com.artur282.audilibros.core.pdf.PdfExtractionResult
import com.artur282.audilibros.core.text.BookSegmenter
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream

/**
 * Verificación de extremo a extremo sobre los PDF reales del corpus: extrae
 * con [PdfBoxTextProvider] y arma el libro con `PdfBookBuilder`.
 *
 * El corpus se lee con [UiAutomation] desde `/data/local/tmp/pdf-corpus`, que
 * es la única provisión necesaria: en API 36 `adb push` deja los ficheros con
 * dueño `shell` y la app recibe `EACCES` al abrirlos desde su almacenamiento.
 * El script se ejecuta en un `sh` real ([UiAutomation.executeShellCommandRw]
 * con el script por stdin) porque `executeShellCommand` a secas no interpreta
 * comillas.
 *
 * Receta reproducible en frío:
 *
 * ```bash
 * export PATH="$PATH:<sdk>/platform-tools"
 * export MSYS_NO_PATHCONV=1
 * adb push "<carpeta-del-corpus>/." /data/local/tmp/pdf-corpus/
 * export JAVA_HOME="<jbr-de-android-studio>"
 * ./gradlew :app:connectedDebugAndroidTest
 * ```
 *
 * Si no hay corpus, el test se salta con `Assume` en vez de fallar. El informe
 * por fichero queda en `filesDir/pdf-corpus-report.txt`, legible con:
 *
 * ```bash
 * adb shell run-as com.artur282.audilibros cat files/pdf-corpus-report.txt
 * ```
 */
@RunWith(AndroidJUnit4::class)
class PdfBoxTextProviderTest {

    private val context: Context = InstrumentationRegistry.getInstrumentation().targetContext
    private val uiAutomation: UiAutomation =
        InstrumentationRegistry.getInstrumentation().uiAutomation
    private val provider = PdfBoxTextProvider(context)

    @Test
    fun losPdfRealesProducenPaginasYCapitulos() {
        val pdfs = corpusPaths()
        val report = mutableListOf<String>()
        val failures = mutableListOf<String>()
        var totalPages = 0
        var totalChapters = 0
        var totalUtterances = 0
        var totalCharacters = 0

        pdfs.forEach { path ->
            val name = path.substringAfterLast('/')
            val outcome = extract(path, name)
            totalPages += outcome.pages
            totalChapters += outcome.chapters
            totalUtterances += outcome.utterances
            totalCharacters += outcome.characters
            report += outcome.line
            Log.i(TAG, outcome.line)
            failures += outcome.failures.map { "$name: $it" }
        }

        report += "TOTAL | ficheros=${pdfs.size} | páginas=$totalPages | " +
            "capítulos=$totalChapters | frases=$totalUtterances | caracteres=$totalCharacters"
        File(context.filesDir, REPORT_NAME).writeText(report.joinToString("\n") + "\n")

        assertTrue("PDF con problemas:\n${failures.joinToString("\n")}", failures.isEmpty())
    }

    private fun corpusPaths(): List<String> {
        val paths = shellText("find $CORPUS_DIR -type f -name '*.pdf'")
            .lines()
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .sorted()
        assumeTrue(
            "No hay ficheros .pdf en $CORPUS_DIR. Provisiona el corpus con:\n" +
                "adb push \"<carpeta-del-corpus>/.\" $CORPUS_DIR/",
            paths.isNotEmpty(),
        )
        assertTrue(
            "Corpus PDF incompleto: se esperaban $EXPECTED_PDF_COUNT ficheros y hay " +
                "${paths.size} en $CORPUS_DIR:\n${paths.joinToString("\n")}",
            paths.size == EXPECTED_PDF_COUNT,
        )
        return paths
    }

    private fun extract(path: String, name: String): FileOutcome {
        val document = try {
            provider.extract(shell("cat '$path'"))
        } catch (error: Exception) {
            return errorOutcome(name, error)
        }
        val result = PdfBookBuilder.build(document)
        val book = (result as? PdfExtractionResult.Extracted)?.book
        val chapters = book?.chapters.orEmpty()
        val utterances = book?.let { BookSegmenter.segment(it) }.orEmpty()
        val characters = document.pages.sumOf { page -> page.lines.sumOf { it.length } }
        val problems = buildList {
            if (book == null) add("resultado $result")
            if (chapters.isEmpty()) add("sin capítulos")
            if (utterances.isEmpty()) add("sin frases")
            if (characters <= 0) add("sin caracteres")
        }
        return FileOutcome(
            pages = document.pages.size,
            chapters = chapters.size,
            utterances = utterances.size,
            characters = characters,
            line = "$name | páginas=${document.pages.size} | " +
                "capítulos=${chapters.size} | frases=${utterances.size} | caracteres=$characters",
            failures = problems,
        )
    }

    private fun errorOutcome(name: String, error: Exception): FileOutcome {
        val reason = "excepción: ${error::class.java.simpleName}: ${error.message}"
        return FileOutcome(
            pages = 0,
            chapters = 0,
            utterances = 0,
            characters = 0,
            line = "$name | ERROR | $reason",
            failures = listOf(reason),
        )
    }

    private fun shellText(command: String): String = shell(command).toString(Charsets.UTF_8)

    private fun shell(command: String): ByteArray {
        val pipes = uiAutomation.executeShellCommandRw(SHELL)
        pipes[1].use { stdin ->
            FileOutputStream(stdin.fileDescriptor).use { it.write(command.toByteArray()) }
        }
        return pipes[0].use { stdout ->
            FileInputStream(stdout.fileDescriptor).use { it.readBytes() }
        }
    }

    private data class FileOutcome(
        val pages: Int,
        val chapters: Int,
        val utterances: Int,
        val characters: Int,
        val line: String,
        val failures: List<String>,
    )

    private companion object {
        const val TAG = "PdfCorpusTest"
        const val SHELL = "sh"
        const val CORPUS_DIR = "/data/local/tmp/pdf-corpus"
        const val REPORT_NAME = "pdf-corpus-report.txt"
        const val EXPECTED_PDF_COUNT = 9
    }
}
