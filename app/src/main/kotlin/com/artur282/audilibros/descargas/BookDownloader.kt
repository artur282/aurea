package com.artur282.audilibros.descargas

import com.artur282.audilibros.almacenamiento.BibliotecaPublica
import com.artur282.audilibros.biblioteca.ImportReport
import com.artur282.audilibros.biblioteca.ImportedDocument
import com.artur282.audilibros.core.online.LibroGutendex
import com.artur282.audilibros.red.DescargadorHttp
import com.artur282.audilibros.red.EspacioEnDisco
import com.artur282.audilibros.red.EspacioEnDiscoStatFs
import com.artur282.audilibros.red.EspacioInsuficienteException
import java.io.File
import java.io.IOException
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import kotlinx.coroutines.CancellationException

/** Cómo acabó la descarga, para que el ViewModel elija el informe honesto. */
enum class EstadoDeDescarga {
    /** Alta nueva en la biblioteca. */
    IMPORTADO,

    /** El SHA-256 ya estaba en la biblioteca. */
    DUPLICADO,
}

/** Resultado de descargar un EPUB de dominio público. */
data class ResultadoDeDescarga(
    val titulo: String,
    val nombreFichero: String,
    val rutaLocal: String,
    val estado: EstadoDeDescarga,
    val copiaPublica: Boolean,
)

/** El libro no ofrece EPUB: no hay nada que descargar (la UI lo pinta «sin EPUB»). */
class SinEpubException : IOException("Este libro no ofrece EPUB")

/** Fase visible de la descarga: bajar bytes o importar. */
enum class FaseDeDescarga {
    /** Descargando el EPUB, con reanudación por `Range`. */
    DESCARGANDO,

    /** Verificado: copiando a `Download/Audilibros` e importando. */
    IMPORTANDO,
}

/** Progreso de la descarga en curso, en bytes (`totalBytes = -1` si se ignora). */
data class ProgresoDeDescarga(
    val titulo: String,
    val fase: FaseDeDescarga,
    val bytes: Long,
    val totalBytes: Long,
) {
    /** El servidor declaró un tamaño: la barra puede ser determinada. */
    val hayTotal: Boolean get() = totalBytes > 0
}

/** Importa bytes ya descargados; en producción lo implementa `BookImporter`. */
fun interface ImportadorDeDescargas {
    suspend fun importar(documento: ImportedDocument): ImportReport
}

/**
 * Puerta de descarga que consume el ViewModel; en tests se dobla. [onProgreso]
 * publica el avance del EPUB ([FaseDeDescarga.DESCARGANDO]) y la transición a
 * la importación ([FaseDeDescarga.IMPORTANDO]), sin anuncios sintéticos que
 * dupliquen el primer avance.
 */
fun interface DescargadorDeLibros {
    suspend fun descargar(
        libro: LibroGutendex,
        onProgreso: (ProgresoDeDescarga) -> Unit,
    ): ResultadoDeDescarga
}

/**
 * Descarga del EPUB que publica Gutenberg, con reanudación, comprobaciones de
 * integridad, copia pública y auto-alta en la biblioteca:
 *
 * 1. Usa la URL directa que dio Gutendex (`formats["application/epub+zip"]`),
 *    sin resolver ediciones.
 * 2. Descarga a `filesDir/descargas/<id>.epub.part` (el `.part` se conserva si
 *    se cancela; el siguiente intento reanuda por `Range`).
 * 3. Comprueba que el fichero no esté vacío y que su tamaño coincida con el
 *    declarado por el servidor (si lo declaró).
 * 4. Escribe la copia pública en `Download/Audilibros/` con MediaStore y
 *    comprueba que quede espacio para copia e importación.
 * 5. Da de alta el EPUB en la biblioteca con `BookImporter` (SHA-256 para
 *    duplicados).
 */
class BookDownloader(
    private val http: DescargadorHttp,
    private val importer: ImportadorDeDescargas,
    private val publica: BibliotecaPublica,
    private val descargasDir: File,
    private val espacio: EspacioEnDisco = EspacioEnDiscoStatFs(),
) : DescargadorDeLibros {

    override suspend fun descargar(
        libro: LibroGutendex,
        onProgreso: (ProgresoDeDescarga) -> Unit,
    ): ResultadoDeDescarga {
        val url = libro.epubUrl ?: throw SinEpubException()
        val parcial = File(descargasDir, "${libro.id}.epub.part")
        val local = File(descargasDir, "${libro.id}.epub")

        descargasDir.mkdirs()
        val respuesta = http.descargar(url, parcial) { bytes, total ->
            onProgreso(ProgresoDeDescarga(libro.titulo, FaseDeDescarga.DESCARGANDO, bytes, total))
        }
        moverSiHaceFalta(parcial, local)
        val bytes = local.readBytes()
        verificarIntegridad(respuesta.bytesTotales, bytes.size.toLong(), local)
        exigirEspacio(bytes.size.toLong() * 2, descargasDir)

        onProgreso(
            ProgresoDeDescarga(
                libro.titulo,
                FaseDeDescarga.IMPORTANDO,
                bytes.size.toLong(),
                bytes.size.toLong(),
            ),
        )
        val nombrePublico = "${tituloParaFichero(libro)}.epub"
        val copiaPublica = copiarAlAlmacenPublico(nombrePublico, bytes)
        return ResultadoDeDescarga(
            titulo = libro.titulo,
            nombreFichero = nombrePublico,
            rutaLocal = local.absolutePath,
            estado = importar(nombrePublico, bytes),
            copiaPublica = copiaPublica,
        )
    }

    private suspend fun importar(nombre: String, bytes: ByteArray): EstadoDeDescarga {
        val informe = importer.importar(ImportedDocument(name = nombre, bytes = bytes))
        return when {
            informe.imported.isNotEmpty() -> EstadoDeDescarga.IMPORTADO
            informe.duplicates.isNotEmpty() -> EstadoDeDescarga.DUPLICADO
            else -> throw IOException(
                informe.failed.firstOrNull()?.reason
                    ?: "La importación no añadió «$nombre» a la biblioteca",
            )
        }
    }

    private suspend fun copiarAlAlmacenPublico(nombre: String, bytes: ByteArray): Boolean = try {
        publica.guardar(nombre, MIME_EPUB, bytes) != null
    } catch (cancelada: CancellationException) {
        throw cancelada
    } catch (error: Exception) {
        false
    }

    private fun moverSiHaceFalta(parcial: File, local: File) {
        if (!parcial.isFile) return
        Files.move(
            parcial.toPath(),
            local.toPath(),
            StandardCopyOption.REPLACE_EXISTING,
        )
    }

    private fun verificarIntegridad(
        tamanoDeclarado: Long,
        tamanoReal: Long,
        local: File,
    ) {
        if (tamanoReal == 0L || (tamanoDeclarado > 0 && tamanoReal != tamanoDeclarado)) {
            local.delete()
            val detalle = if (tamanoDeclarado > 0) {
                "$tamanoReal de $tamanoDeclarado bytes"
            } else {
                "vacía"
            }
            throw IOException("La descarga no coincide con el tamaño publicado: $detalle")
        }
    }

    /**
     * Comprueba que queden bytes para la importación y la copia pública: el
     * doble de lo descargado. Gutenberg no publica tamaño antes de descargar,
     * así que la comprobación es posterior; un `StatFs` que falle no bloquea
     * (0 se trata como libre).
     */
    private fun exigirEspacio(necesarios: Long, destino: File) {
        if (necesarios <= 0) return
        val libres = espacio.libreEn(destino)
        if (libres in 0 until necesarios) {
            throw EspacioInsuficienteException(necesarios, libres)
        }
    }

    /** Nombre legible para la copia pública y la importación: «Título - Autor». */
    private fun tituloParaFichero(libro: LibroGutendex): String {
        val titulo = libro.titulo.trim().ifEmpty { libro.id.toString() }
        val autor = libro.autores.firstOrNull()?.trim()?.takeIf { it.isNotEmpty() }
        return listOfNotNull(titulo, autor).joinToString(" - ")
    }

    private companion object {
        const val MIME_EPUB = "application/epub+zip"
    }
}
