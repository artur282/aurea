package com.artur282.audilibros.voz.descarga

import com.artur282.audilibros.red.DescargadorHttp
import com.artur282.audilibros.red.ErrorHttp
import com.artur282.audilibros.red.EspacioEnDisco
import com.artur282.audilibros.red.EspacioInsuficienteException
import com.artur282.audilibros.red.RespuestaDeDescarga
import com.artur282.audilibros.tts.VoiceFiles
import com.artur282.audilibros.voz.catalogo.FuenteDeVoz
import com.artur282.audilibros.voz.catalogo.OrigenDeVoz
import com.artur282.audilibros.voz.catalogo.VozRemota
import java.io.File
import java.security.MessageDigest
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

/**
 * Pruebas JVM del plan de descarga de [DescargadorDeVocesHttp] con un
 * [DescargadorHttp] falso y un `.tar.bz2` mínimo real (fixture generado con
 * `tarfile` de Python): instalación con el directorio raíz despojado, sha256
 * del asset verificado, checksum inválido descartado, mirror de Hugging Face
 * fichero a fichero con `lfs.oid` y cancelación que limpia el staging.
 */
class DescargadorDeVocesHttpTest {

    @get:Rule
    val temporaryFolder = TemporaryFolder()

    private val voz = VozRemota(
        id = "es_ES-davefx-medium",
        nombre = "DaveFX",
        idioma = "es-ES",
        speakerId = null,
        sizeBytes = FIXTURE_BYTES,
        muestras = emptyList(),
        fuentes = emptyList(),
    )

    private fun fuenteGitHub(sha256: String = FIXTURE_SHA256) = FuenteDeVoz(
        origen = OrigenDeVoz.GITHUB_TARBZ2,
        url = "https://github.com/k2-fsa/sherpa-onnx/releases/download/tts-models/" +
            "vits-piper-${voz.id}.tar.bz2",
        sha256 = sha256,
        sizeBytes = FIXTURE_BYTES,
    )

    private fun fuenteHuggingFace() = FuenteDeVoz(
        origen = OrigenDeVoz.HUGGINGFACE_ARCHIVOS,
        url = "https://huggingface.co/csukuangfj/vits-piper-${voz.id}",
        sha256 = null,
        sizeBytes = 0,
    )

    @Test
    fun `descarga el tarball, verifica el sha256 y despoja el directorio raiz`() = runBlocking {
        val raiz = temporaryFolder.newFolder("voices")
        val red = RedDePrueba(mapOf(fuenteGitHub().url to fixture()))
        val progreso = mutableListOf<ProgresoDeDescarga>()

        val destino = descargador(red, raiz)
            .descargar(voz, fuenteGitHub()) { progreso += it }

        assertEquals(File(raiz, voz.id), destino)
        assertFalse(File(destino, "vits-piper-${voz.id}").exists())
        assertEquals("ONNX-PRUEBA-".repeat(64), File(destino, "${voz.id}.onnx").readText())
        assertEquals("<pad>=0\n<s>=1\n</s>=2\na=3\nb=4\n", File(destino, "tokens.txt").readText())
        assertTrue(File(destino, "voices.bin").isFile)
        assertTrue(File(destino, "espeak-ng-data/datos.bin").isFile)
        assertNotNull(VoiceFiles.configIn(destino))

        assertFalse(File(raiz, ".download/${voz.id}.tar.bz2.part").exists())
        assertEquals(0, File(raiz, ".import").listFiles()?.size ?: 0)
        assertEquals(FaseDeDescarga.DESCARGANDO, progreso.first().fase)
        assertTrue(progreso.any { it.fase == FaseDeDescarga.VERIFICANDO })
        assertEquals(FaseDeDescarga.EXTRAYENDO, progreso.last().fase)
        assertEquals(FIXTURE_BYTES, progreso.first { it.fase == FaseDeDescarga.VERIFICANDO }.bytes)
    }

    @Test
    fun `un part completo y valido no vuelve a pedir la red`() = runBlocking {
        val raiz = temporaryFolder.newFolder("voices")
        val parte = File(raiz, ".download/${voz.id}.tar.bz2.part")
        parte.parentFile?.mkdirs()
        parte.writeBytes(fixture())
        val red = RedDePrueba(emptyMap())

        val destino = descargador(red, raiz).descargar(voz, fuenteGitHub())

        assertEquals(File(raiz, voz.id), destino)
        assertTrue(red.peticiones.isEmpty())
        assertFalse(parte.exists())
    }

    @Test
    fun `un checksum invalido descarta el part y limpia el staging`() = runBlocking {
        val raiz = temporaryFolder.newFolder("voices")
        val red = RedDePrueba(mapOf(fuenteGitHub().url to fixture()))
        val shaInvalido = "0".repeat(64)

        val error = runCatching {
            descargador(red, raiz).descargar(voz, fuenteGitHub(shaInvalido))
        }.exceptionOrNull()

        assertTrue(error is ChecksumInvalidoException)
        assertTrue(error!!.message.orEmpty().contains("corrupta"))
        assertFalse(File(raiz, voz.id).exists())
        assertFalse(File(raiz, ".download/${voz.id}.tar.bz2.part").exists())
        assertEquals(0, File(raiz, ".import").listFiles()?.size ?: 0)
    }

    @Test
    fun `el mirror de hugging face descarga cada fichero y valida su lfs oid`() = runBlocking {
        val raiz = temporaryFolder.newFolder("voices")
        val contenido = mapOf(
            "tokens.txt" to "<pad>=0\n".toByteArray(),
            "voices.bin" to ByteArray(4),
            "${voz.id}.onnx" to ("ONNX-HF".repeat(16)).toByteArray(),
            "espeak-ng-data/lang/es.bin" to ByteArray(5) { it.toByte() },
        )
        val arbol = """
            [
              {"type":"directory","path":"espeak-ng-data","size":0},
              {"type":"file","path":"tokens.txt","size":8},
              {"type":"file","path":"voices.bin","size":4},
              {"type":"file","path":"${voz.id}.onnx","size":${contenido.getValue("${voz.id}.onnx").size},
               "lfs":{"oid":"${sha256De(contenido.getValue("${voz.id}.onnx"))}"}},
              {"type":"file","path":"espeak-ng-data/lang/es.bin","size":5}
            ]
        """.trimIndent()
        val base = "https://huggingface.co/csukuangfj/vits-piper-${voz.id}"
        val red = RedDePrueba(
            mapOf(
                "https://huggingface.co/api/models/csukuangfj/vits-piper-${voz.id}" +
                    "/tree/main?recursive=true" to arbol.toByteArray(),
                "$base/resolve/main/tokens.txt" to contenido.getValue("tokens.txt"),
                "$base/resolve/main/voices.bin" to contenido.getValue("voices.bin"),
                "$base/resolve/main/${voz.id}.onnx" to contenido.getValue("${voz.id}.onnx"),
                "$base/resolve/main/espeak-ng-data/lang/es.bin" to
                    contenido.getValue("espeak-ng-data/lang/es.bin"),
            ),
        )
        val progreso = mutableListOf<ProgresoDeDescarga>()

        val destino = descargador(red, raiz)
            .descargar(voz, fuenteHuggingFace()) { progreso += it }

        assertEquals(File(raiz, voz.id), destino)
        assertEquals("<pad>=0\n", File(destino, "tokens.txt").readText())
        assertTrue(File(destino, "espeak-ng-data/lang/es.bin").isFile)
        assertNotNull(VoiceFiles.configIn(destino))
        assertEquals(4, progreso.last().archivosHechos)
        assertEquals(4, progreso.last().archivosTotales)
        assertEquals(
            contenido.values.sumOf { it.size.toLong() },
            progreso.last().bytes,
        )
        assertEquals(0, File(raiz, ".import").listFiles()?.size ?: 0)
    }

    @Test
    fun `un lfs oid que no cuadra limpia el staging y no instala nada`() = runBlocking {
        val raiz = temporaryFolder.newFolder("voices")
        val base = "https://huggingface.co/csukuangfj/vits-piper-${voz.id}"
        val contenido = ("ONNX-HF".repeat(16)).toByteArray()
        val arbol = """
            [
              {"type":"file","path":"${voz.id}.onnx","size":${contenido.size},
               "lfs":{"oid":"${"f".repeat(64)}"}}
            ]
        """.trimIndent()
        val red = RedDePrueba(
            mapOf(
                "https://huggingface.co/api/models/csukuangfj/vits-piper-${voz.id}" +
                    "/tree/main?recursive=true" to arbol.toByteArray(),
                "$base/resolve/main/${voz.id}.onnx" to contenido,
            ),
        )

        val error = runCatching {
            descargador(red, raiz).descargar(voz, fuenteHuggingFace())
        }.exceptionOrNull()

        assertTrue(error is ChecksumInvalidoException)
        assertFalse(File(raiz, voz.id).exists())
        assertEquals(0, File(raiz, ".import").listFiles()?.size ?: 0)
    }

    @Test
    fun `cancelar conserva el part y limpia el staging`() = runBlocking {
        val raiz = temporaryFolder.newFolder("voices")
        val red = RedDePrueba(
            respuestas = emptyMap(),
            fallarCon = CancellationException("cancelada"),
            bytesParciales = 100,
        )

        val error = runCatching {
            descargador(red, raiz).descargar(voz, fuenteGitHub())
        }.exceptionOrNull()

        assertTrue(error is CancellationException)
        assertFalse(File(raiz, voz.id).exists())
        val parte = File(raiz, ".download/${voz.id}.tar.bz2.part")
        assertEquals(100L, parte.length())
        assertEquals(0, File(raiz, ".import").listFiles()?.size ?: 0)
    }

    @Test
    fun `un arbol vacio no instala una voz a medias`() = runBlocking {
        val raiz = temporaryFolder.newFolder("voices")
        val base = "https://huggingface.co/csukuangfj/vits-piper-${voz.id}"
        val red = RedDePrueba(
            mapOf(
                "https://huggingface.co/api/models/csukuangfj/vits-piper-${voz.id}" +
                    "/tree/main?recursive=true" to "[]".toByteArray(),
                "$base/resolve/main/x" to ByteArray(1),
            ),
        )

        val error = runCatching {
            descargador(red, raiz).descargar(voz, fuenteHuggingFace())
        }.exceptionOrNull()

        assertTrue(error is java.io.IOException)
        assertTrue(error!!.message.orEmpty().contains("no publica ficheros"))
        assertFalse(File(raiz, voz.id).exists())
        assertEquals(0, File(raiz, ".import").listFiles()?.size ?: 0)
    }

    @Test
    fun `sin espacio en disco no se llama a la red`() = runBlocking {
        val raiz = temporaryFolder.newFolder("voices")
        val red = RedDePrueba(mapOf(fuenteGitHub().url to fixture()))

        val error = runCatching {
            descargador(red, raiz, libre = 0).descargar(voz, fuenteGitHub())
        }.exceptionOrNull()

        assertTrue(error is EspacioInsuficienteException)
        assertTrue(red.peticiones.isEmpty())
        assertFalse(File(raiz, voz.id).exists())
        assertEquals(0, File(raiz, ".import").listFiles()?.size ?: 0)
    }

    private fun descargador(
        red: DescargadorHttp,
        raiz: File,
        libre: Long = Long.MAX_VALUE,
    ) = DescargadorDeVocesHttp(red, raiz, EspacioEnDisco { libre })

    private fun fixture(): ByteArray =
        checkNotNull(javaClass.getResourceAsStream("/voz-prueba.tar.bz2"))
            .use { it.readBytes() }

    private fun sha256De(bytes: ByteArray): String =
        MessageDigest.getInstance("SHA-256").digest(bytes)
            .joinToString("") { "%02x".format(it) }

    /** [DescargadorHttp] de memoria: sirve bytes y registra las peticiones. */
    private class RedDePrueba(
        private val respuestas: Map<String, ByteArray>,
        private val fallarCon: Throwable? = null,
        private val bytesParciales: Int = 0,
    ) : DescargadorHttp {

        val peticiones = mutableListOf<String>()

        override suspend fun descargar(
            url: String,
            destino: File,
            onProgress: (Long, Long) -> Unit,
        ): RespuestaDeDescarga {
            peticiones += url
            if (bytesParciales > 0) {
                destino.parentFile?.mkdirs()
                destino.writeBytes(ByteArray(bytesParciales))
            }
            fallarCon?.let { throw it }
            val bytes = respuestas[url] ?: throw ErrorHttp(404, url)
            destino.parentFile?.mkdirs()
            destino.writeBytes(bytes)
            onProgress(bytes.size.toLong(), bytes.size.toLong())
            return RespuestaDeDescarga(codigoHttp = 200, bytesTotales = bytes.size.toLong(), reanudada = false)
        }

        override suspend fun getTexto(url: String): String {
            peticiones += url
            return (respuestas[url] ?: throw ErrorHttp(404, url)).toString(Charsets.UTF_8)
        }
    }

    private companion object {
        const val FIXTURE_BYTES = 314L
        const val FIXTURE_SHA256 =
            "e171f300a9caf61d4f57ce79870f7c34ea722df8a18c506f007d6d74a6b44e57"
    }
}
