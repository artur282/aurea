package com.artur282.audilibros.biblioteca

import android.net.Uri
import androidx.documentfile.provider.DocumentFile
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Contrato de [ListadorDeCarpetaDocumentFile] y [CarpetaScanner] sobre un árbol
 * real en `getExternalFilesDir`: se ejercita `DocumentFile.listFiles()` —el
 * mismo API que usa el árbol SAF— con `DocumentFile.fromFile`, porque un árbol
 * `content://` exigiría un `DocumentsProvider` que el test no puede registrar.
 *
 * Escrito, no ejecutado en esta tarea (la oleada final corre los instrumentados).
 */
@RunWith(AndroidJUnit4::class)
class CarpetaScannerDocumentFileTest {

    private lateinit var raiz: File

    @Before
    fun crearArbolReal() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        raiz = File(context.getExternalFilesDir(null), CARPETA).apply {
            deleteRecursively()
            mkdirs()
        }
        escribir("suelto.epub")
        escribir("ARRIBA.PDF")
        escribir("notas.txt")
        escribir(".oculto.epub")
        escribir("sub/novela.EPUB")
        File(raiz, "sub/vacia").mkdirs()
    }

    @Test
    fun elListadorDeDocumentFileVeHijosYDirectorios() {
        val entradas = listador().entradasDe(Uri.fromFile(raiz).toString())

        assertEquals(
            setOf("suelto.epub", "ARRIBA.PDF", "notas.txt", ".oculto.epub", "sub"),
            entradas.map { it.nombre }.toSet(),
        )
        assertTrue(entradas.first { it.nombre == "sub" }.esDirectorio)
        assertTrue(entradas.filter { it.nombre != "sub" }.none { it.esDirectorio })
    }

    @Test
    fun elBarridoDelArbolRealSoloDevuelveEpubYPdfVisibles() {
        val documentos = CarpetaScanner.documentosDe(
            raiz = Uri.fromFile(raiz).toString(),
            listar = listador(),
        )

        assertEquals(
            setOf("suelto.epub", "ARRIBA.PDF", "novela.EPUB"),
            documentos.map { it.nombre }.toSet(),
        )
    }

    private fun listador(): ListadorDeCarpetaDocumentFile {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        return ListadorDeCarpetaDocumentFile(context) { ruta ->
            DocumentFile.fromFile(File(Uri.parse(ruta).path!!))
        }
    }

    private fun escribir(ruta: String) {
        File(raiz, ruta).apply {
            parentFile?.mkdirs()
            writeBytes(byteArrayOf(1, 2, 3))
        }
    }

    private companion object {
        const val CARPETA = "carpeta-scanner-test"
    }
}
