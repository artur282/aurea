package com.artur282.aurea.voz.descarga

import com.artur282.aurea.core.online.HuggingFaceTreeJson
import com.artur282.aurea.red.DescargadorHttp
import com.artur282.aurea.red.EspacioEnDisco
import com.artur282.aurea.red.EspacioEnDiscoStatFs
import com.artur282.aurea.red.EspacioInsuficienteException
import com.artur282.aurea.voz.catalogo.FuenteDeVoz
import com.artur282.aurea.voz.catalogo.OrigenDeVoz
import com.artur282.aurea.voz.catalogo.VozRemota
import com.artur282.aurea.voz.isSafePathSegment
import com.artur282.aurea.voz.replaceDirectory
import java.io.BufferedInputStream
import java.io.File
import java.io.FileInputStream
import java.io.IOException
import java.security.MessageDigest
import java.util.UUID
import kotlin.coroutines.coroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.apache.commons.compress.archivers.tar.TarArchiveInputStream
import org.apache.commons.compress.compressors.bzip2.BZip2CompressorInputStream

/** El contenido descargado no coincide con el checksum publicado. */
class ChecksumInvalidoException(archivo: String) :
    IOException("La descarga de «$archivo» llegó corrupta; se descartó")

/**
 * [DescargadorDeVoces] real sobre [DescargadorHttp].
 *
 * **GitHub** (`GITHUB_TARBZ2`): el `.tar.bz2` se descarga reanudable a
 * `voices/.download/<id>.tar.bz2.part`, se verifica su sha256 (el `digest` del
 * asset) y sólo entonces se extrae. Un `.part` completo y válido se salta la
 * red; uno corrupto se borra para no reanudar basura.
 *
 * **Hugging Face** (`HUGGINGFACE_ARCHIVOS`): se pide el árbol recursivo (una
 * petición), se descarga cada fichero a su ruta relativa —`espeak-ng-data/`
 * incluido— y se comprueba `lfs.oid` (sha256) cuando existe; los ficheros
 * pequeños sólo se validan por tamaño.
 *
 * **Instalación atómica:** todo se escribe en `voices/.import/tmp-<uuid>/` y
 * al terminar se intercambia por `voices/<id>` con [replaceDirectory], el
 * mismo rename atómico de la importación SAF. Cancelar o fallar borra el
 * staging: nunca queda una voz a medias. El `.part` de GitHub se conserva en
 * cancelaciones (reanudable) y se descarta si el checksum no cuadra.
 */
/** Serializa las descargas: la automática y la manual no deben compartir .part. */
private val descargaMutex = Mutex()

class DescargadorDeVocesHttp(
    private val red: DescargadorHttp,
    private val voicesRoot: File,
    private val espacio: EspacioEnDisco = EspacioEnDiscoStatFs(),
) : DescargadorDeVoces {

    override suspend fun descargar(
        voz: VozRemota,
        fuente: FuenteDeVoz,
        onProgress: (ProgresoDeDescarga) -> Unit,
    ): File = descargaMutex.withLock {
        val staging = crearStaging()
        try {
            when (fuente.origen) {
                OrigenDeVoz.GITHUB_TARBZ2 -> descargarTarball(voz, fuente, staging, onProgress)
                OrigenDeVoz.HUGGINGFACE_ARCHIVOS ->
                    descargarRepositorio(voz, fuente, staging, onProgress)
            }
            val destino = File(voicesRoot, voz.packageId)
            replaceDirectory(staging, destino)
            return destino
        } finally {
            if (staging.exists()) staging.deleteRecursively()
        }
    }

    private suspend fun descargarTarball(
        voz: VozRemota,
        fuente: FuenteDeVoz,
        staging: File,
        onProgress: (ProgresoDeDescarga) -> Unit,
    ) {
        val parte = File(File(voicesRoot, DESCARGAS_DIR), "${voz.packageId}.tar.bz2.part")
        if (!verificaSha256(parte, fuente.sha256)) {
            exigirEspacio(fuente.sizeBytes)
            parte.parentFile?.mkdirs()
            red.descargar(fuente.url, parte) { bytes, total ->
                onProgress(
                    progreso(
                        voz, fuente, FaseDeDescarga.DESCARGANDO,
                        bytes, total.takeIf { it > 0 } ?: fuente.sizeBytes, 0, 1,
                    ),
                )
            }
            onProgress(
                progreso(
                    voz, fuente, FaseDeDescarga.VERIFICANDO,
                    parte.length(), parte.length(), 0, 1,
                ),
            )
            if (!verificaSha256(parte, fuente.sha256)) {
                parte.delete()
                throw ChecksumInvalidoException(voz.nombre)
            }
        }
        onProgress(progreso(voz, fuente, FaseDeDescarga.EXTRAYENDO, 0, -1, 0, 0))
        extraerTarball(parte, staging) { archivos, bytes ->
            onProgress(progreso(voz, fuente, FaseDeDescarga.EXTRAYENDO, bytes, -1, archivos, 0))
        }
        parte.delete()
    }

    private suspend fun descargarRepositorio(
        voz: VozRemota,
        fuente: FuenteDeVoz,
        staging: File,
        onProgress: (ProgresoDeDescarga) -> Unit,
    ) {
        val archivos = HuggingFaceTreeJson.archivos(red.getTexto(urlDelArbol(fuente.url)))
        if (archivos.isEmpty()) {
            throw IOException("El repositorio de la voz no publica ficheros: ${fuente.url}")
        }
        val total = archivos.sumOf { it.sizeBytes }
        exigirEspacio(total)
        var hechos = 0
        var bytes = 0L
        archivos.forEach { archivo ->
            coroutineContext.ensureActive()
            exigirRutaSegura(archivo.ruta)
            val destino = File(staging, archivo.ruta)
            destino.parentFile?.mkdirs()
            red.descargar(urlDelArchivo(fuente.url, archivo.ruta), destino) { descargados, _ ->
                onProgress(
                    progreso(
                        voz, fuente, FaseDeDescarga.DESCARGANDO,
                        bytes + descargados, total, hechos, archivos.size,
                    ),
                )
            }
            if (destino.length() != archivo.sizeBytes) {
                throw IOException("Tamaño inesperado al descargar «${archivo.ruta}»")
            }
            if (archivo.sha256 != null && sha256De(destino) != archivo.sha256) {
                throw ChecksumInvalidoException(archivo.ruta)
            }
            hechos++
            bytes += archivo.sizeBytes
            onProgress(
                progreso(
                    voz, fuente, FaseDeDescarga.DESCARGANDO,
                    bytes, total, hechos, archivos.size,
                ),
            )
        }
    }

    private suspend fun extraerTarball(
        tarBz2: File,
        staging: File,
        onEntry: (archivos: Int, bytes: Long) -> Unit,
    ) {
        var archivos = 0
        var bytes = 0L
        BZip2CompressorInputStream(BufferedInputStream(FileInputStream(tarBz2))).use { comprimido ->
            TarArchiveInputStream(comprimido).use { tar ->
                val primera = tar.nextEntry
                val raiz = raizDelTarball(primera?.name)
                var entrada = primera
                while (entrada != null) {
                    coroutineContext.ensureActive()
                    val relativa = sinRaiz(entrada.name, raiz)
                    if (relativa.isNotBlank()) {
                        exigirRutaSegura(relativa)
                        val destino = File(staging, relativa)
                        if (entrada.isDirectory) {
                            destino.mkdirs()
                        } else {
                            destino.parentFile?.mkdirs()
                            destino.outputStream().use { salida -> tar.copyTo(salida) }
                            archivos++
                            bytes += entrada.size
                            onEntry(archivos, bytes)
                        }
                    }
                    entrada = tar.nextEntry
                }
            }
        }
    }

    private fun crearStaging(): File {
        val staging = File(
            File(voicesRoot, STAGING_DIR),
            "$STAGING_PREFIX${UUID.randomUUID()}",
        )
        if (!staging.mkdirs()) {
            throw IOException("No se pudo crear el directorio temporal de descarga: $staging")
        }
        return staging
    }

    /**
     * Comprueba que quepan el fichero que se baja y su extracción, con el
     * doble del tamaño publicado como estimación conservadora. Un tamaño
     * desconocido (`<= 0`) no se comprueba.
     */
    private fun exigirEspacio(publicado: Long) {
        if (publicado <= 0) return
        val necesarios = publicado * 2
        val libres = espacio.libreEn(voicesRoot)
        if (libres in 0 until necesarios) {
            throw EspacioInsuficienteException(necesarios, libres)
        }
    }

    private fun progreso(
        voz: VozRemota,
        fuente: FuenteDeVoz,
        fase: FaseDeDescarga,
        bytes: Long,
        totalBytes: Long,
        archivosHechos: Int,
        archivosTotales: Int,
    ): ProgresoDeDescarga = ProgresoDeDescarga(
        vozId = voz.id,
        fuente = fuente.origen,
        fase = fase,
        bytes = bytes,
        totalBytes = totalBytes,
        archivosHechos = archivosHechos,
        archivosTotales = archivosTotales,
    )

    private companion object {
        const val DESCARGAS_DIR = ".download"
        const val STAGING_DIR = ".import"
        const val STAGING_PREFIX = "tmp-"
    }
}

/** Base de los repositorios del mirror de voces en Hugging Face. */
internal const val BASE_HUGGINGFACE = "https://huggingface.co/"

/** URL del árbol recursivo del repositorio [repo], en una sola petición. */
internal fun urlDelArbol(repo: String): String =
    "${BASE_HUGGINGFACE}api/models/${nombreModelo(repo)}/tree/main?recursive=true"

/** URL de descarga directa del fichero [ruta] del repositorio [repo]. */
internal fun urlDelArchivo(repo: String, ruta: String): String =
    "$BASE_HUGGINGFACE${nombreModelo(repo)}/resolve/main/$ruta"

/** sha256 en hexadecimal del fichero [archivo]; para verificar `lfs.oid`. */
internal fun sha256De(archivo: File): String {
    val digest = MessageDigest.getInstance("SHA-256")
    archivo.inputStream().use { entrada ->
        val buffer = ByteArray(BUFFER_BYTES)
        while (true) {
            val leidos = entrada.read(buffer)
            if (leidos == -1) break
            digest.update(buffer, 0, leidos)
        }
    }
    return digest.digest().joinToString("") { "%02x".format(it) }
}

private const val BUFFER_BYTES = 64 * 1024

private fun nombreModelo(repo: String): String = repo.removePrefix(BASE_HUGGINGFACE)

private fun verificaSha256(archivo: File, esperado: String?): Boolean =
    esperado != null && archivo.isFile && sha256De(archivo) == esperado

/**
 * Primer segmento de la primera entrada: el directorio raíz que publica el
 * release (`vits-piper-<id>/`); `null` si el tar no tiene raíz (ficheros
 * sueltos), para no comerse el primer segmento de una ruta legítima.
 */
private fun raizDelTarball(nombre: String?): String? =
    nombre?.substringBefore('/')?.takeIf { nombre.contains('/') }

/** [nombre] sin la raíz del tarball; vacío para la propia entrada raíz. */
private fun sinRaiz(nombre: String, raiz: String?): String =
    when {
        raiz == null -> nombre
        nombre == raiz || nombre == "$raiz/" -> ""
        else -> nombre.removePrefix("$raiz/")
    }

/** Rechaza rutas con segmentos inseguros (`..`, vacíos, separadores anidados). */
private fun exigirRutaSegura(relativa: String) {
    val limpia = relativa.trimEnd('/')
    if (limpia.isBlank() || limpia.split('/').any { !isSafePathSegment(it) }) {
        throw IOException("Ruta no permitida en la descarga: «$relativa»")
    }
}
