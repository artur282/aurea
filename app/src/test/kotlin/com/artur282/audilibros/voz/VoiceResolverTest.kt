package com.artur282.audilibros.voz

import com.artur282.audilibros.tts.TtsConfig
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import kotlinx.coroutines.runBlocking

/**
 * Contrato de la resolución de voz de la conversión: la voz asignada al libro
 * gana si está instalada, después la voz por defecto de Ajustes y, si ninguna
 * de las dos sirve, la primera voz válida de las raíces.
 *
 * Es JVM puro: las raíces son carpetas temporales y las consultas de libro y
 * ajuste son lambdas, así que el orden se prueba sin Android ni DataStore.
 */
class VoiceResolverTest {

    @get:Rule
    val temporaryFolder = TemporaryFolder()

    @Test
    fun `la voz del libro gana a la de por defecto y a la primera instalada`() {
        val roots = listOf(root("files"), root("media"))
        vozEn(roots[0], VOZ_LIBRO)
        vozEn(roots[0], VOZ_DEFECTO)
        vozEn(roots[1], VOZ_PRIMERA)

        assertEquals(
            VOZ_LIBRO,
            nombreDe(VoiceResolver.select(roots, VOZ_LIBRO, VOZ_DEFECTO)),
        )
    }

    @Test
    fun `una voz de libro desinstalada cae a la voz por defecto`() {
        val roots = listOf(root("files"))
        vozEn(roots[0], VOZ_DEFECTO)
        vozEn(roots[0], VOZ_PRIMERA)

        assertEquals(
            VOZ_DEFECTO,
            nombreDe(VoiceResolver.select(roots, "voz-borrada", VOZ_DEFECTO)),
        )
    }

    @Test
    fun `sin voz de libro ni por defecto se usa la primera instalada`() {
        val roots = listOf(root("files"), root("media"))
        vozEn(roots[0], VOZ_PRIMERA)
        vozEn(roots[1], VOZ_SEGUNDA)

        assertEquals(
            VOZ_PRIMERA,
            nombreDe(VoiceResolver.select(roots, null, null)),
        )
    }

    @Test
    fun `una voz por defecto desinstalada tambien cae a la primera instalada`() {
        val roots = listOf(root("files"))
        vozEn(roots[0], VOZ_PRIMERA)

        assertEquals(
            VOZ_PRIMERA,
            nombreDe(VoiceResolver.select(roots, null, "voz-borrada")),
        )
    }

    @Test
    fun `una voz incompleta se ignora aunque sea la del libro`() {
        val roots = listOf(root("files"))
        carpetaIncompleta(roots[0], VOZ_LIBRO)
        vozEn(roots[0], VOZ_DEFECTO)

        assertEquals(
            VOZ_DEFECTO,
            nombreDe(VoiceResolver.select(roots, VOZ_LIBRO, VOZ_DEFECTO)),
        )
    }

    @Test
    fun `un id con separadores de ruta no sale de las raices`() {
        val roots = listOf(root("files"))
        vozEn(roots[0], VOZ_PRIMERA)

        assertEquals(
            VOZ_PRIMERA,
            nombreDe(VoiceResolver.select(roots, "../fuera", null)),
        )
    }

    @Test
    fun `sin ninguna voz valida la resolucion es nula`() {
        val roots = listOf(root("files"))

        assertNull(VoiceResolver.select(roots, VOZ_LIBRO, VOZ_DEFECTO))
    }

    @Test
    fun `la seleccion consulta la voz del libro y solo cae a la de por defecto si falla`() =
        runBlocking {
            val roots = listOf(root("files"))
            vozEn(roots[0], VOZ_DEFECTO)
            vozEn(roots[0], VOZ_PRIMERA)
            val consultados = mutableListOf<String>()

            val libro = VoiceSelection(
                roots = roots,
                voiceIdForBook = { bookId ->
                    consultados += bookId
                    "voz-borrada"
                },
                defaultVoiceId = { VOZ_DEFECTO },
            ).select("libro-1")

            assertEquals(listOf("libro-1"), consultados)
            assertEquals(VOZ_DEFECTO, nombreDe(libro))
        }

    @Test
    fun `la seleccion sin libro consulta solo la voz por defecto`() = runBlocking {
        val roots = listOf(root("files"))
        vozEn(roots[0], VOZ_PRIMERA)
        var libroConsultado = false

        val elegida = VoiceSelection(
            roots = roots,
            voiceIdForBook = { libroConsultado = true; null },
            defaultVoiceId = { VOZ_DEFECTO },
        ).select(null)

        assertEquals(false, libroConsultado)
        assertEquals(VOZ_PRIMERA, nombreDe(elegida))
    }

    private fun root(name: String): File = temporaryFolder.newFolder(name)

    private fun vozEn(root: File, id: String) {
        val voz = File(root, id).apply { mkdirs() }
        File(voz, "$id.onnx").writeText("modelo")
        File(voz, "tokens.txt").writeText("tokens")
        File(voz, "espeak-ng-data").mkdirs()
    }

    private fun carpetaIncompleta(root: File, id: String) {
        File(root, id).mkdirs()
    }

    private fun nombreDe(config: TtsConfig?): String? = config?.modelPath?.parentFile?.name

    private companion object {
        const val VOZ_LIBRO = "voz-del-libro"
        const val VOZ_DEFECTO = "voz-por-defecto"
        const val VOZ_PRIMERA = "voz-primera"
        const val VOZ_SEGUNDA = "voz-segunda"
    }
}
