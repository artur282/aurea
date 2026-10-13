package com.artur282.audilibros.voz

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.artur282.audilibros.red.DescargadorHttp
import com.artur282.audilibros.red.ErrorHttp
import com.artur282.audilibros.red.RespuestaDeDescarga
import com.artur282.audilibros.tts.VoiceFiles
import com.artur282.audilibros.voz.catalogo.FuenteDeVoz
import com.artur282.audilibros.voz.catalogo.OrigenDeVoz
import com.artur282.audilibros.voz.catalogo.VozRemota
import com.artur282.audilibros.voz.descarga.ChecksumInvalidoException
import com.artur282.audilibros.voz.descarga.DescargadorDeVocesHttp
import java.io.ByteArrayOutputStream
import java.io.File
import java.security.MessageDigest
import kotlinx.coroutines.runBlocking
import org.apache.commons.compress.archivers.tar.TarArchiveEntry
import org.apache.commons.compress.archivers.tar.TarArchiveOutputStream
import org.apache.commons.compress.compressors.bzip2.BZip2CompressorOutputStream
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Contrato instrumentado de [DescargadorDeVocesHttp] con un tar.bz2 real
 * construido en el propio test (commons-compress) y un [DescargadorHttp] de
 * memoria: extracción con el directorio raíz despojado, voz resoluble por
 * [VoiceFiles] e instalación atómica sin restos de staging; un checksum que no
 * cuadra no instala nada.
 *
 * Escrito, no ejecutado en esta tarea (la oleada final corre los
 * instrumentados).
 */
@RunWith(AndroidJUnit4::class)
class VoiceDownloaderTest {

    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private lateinit var raiz: File

    @Before
    fun prepararRaiz() {
        raiz = File(context.cacheDir, "voces-descarga-${System.nanoTime()}").apply { mkdirs() }
    }

    @After
    fun limpiarRaiz() {
        raiz.deleteRecursively()
    }

    @Test
    fun descargaElTarballVerificaElShaYDejaLaVozResoluble() = runBlocking {
        val tar = tarBz2(
            "vits-piper-${VOZ.id}/tokens.txt" to "<pad>=0\n".toByteArray(),
            "vits-piper-${VOZ.id}/${VOZ.id}.onnx" to ByteArray(2048) { it.toByte() },
            "vits-piper-${VOZ.id}/espeak-ng-data/datos.bin" to ByteArray(128),
        )
        val fuente = fuenteGitHub(sha256 = sha256De(tar), sizeBytes = tar.size.toLong())
        val red = RedDeMemoria(mapOf(fuente.url to tar))

        val destino = DescargadorDeVocesHttp(red, raiz).descargar(VOZ, fuente)

        assertEquals(File(raiz, VOZ.id), destino)
        assertNotNull(VoiceFiles.configIn(destino))
        assertFalse(File(destino, "vits-piper-${VOZ.id}").exists())
        assertEquals("<pad>=0\n", File(destino, "tokens.txt").readText())
        assertFalse(File(raiz, ".download/${VOZ.id}.tar.bz2.part").exists())
        assertEquals(0, File(raiz, ".import").listFiles()?.size ?: 0)
    }

    @Test
    fun unChecksumInvalidoNoInstalaNada() = runBlocking {
        val tar = tarBz2(
            "vits-piper-${VOZ.id}/tokens.txt" to "<pad>=0\n".toByteArray(),
        )
        val fuente = fuenteGitHub(sha256 = "0".repeat(64), sizeBytes = tar.size.toLong())
        val red = RedDeMemoria(mapOf(fuente.url to tar))

        val error = runCatching {
            DescargadorDeVocesHttp(red, raiz).descargar(VOZ, fuente)
        }.exceptionOrNull()

        assertTrue(error is ChecksumInvalidoException)
        assertFalse(File(raiz, VOZ.id).exists())
        assertFalse(File(raiz, ".download/${VOZ.id}.tar.bz2.part").exists())
        assertEquals(0, File(raiz, ".import").listFiles()?.size ?: 0)
    }

    private fun fuenteGitHub(sha256: String, sizeBytes: Long) = FuenteDeVoz(
        origen = OrigenDeVoz.GITHUB_TARBZ2,
        url = "https://github.com/k2-fsa/sherpa-onnx/releases/download/tts-models/" +
            "vits-piper-${VOZ.id}.tar.bz2",
        sha256 = sha256,
        sizeBytes = sizeBytes,
    )

    private fun tarBz2(vararg entradas: Pair<String, ByteArray>): ByteArray {
        val salida = ByteArrayOutputStream()
        BZip2CompressorOutputStream(salida).use { comprimido ->
            TarArchiveOutputStream(comprimido).use { tar ->
                entradas.forEach { (ruta, bytes) ->
                    tar.putArchiveEntry(
                        TarArchiveEntry(ruta).apply { size = bytes.size.toLong() },
                    )
                    tar.write(bytes)
                    tar.closeArchiveEntry()
                }
            }
        }
        return salida.toByteArray()
    }

    private fun sha256De(bytes: ByteArray): String =
        MessageDigest.getInstance("SHA-256").digest(bytes)
            .joinToString("") { "%02x".format(it) }

    /** [DescargadorHttp] de memoria: sirve bytes y registra peticiones. */
    private class RedDeMemoria(
        private val respuestas: Map<String, ByteArray>,
    ) : DescargadorHttp {

        override suspend fun descargar(
            url: String,
            destino: File,
            onProgress: (Long, Long) -> Unit,
        ): RespuestaDeDescarga {
            val bytes = respuestas[url] ?: throw ErrorHttp(404, url)
            destino.parentFile?.mkdirs()
            destino.writeBytes(bytes)
            onProgress(bytes.size.toLong(), bytes.size.toLong())
            return RespuestaDeDescarga(
                codigoHttp = 200,
                bytesTotales = bytes.size.toLong(),
                reanudada = false,
            )
        }

        override suspend fun getTexto(url: String): String =
            (respuestas[url] ?: throw ErrorHttp(404, url)).toString(Charsets.UTF_8)
    }

    private companion object {
        val VOZ = VozRemota(
            id = "es_ES-davefx-medium",
            nombre = "DaveFX · medium",
            idioma = "es-ES",
            speakerId = null,
            sizeBytes = 2048,
            muestras = emptyList(),
            fuentes = emptyList(),
        )
    }
}
