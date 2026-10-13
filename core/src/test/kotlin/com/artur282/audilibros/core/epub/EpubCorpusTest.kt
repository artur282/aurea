package com.artur282.audilibros.core.epub

import com.artur282.audilibros.core.model.ExtractedBook
import com.artur282.audilibros.core.model.Utterance
import com.artur282.audilibros.core.text.BookSegmenter
import com.artur282.audilibros.core.text.SentenceSegmenter
import java.io.File
import java.net.URLDecoder
import java.text.BreakIterator
import java.util.Locale
import org.jsoup.Jsoup
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import kotlin.test.Test

/**
 * Aceptación del corpus EPUB real: mide la cobertura de texto por libro
 * (caracteres extraídos / caracteres de la fuente), comprueba que no hay frases
 * ni párrafos vacíos y deja en `core/build/reports/corpus/` un informe por libro,
 * una muestra global de 1000 frases y una muestra estratificada (~24 frases por
 * libro y en orden de fichero) para revisión humana.
 *
 * El test se salta si la variable `AUDILIBROS_EPUB_CORPUS` no está definida o no
 * apunta a un directorio, para que `./gradlew :core:test` siga verde en máquinas
 * sin el corpus. La fuente se resuelve con [EpubArchive], [ContainerParser] y
 * [OpfParser] a propósito: el denominador no debe salir de [EpubReader], o el
 * test mediría el lector contra sí mismo.
 */
class EpubCorpusTest {

    @Test
    fun `el corpus real de EPUB no pierde texto al extraer y segmentar`() {
        val corpusDir = corpusDirectory()
        val files = epubFiles(corpusDir)
        assertTrue("El corpus $corpusDir no contiene ficheros .$EPUB_EXTENSION", files.isNotEmpty())

        val sample = mutableListOf<String>()
        val utterancesByBook = linkedMapOf<String, List<Utterance>>()
        val reports = files.map { analyzeBook(it, sample, utterancesByBook) }

        writeReport(reports)
        writeSample(sample)
        writePerBookSample(utterancesByBook)
        assertTrue(failureSummary(reports), reports.all { it.failures.isEmpty() })
    }

    private fun corpusDirectory(): File {
        val path = System.getenv(CORPUS_ENV)
        assumeTrue(
            "Define $CORPUS_ENV con la carpeta del corpus para ejecutar este test",
            path != null,
        )
        val directory = File(path!!)
        assumeTrue("$CORPUS_ENV no es un directorio: $path", directory.isDirectory)
        return directory
    }

    private fun epubFiles(directory: File): List<File> = directory.listFiles()
        .orEmpty()
        .filter { it.isFile && it.extension.equals(EPUB_EXTENSION, ignoreCase = true) }
        .sortedBy { it.name }

    private fun analyzeBook(
        file: File,
        sample: MutableList<String>,
        utterancesByBook: MutableMap<String, List<Utterance>>,
    ): BookReport = try {
        val bytes = file.readBytes()
        val book = EpubReader.read(bytes)
        val utterances = BookSegmenter.segment(book)
        collectSample(file.name, utterances, sample)
        utterancesByBook[file.name] = utterances
        val report = measure(file.name, book, utterances, sourceChars(bytes))
        report.copy(failures = failures(report))
    } catch (error: Exception) {
        BookReport.failure(file.name, error)
    }

    private fun measure(
        fileName: String,
        book: ExtractedBook,
        utterances: List<Utterance>,
        sourceChars: Int,
    ): BookReport {
        val paragraphs = book.chapters.flatMap { it.paragraphs }
        val comparison = compareSegmentation(book)
        return BookReport(
            fileName = fileName,
            chapters = book.chapters.size,
            paragraphs = paragraphs.size,
            utterances = utterances.size,
            blankUtterances = utterances.count { it.text.isBlank() },
            blankParagraphs = paragraphs.count { it.isBlank() },
            extractedChars = book.chapters.sumOf { normalize(it.text).length },
            sourceChars = sourceChars,
            breakIteratorSentences = comparison.breakIterator,
            segmenterSentences = comparison.segmenter,
            breakIteratorSuspicious = comparison.breakIteratorSuspicious,
            segmenterSuspicious = comparison.segmenterSuspicious,
        )
    }

    private fun failures(report: BookReport): List<String> = buildList {
        if (report.coverage < MIN_COVERAGE) {
            add("cobertura ${formatCoverage(report.coverage)} < $MIN_COVERAGE")
        }
        if (report.chapters == 0) add("sin capítulos")
        if (report.utterances == 0) add("sin frases")
        if (report.blankUtterances > 0) add("${report.blankUtterances} frases vacías")
        if (report.blankParagraphs > 0) add("${report.blankParagraphs} párrafos vacíos")
    }

    private fun failureSummary(reports: List<BookReport>): String = buildString {
        appendLine("Libros con fallos:")
        reports.filter { it.failures.isNotEmpty() }.forEach { report ->
            report.failures.forEach { appendLine("  ${report.fileName}: $it") }
        }
    }

    private fun collectSample(fileName: String, utterances: List<Utterance>, sample: MutableList<String>) {
        for (utterance in utterances) {
            if (sample.size >= SAMPLE_SIZE) return
            sample += "[$fileName] ${utterance.text}"
        }
    }

    private fun sourceChars(bytes: ByteArray): Int {
        val entries = EpubArchive.open(bytes)
        val text = resolveSpineDocs(entries).joinToString("\n") { doc ->
            val xhtml = entries.getValue(doc).toString(Charsets.UTF_8).removePrefix(BYTE_ORDER_MARK)
            Jsoup.parse(xhtml).body().text()
        }
        return normalize(text).length
    }

    private fun resolveSpineDocs(entries: Map<String, ByteArray>): List<String> {
        val container = entries[CONTAINER_PATH] ?: return emptyList()
        val opfPath = ContainerParser.rootfilePath(container)
        val opf = entries[opfPath] ?: return emptyList()
        val packageData = OpfParser.parse(opf)
        val opfFolder = opfPath.substringBeforeLast(PATH_SEPARATOR, "")
        return packageData.spineHrefs
            .map { resolveHref(opfFolder, it) }
            .filter { it in entries }
    }

    private fun resolveHref(baseFolder: String, href: String): String {
        val rawPath = href.substringBefore(FRAGMENT_SEPARATOR).trim()
        val decoded = decodePercentEscapes(rawPath).replace('\\', PATH_SEPARATOR)
        val segments = mutableListOf<String>()
        if (!decoded.startsWith(PATH_SEPARATOR)) {
            segments += baseFolder.split(PATH_SEPARATOR).filter { it.isNotEmpty() }
        }
        decoded.split(PATH_SEPARATOR).forEach { segment ->
            when (segment) {
                "", CURRENT_DIRECTORY -> Unit
                PARENT_DIRECTORY -> if (segments.isNotEmpty()) segments.removeAt(segments.lastIndex)
                else -> segments += segment
            }
        }
        return segments.joinToString(PATH_SEPARATOR.toString())
    }

    private fun decodePercentEscapes(path: String): String = try {
        URLDecoder.decode(path.replace("+", "%2B"), "UTF-8")
    } catch (_: IllegalArgumentException) {
        path
    }

    private fun compareSegmentation(book: ExtractedBook): SegmentationComparison {
        var breakIterator = 0
        var segmenter = 0
        var breakIteratorSuspicious = 0
        var segmenterSuspicious = 0
        book.chapters.forEach { chapter ->
            val sentences = breakIteratorSentences(chapter.text)
            breakIterator += sentences.size
            breakIteratorSuspicious += sentences.count { SUSPICIOUS_ABBREVIATION.matches(it) }

            val ours = SentenceSegmenter.split(chapter.text)
            segmenter += ours.size
            segmenterSuspicious += ours.count { SUSPICIOUS_ABBREVIATION.matches(it) }
        }
        return SegmentationComparison(breakIterator, segmenter, breakIteratorSuspicious, segmenterSuspicious)
    }

    private fun breakIteratorSentences(text: String): List<String> {
        val iterator = BreakIterator.getSentenceInstance(SPANISH)
        iterator.setText(text)
        val sentences = mutableListOf<String>()
        var start = iterator.first()
        var end = iterator.next()
        while (end != BreakIterator.DONE) {
            val sentence = text.substring(start, end).trim()
            if (sentence.isNotEmpty()) sentences += sentence
            start = end
            end = iterator.next()
        }
        return sentences
    }

    private fun writeReport(reports: List<BookReport>) {
        reportFile(REPORT_NAME).writeText(
            buildString {
                appendLine("INFORME DEL CORPUS EPUB — extracción y segmentación")
                appendLine("corpus: ${System.getenv(CORPUS_ENV)}")
                appendLine("libros: ${reports.size}")
                appendLine("muestras: $SAMPLE_NAME (global), $PER_BOOK_SAMPLE_NAME (~$PER_BOOK_SAMPLE_SIZE por libro)")
                appendLine()
                appendLine(
                    String.format(
                        Locale.ROOT,
                        "%-50s %6s %7s %7s %12s %11s %11s",
                        "libro", "caps", "párrs", "frases", "cobertura", "chars ext", "chars src",
                    ),
                )
                reports.forEach { appendLine(bookLine(it)) }
                appendLine()
                appendLine(summaryLine(reports))
                appendLine()
                append(comparisonSection(reports))
            },
        )
    }

    private fun bookLine(report: BookReport): String = String.format(
        Locale.ROOT,
        "%-50s %6d %7d %7d %12s %11d %11d%s",
        report.fileName,
        report.chapters,
        report.paragraphs,
        report.utterances,
        formatCoverage(report.coverage),
        report.extractedChars,
        report.sourceChars,
        if (report.failures.isEmpty()) "" else "  <-- FALLO",
    )

    private fun summaryLine(reports: List<BookReport>): String {
        val extracted = reports.sumOf { it.extractedChars }
        val source = reports.sumOf { it.sourceChars }
        val coverage = if (source > 0) extracted.toDouble() / source else 1.0
        return String.format(
            Locale.ROOT,
            "TOTAL (%d libros): caps=%d párrs=%d frases=%d cobertura=%s charsExtraídos=%d " +
                "charsFuente=%d libros con fallo=%d",
            reports.size,
            reports.sumOf { it.chapters },
            reports.sumOf { it.paragraphs },
            reports.sumOf { it.utterances },
            formatCoverage(coverage),
            extracted,
            source,
            reports.count { it.failures.isNotEmpty() },
        )
    }

    private fun comparisonSection(reports: List<BookReport>): String = buildString {
        appendLine("COMPARATIVA BreakIterator(es) vs SentenceSegmenter (solo informe, sin aserción)")
        appendLine(
            String.format(
                Locale.ROOT,
                "%-50s %14s %14s %14s %14s",
                "libro", "frases BI", "frases propias", "abrev. BI", "abrev. propias",
            ),
        )
        reports.forEach {
            appendLine(
                comparisonLine(
                    it.fileName,
                    it.breakIteratorSentences,
                    it.segmenterSentences,
                    it.breakIteratorSuspicious,
                    it.segmenterSuspicious,
                ),
            )
        }
        appendLine(
            comparisonLine(
                "TOTAL",
                reports,
            ),
        )
    }

    private fun comparisonLine(
        label: String,
        reports: List<BookReport>,
    ): String = comparisonLine(
        label,
        reports.sumOf { it.breakIteratorSentences },
        reports.sumOf { it.segmenterSentences },
        reports.sumOf { it.breakIteratorSuspicious },
        reports.sumOf { it.segmenterSuspicious },
    )

    private fun comparisonLine(
        label: String,
        breakIterator: Int,
        segmenter: Int,
        breakIteratorSuspicious: Int,
        segmenterSuspicious: Int,
    ): String = String.format(
        Locale.ROOT,
        "%-50s %14d %14d %14d %14d",
        label,
        breakIterator,
        segmenter,
        breakIteratorSuspicious,
        segmenterSuspicious,
    )

    private fun writeSample(sample: List<String>) {
        reportFile(SAMPLE_NAME).writeText(sample.joinToString("\n", postfix = "\n"))
    }

    private fun writePerBookSample(utterancesByBook: Map<String, List<Utterance>>) {
        val lines = mutableListOf<String>()
        repeat(PER_BOOK_SAMPLE_SIZE) { index ->
            utterancesByBook.forEach { (fileName, utterances) ->
                utterances.getOrNull(index)?.let { lines += "[$fileName] ${it.text}" }
            }
        }
        reportFile(PER_BOOK_SAMPLE_NAME).writeText(lines.joinToString("\n", postfix = "\n"))
    }

    private fun reportFile(name: String): File =
        File(REPORT_DIRECTORY, name).apply { parentFile.mkdirs() }

    private fun normalize(text: String): String = text.replace(WHITESPACE, " ").trim()

    private fun formatCoverage(coverage: Double): String = String.format(Locale.ROOT, "%.6f", coverage)

    private data class SegmentationComparison(
        val breakIterator: Int,
        val segmenter: Int,
        val breakIteratorSuspicious: Int,
        val segmenterSuspicious: Int,
    )

    private data class BookReport(
        val fileName: String,
        val chapters: Int,
        val paragraphs: Int,
        val utterances: Int,
        val blankUtterances: Int,
        val blankParagraphs: Int,
        val extractedChars: Int,
        val sourceChars: Int,
        val breakIteratorSentences: Int,
        val segmenterSentences: Int,
        val breakIteratorSuspicious: Int,
        val segmenterSuspicious: Int,
        val failures: List<String> = emptyList(),
    ) {
        val coverage: Double
            get() = when {
                sourceChars > 0 -> extractedChars.toDouble() / sourceChars
                extractedChars == 0 -> 1.0
                else -> 0.0
            }

        companion object {
            fun failure(fileName: String, error: Exception): BookReport = BookReport(
                fileName = fileName,
                chapters = 0,
                paragraphs = 0,
                utterances = 0,
                blankUtterances = 0,
                blankParagraphs = 0,
                extractedChars = 0,
                sourceChars = 0,
                breakIteratorSentences = 0,
                segmenterSentences = 0,
                breakIteratorSuspicious = 0,
                segmenterSuspicious = 0,
                failures = listOf("excepción: ${error.javaClass.simpleName}: ${error.message}"),
            )
        }
    }

    companion object {
        private const val CORPUS_ENV = "AUDILIBROS_EPUB_CORPUS"
        private const val EPUB_EXTENSION = "epub"
        private const val MIN_COVERAGE = 0.99
        private const val SAMPLE_SIZE = 1000
        private const val PER_BOOK_SAMPLE_SIZE = 24
        private const val REPORT_NAME = "epub-report.txt"
        private const val SAMPLE_NAME = "epub-sample-1000.txt"
        private const val PER_BOOK_SAMPLE_NAME = "epub-sample-per-book.txt"
        private const val REPORT_DIRECTORY = "build/reports/corpus"
        private const val CONTAINER_PATH = "META-INF/container.xml"
        private const val BYTE_ORDER_MARK = "\uFEFF"
        private const val PATH_SEPARATOR = '/'
        private const val FRAGMENT_SEPARATOR = '#'
        private const val CURRENT_DIRECTORY = "."
        private const val PARENT_DIRECTORY = ".."

        private val SPANISH = Locale("es")
        private val WHITESPACE = Regex("\\s+")
        private val SUSPICIOUS_ABBREVIATION =
            Regex("(?i).*\\b(Sr|Sra|Srta|Dr|Dra|Prof|Gral|cap|pág|p\\.\\s*ej|EE\\.\\s*UU)\\.$")
    }
}
