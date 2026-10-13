package com.artur282.audilibros.descargas

import android.net.Uri
import android.net.UriDePrueba
import com.artur282.audilibros.almacenamiento.BibliotecaPublica
import com.artur282.audilibros.biblioteca.ImportFailure
import com.artur282.audilibros.biblioteca.ImportReport
import com.artur282.audilibros.biblioteca.ImportedDocument
import com.artur282.audilibros.core.online.LibroGutendex
import com.artur282.audilibros.red.DescargadorHttp
import com.artur282.audilibros.red.EspacioEnDisco
import com.artur282.audilibros.red.EspacioInsuficienteException
import com.artur282.audilibros.red.RespuestaDeDescarga
import java.io.File
import java.io.IOException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

/**
 * Contrato de [BookDownloader] con un `DescargadorHttp` falso: usa la URL del
 * EPUB, reanuda con `.part`, verifica tamaño, copia a `Download/Audilibros/` y
 * auto-alta con `BookImporter`; un libro sin EPUB no toca la red y un fallo de
 * importación se propaga.
 */
class BookDownloaderTest {

    @get:Rule
    val temporal = TemporaryFolder()

    private val libro = LibroGutendex(
        id = 2000,
        titulo = "Don Quijote de la Mancha",
        autores = listOf("Miguel de Cervantes Saavedra"),
        temas = listOf("Novela"),
        idiomas = listOf("es"),
        descargas = 45678,
        epubUrl = "https://www.gutenberg.org/ebooks/2000.epub3.images",
        htmlUrl = null,
        txtUrl = null,
    )

    @Test
    fun `publica las fases descargando e importando`() = runTest {
        val contenido = "contenido epub ".toByteArray()
        val http = FakeDescargador(contenido)
        val importador = FakeImportador(ImportReport(listOf("Don Quijote"), emptyList(), emptyList()))
        val downloader = downloader(http, importador, FakeBibliotecaPublica())

        val progresos = mutableListOf<ProgresoDeDescarga>()

        downloader.descargar(libro) { progreso -> progresos += progreso }

        assertEquals(
            listOf(FaseDeDescarga.DESCARGANDO, FaseDeDescarga.IMPORTANDO),
            progresos.map { it.fase },
        )
        assertEquals("Don Quijote de la Mancha", progresos.first().titulo)
        assertEquals(contenido.size.toLong(), progresos.last().bytes)
        assertTrue(progresos.last().hayTotal)
    }

    @Test
    fun `usa la url del epub e importa con la copia publica`() = runTest {
        val contenido = "contenido epub ".toByteArray()
        val http = FakeDescargador(contenido)
        val importador = FakeImportador(ImportReport(listOf("Don Quijote"), emptyList(), emptyList()))
        val publica = FakeBibliotecaPublica()
        val downloader = downloader(http, importador, publica)

        val resultado = downloader.descargar(libro) { _ -> }

        assertEquals(listOf(libro.epubUrl), http.urls)
        assertEquals(EstadoDeDescarga.IMPORTADO, resultado.estado)
        assertTrue(resultado.copiaPublica)
        assertEquals(
            "Don Quijote de la Mancha - Miguel de Cervantes Saavedra.epub",
            resultado.nombreFichero,
        )
        assertTrue(File(resultado.rutaLocal).isFile)
        assertFalse(File("${resultado.rutaLocal}.part").exists())
        assertEquals(1, importador.documentos.size)
        assertEquals(
            "Don Quijote de la Mancha - Miguel de Cervantes Saavedra.epub",
            importador.documentos.first().name,
        )
        assertArrayEquals(contenido, importador.documentos.first().bytes)
        assertEquals(1, publica.guardados.size)
        assertEquals("application/epub+zip", publica.guardados.first().second)
    }

    @Test
    fun `un duplicado conservado se informa como tal`() = runTest {
        val contenido = "contenido epub ".toByteArray()
        val http = FakeDescargador(contenido)
        val importador = FakeImportador(ImportReport(emptyList(), listOf("Don Quijote"), emptyList()))
        val downloader = downloader(http, importador, FakeBibliotecaPublica())

        val resultado = downloader.descargar(libro) { _ -> }

        assertEquals(EstadoDeDescarga.DUPLICADO, resultado.estado)
        assertTrue(resultado.copiaPublica)
    }

    @Test
    fun `una copia publica fallida no impide el alta en la biblioteca`() = runTest {
        val contenido = "contenido epub ".toByteArray()
        val http = FakeDescargador(contenido)
        val importador = FakeImportador(ImportReport(listOf("Don Quijote"), emptyList(), emptyList()))
        val publica = FakeBibliotecaPublica(resultado = null)
        val downloader = downloader(http, importador, publica)

        val resultado = downloader.descargar(libro) { _ -> }

        assertEquals(EstadoDeDescarga.IMPORTADO, resultado.estado)
        assertFalse(resultado.copiaPublica)
        assertEquals(1, importador.documentos.size)
    }

    @Test
    fun `un tamano que no coincide con el declarado falla sin importar`() = runTest {
        val contenido = "corto".toByteArray()
        val http = FakeDescargador(contenido, bytesTotales = 9_999_999)
        val importador = FakeImportador(ImportReport(listOf("x"), emptyList(), emptyList()))
        val downloader = downloader(http, importador, FakeBibliotecaPublica())

        val error = runCatching { downloader.descargar(libro) { _ -> } }.exceptionOrNull()

        assertTrue(error is IOException)
        assertTrue(error!!.message.orEmpty().contains("no coincide"))
        assertEquals(emptyList<ImportedDocument>(), importador.documentos)
        assertTrue("La copia corrupta se descarta", sinFicherosDeLibro())
    }

    @Test
    fun `sin espacio en disco no se importa ni se copia`() = runTest {
        val contenido = "contenido epub ".toByteArray()
        val http = FakeDescargador(contenido)
        val importador = FakeImportador(ImportReport(listOf("x"), emptyList(), emptyList()))
        val publica = FakeBibliotecaPublica()
        val downloader = downloader(
            http = http,
            importador = importador,
            publica = publica,
            espacio = EspacioEnDisco { 0L },
        )

        val error = runCatching { downloader.descargar(libro) { _ -> } }.exceptionOrNull()

        assertTrue(error is EspacioInsuficienteException)
        assertEquals(emptyList<ImportedDocument>(), importador.documentos)
        assertTrue(publica.guardados.isEmpty())
    }

    @Test
    fun `cancelar deja el part y el siguiente intento reanuda`() = runTest {
        val contenido = ("epub ".repeat(64)).toByteArray()
        val http = FakeDescargador(contenido)
        http.cancelarEnElPrimerIntento = true
        val importador = FakeImportador(ImportReport(listOf("x"), emptyList(), emptyList()))
        val downloader = downloader(http, importador, FakeBibliotecaPublica())

        val cancelada = runCatching { downloader.descargar(libro) { _ -> } }.exceptionOrNull()
        assertTrue(cancelada is CancellationException)
        assertTrue("El .part queda reanudable", parcialDelLibro().isFile)
        assertEquals(0, importador.documentos.size)

        val resultado = downloader.descargar(libro) { _ -> }

        assertEquals(EstadoDeDescarga.IMPORTADO, resultado.estado)
        assertFalse(parcialDelLibro().exists())
        assertArrayEquals(contenido, importador.documentos.first().bytes)
    }

    @Test
    fun `un libro sin epub falla sin tocar la red`() = runTest {
        val http = FakeDescargador("nada".toByteArray())
        val downloader = downloader(
            http,
            FakeImportador(ImportReport(emptyList(), emptyList(), emptyList())),
            FakeBibliotecaPublica(),
        )

        val error = runCatching {
            downloader.descargar(libro.copy(epubUrl = null)) { _ -> }
        }.exceptionOrNull()

        assertTrue(error is SinEpubException)
        assertEquals("Este libro no ofrece EPUB", error!!.message)
        assertEquals(0, http.descargas)
    }

    @Test
    fun `un fallo de importacion se propaga con su motivo`() = runTest {
        val contenido = "contenido epub ".toByteArray()
        val http = FakeDescargador(contenido)
        val importador = FakeImportador(
            ImportReport(emptyList(), emptyList(), listOf(ImportFailure("x", "EPUB roto"))),
        )
        val downloader = downloader(http, importador, FakeBibliotecaPublica())

        val error = runCatching { downloader.descargar(libro) { _ -> } }.exceptionOrNull()

        assertEquals("EPUB roto", error?.message)
    }

    private fun parcialDelLibro() = File(descargasDelLibro(), "$ID_LIBRO.epub.part")

    private fun sinFicherosDeLibro(): Boolean =
        temporal.root.walkTopDown().none { it.isFile && it.extension == "epub" }

    private fun descargasDelLibro(): File = temporal.root.resolve("descargas")

    private fun downloader(
        http: DescargadorHttp,
        importador: ImportadorDeDescargas,
        publica: BibliotecaPublica,
        espacio: EspacioEnDisco = EspacioEnDisco { Long.MAX_VALUE },
    ) = BookDownloader(
        http = http,
        importer = importador,
        publica = publica,
        descargasDir = temporal.newFolder("descargas"),
        espacio = espacio,
    )

    private class FakeDescargador(
        private val contenido: ByteArray,
        private val bytesTotales: Long = contenido.size.toLong(),
    ) : DescargadorHttp {

        var descargas = 0
        var cancelarEnElPrimerIntento = false
        val urls = mutableListOf<String>()

        override suspend fun descargar(
            url: String,
            destino: File,
            onProgress: (Long, Long) -> Unit,
        ): RespuestaDeDescarga {
            descargas++
            urls += url
            destino.parentFile?.mkdirs()
            if (cancelarEnElPrimerIntento && descargas == 1) {
                val mitad = contenido.copyOfRange(0, contenido.size / 2)
                destino.writeBytes(mitad)
                onProgress(mitad.size.toLong(), contenido.size.toLong())
                throw CancellationException("descarga cancelada")
            }
            destino.writeBytes(contenido)
            onProgress(contenido.size.toLong(), contenido.size.toLong())
            return RespuestaDeDescarga(200, bytesTotales, descargas > 1 && cancelarEnElPrimerIntento)
        }

        override suspend fun getTexto(url: String): String =
            error("El downloader no pide texto")
    }

    private class FakeImportador(private val informe: ImportReport) : ImportadorDeDescargas {

        val documentos = mutableListOf<ImportedDocument>()

        override suspend fun importar(documento: ImportedDocument): ImportReport {
            documentos += documento
            return informe
        }
    }

    private class FakeBibliotecaPublica(
        private val resultado: Uri? = UriDePrueba("content://media/external/downloads/1"),
    ) : BibliotecaPublica {

        val guardados = mutableListOf<Triple<String, String, ByteArray>>()

        override suspend fun guardar(nombre: String, mime: String, bytes: ByteArray): Uri? {
            guardados += Triple(nombre, mime, bytes)
            return resultado
        }
    }

    private companion object {
        const val ID_LIBRO = 2000L
    }
}
