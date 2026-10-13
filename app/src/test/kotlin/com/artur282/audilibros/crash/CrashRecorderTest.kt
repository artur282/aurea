package com.artur282.audilibros.crash

import java.io.File
import java.nio.file.Files
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Contrato de [CrashRecorder]: el informe sale a disco con el nombre esperado
 * antes de delegar, se escribe en todos los destinos configurados (interno y
 * externo) de forma independiente, un fallo de escritura no evita la
 * delegación y la excepción nunca se traga en silencio.
 */
class CrashRecorderTest {

    private val raiz = Files.createTempDirectory("crash-recorder-test").toFile()

    @After
    fun tearDown() {
        raiz.deleteRecursively()
    }

    @Test
    fun `escribe el informe con el hilo y delega en el manejador anterior`() {
        val interna = directorio("interna")
        val delegadas = mutableListOf<Throwable>()
        val recorder = recorder(destinos = listOf(interna), delegadas = delegadas)
        val error = IllegalStateException("se cayó")

        recorder.uncaughtException(Thread.currentThread(), error)

        val informe = File(interna, CrashReport.fileName(INSTANTE))
        assertTrue("No se escribió ${informe.absolutePath}", informe.isFile)
        val texto = informe.readText()
        assertTrue(texto.contains("se cayó"))
        assertTrue(texto.contains(Thread.currentThread().name))
        assertEquals(listOf(error), delegadas)
    }

    @Test
    fun `escribe la misma copia en todos los destinos`() {
        val interna = directorio("interna")
        val externa = directorio("externa")
        val delegadas = mutableListOf<Throwable>()
        val recorder = recorder(destinos = listOf(interna, externa), delegadas = delegadas)

        recorder.uncaughtException(Thread.currentThread(), IllegalStateException("copia doble"))

        val nombre = CrashReport.fileName(INSTANTE)
        val copiaInterna = File(interna, nombre)
        val copiaExterna = File(externa, nombre)
        assertTrue("No se escribió ${copiaInterna.absolutePath}", copiaInterna.isFile)
        assertTrue("No se escribió ${copiaExterna.absolutePath}", copiaExterna.isFile)
        assertEquals(copiaInterna.readText(), copiaExterna.readText())
        assertEquals(1, delegadas.size)
    }

    @Test
    fun `si el destino interno falla el externo se escribe igualmente`() {
        val bloqueo = File(raiz, "no-es-directorio").apply { writeText("x") }
        val externa = directorio("externa")
        val delegadas = mutableListOf<Throwable>()
        val recorder = recorder(destinos = listOf(bloqueo, externa), delegadas = delegadas)

        recorder.uncaughtException(Thread.currentThread(), IllegalStateException("x"))

        assertTrue(File(externa, CrashReport.fileName(INSTANTE)).isFile)
        assertEquals(1, delegadas.size)
    }

    @Test
    fun `si el destino externo falla el interno se escribe igualmente`() {
        val interna = directorio("interna")
        val bloqueo = File(raiz, "tampoco-es-directorio").apply { writeText("x") }
        val delegadas = mutableListOf<Throwable>()
        val recorder = recorder(destinos = listOf(interna, bloqueo), delegadas = delegadas)

        recorder.uncaughtException(Thread.currentThread(), IllegalStateException("x"))

        assertTrue(File(interna, CrashReport.fileName(INSTANTE)).isFile)
        assertEquals(1, delegadas.size)
    }

    @Test
    fun `si el directorio no se puede escribir igualmente delega`() {
        val bloqueo = File(raiz, "no-es-directorio").apply { writeText("x") }
        val delegadas = mutableListOf<Throwable>()
        val recorder = recorder(destinos = listOf(bloqueo), delegadas = delegadas)

        recorder.uncaughtException(Thread.currentThread(), IllegalStateException("x"))

        assertEquals(1, delegadas.size)
        assertFalse("No debe convertir el fichero en directorio", bloqueo.isDirectory)
    }

    @Test(expected = IllegalStateException::class)
    fun `sin manejador anterior la excepción no se traga`() {
        val recorder = CrashRecorder(
            crashesDirs = listOf(raiz),
            contextFactory = { instante, hilo -> contexto(instante, hilo) },
            previous = null,
            clock = { INSTANTE },
        )

        recorder.uncaughtException(Thread.currentThread(), IllegalStateException("sin salida"))
    }

    private fun directorio(nombre: String): File = File(raiz, nombre).apply { mkdirs() }

    private fun recorder(
        destinos: List<File>,
        delegadas: MutableList<Throwable>,
    ) = CrashRecorder(
        crashesDirs = destinos,
        contextFactory = { instante, hilo -> contexto(instante, hilo) },
        previous = Thread.UncaughtExceptionHandler { _, error -> delegadas += error },
        clock = { INSTANTE },
    )

    private fun contexto(instante: Long, hilo: String) = CrashContext(
        timestampMillis = instante,
        appVersion = "0.1.0 (1)",
        device = "test",
        apiLevel = 36,
        threadName = hilo,
    )

    private companion object {
        const val INSTANTE = 1_757_786_400_123L
    }
}
