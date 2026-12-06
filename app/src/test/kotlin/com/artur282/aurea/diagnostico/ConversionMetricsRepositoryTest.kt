package com.artur282.aurea.diagnostico

import com.artur282.aurea.core.metrics.ConversionMetric
import com.artur282.aurea.core.metrics.ConversionMetricsJson
import java.io.File
import kotlin.concurrent.thread
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

/**
 * Contrato de [ConversionMetricsRepository]: una línea JSONL por métrica,
 * carpeta creada al escribir, lectura tolerante de líneas corruptas y appends
 * concurrentes sin entremezclar líneas.
 */
class ConversionMetricsRepositoryTest {

    @get:Rule
    val temp = TemporaryFolder()

    @Test
    fun `sin archivo no hay metricas`() {
        val repository = repository()

        assertTrue(repository.load().isEmpty())
    }

    @Test
    fun `crea la carpeta y lee las metricas en orden de escritura`() {
        val repository = repository()
        val primera = metrica(chapterIndex = 0, timestampMs = 1_000)
        val segunda = metrica(chapterIndex = 1, timestampMs = 2_000)

        repository.append(primera)
        repository.append(segunda)

        assertTrue(repository.rutaDelArchivo().isFile)
        assertEquals(listOf(primera, segunda), repository.load())
    }

    @Test
    fun `ignora lineas corruptas sin perder las validas`() {
        val repository = repository()
        val primera = metrica(chapterIndex = 0, timestampMs = 1_000)
        val segunda = metrica(chapterIndex = 1, timestampMs = 2_000)
        repository.append(primera)
        repository.rutaDelArchivo().appendText("esto no es json\n{}\n[1,2]\n")
        repository.append(segunda)

        assertEquals(listOf(primera, segunda), repository.load())
    }

    @Test
    fun `un append tras una linea truncada no se pega a la rota`() {
        val repository = repository()
        val archivo = repository.rutaDelArchivo()
        archivo.parentFile?.mkdirs()
        archivo.writeText("""{"bookId":"cortado""")
        val nueva = metrica(chapterIndex = 4, timestampMs = 3_000)

        repository.append(nueva)

        val lineas = archivo.readText().lines().filter { it.isNotEmpty() }
        assertEquals(2, lineas.size)
        assertEquals(nueva, ConversionMetricsJson.decode(lineas[1]))
        assertEquals(listOf(nueva), repository.load())
    }

    @Test
    fun `los appends concurrentes no entremezclan lineas`() {
        val repository = repository()
        val hilos = (0 until 4).map { hilo ->
            thread {
                repeat(25) { indice ->
                    repository.append(
                        metrica(
                            chapterIndex = hilo * 100 + indice,
                            timestampMs = 10_000L + indice,
                        ),
                    )
                }
            }
        }
        hilos.forEach { it.join() }

        val cargadas = repository.load()
        assertEquals(100, cargadas.size)
        assertEquals(100, cargadas.map { it.chapterIndex }.toSet().size)
    }

    private fun repository(): ConversionMetricsRepository =
        ConversionMetricsRepository(
            File(File(temp.root, "metrics"), ConversionMetricsRepository.FILE_NAME),
        )

    private fun ConversionMetricsRepository.rutaDelArchivo(): File =
        File(File(temp.root, "metrics"), ConversionMetricsRepository.FILE_NAME)

    private fun metrica(chapterIndex: Int, timestampMs: Long): ConversionMetric =
        ConversionMetric(
            bookId = "libro-a",
            chapterIndex = chapterIndex,
            timestampMs = timestampMs,
            wallMs = 5_000,
            audioMs = 10_000,
            rtf = 0.5,
            heapPeakBytes = 12L * MB,
            nativePeakBytes = 34L * MB,
            voice = "ef_dora",
        )

    private companion object {
        const val MB = 1024L * 1024L
    }
}
