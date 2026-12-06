package com.artur282.aurea.actualizaciones

import android.content.Context
import com.artur282.aurea.core.update.ReleaseDeGitHub
import com.artur282.aurea.core.update.ReleaseGitHubJson
import com.artur282.aurea.core.update.VersionAurea
import com.artur282.aurea.red.DescargadorHttp
import java.io.File
import java.security.MessageDigest

/**
 * Chequeo y descarga de la última release de GitHub. La red sólo se usa acá;
 * el APK se guarda en cacheDir y se verifica antes de instalarlo.
 */
class UpdateRepository(
    private val context: Context,
    private val http: DescargadorHttp,
    private val versionActual: String,
    private val apiUrl: String = API_URL,
) {

    suspend fun ultimaRelease(): ReleaseDeGitHub? =
        ReleaseGitHubJson.parse(http.getTexto(apiUrl))

    fun hayActualizacion(release: ReleaseDeGitHub?): Boolean {
        if (release?.apk == null) return false
        return VersionAurea.esMasNueva(versionActual, release.tag)
    }

    suspend fun descargar(
        release: ReleaseDeGitHub,
        onProgress: (bytes: Long, total: Long) -> Unit,
    ): File {
        val asset = release.apk ?: error("La release no publica un APK")
        val carpeta = File(context.cacheDir, "updates/" + tagSeguro(release.tag)).apply { mkdirs() }
        val archivo = File(carpeta, asset.nombre.substringAfterLast('/'))
        if (archivo.isFile && archivo.length() == asset.bytes && verificar(archivo, release)) {
            return archivo
        }
        archivo.delete()
        http.descargar(asset.url, archivo, onProgress)
        if (!verificar(archivo, release)) {
            archivo.delete()
            error("El APK descargado no pasó la verificación")
        }
        return archivo
    }

    fun instalar(apk: File) = ApkInstaller(context).instalar(apk)

    fun abrirAjustesDeInstalacion() = ApkInstaller(context).abrirAjustesDeInstalacion()

    private fun verificar(archivo: File, release: ReleaseDeGitHub): Boolean {
        val asset = release.apk ?: return false
        if (asset.bytes > 0L && archivo.length() != asset.bytes) return false
        val shaEsperado = asset.sha256
        if (shaEsperado != null && sha256(archivo) != shaEsperado.lowercase()) return false
        @Suppress("DEPRECATION")
        val paquete = context.packageManager
            .getPackageArchiveInfo(archivo.absolutePath, 0)
            ?.packageName
        return paquete == context.packageName
    }

    private fun sha256(archivo: File): String {
        val digest = MessageDigest.getInstance("SHA-256")
        archivo.inputStream().use { entrada ->
            val buffer = ByteArray(64 * 1024)
            while (true) {
                val leidos = entrada.read(buffer)
                if (leidos < 0) break
                digest.update(buffer, 0, leidos)
            }
        }
        return digest.digest().joinToString("") { byte -> "%02x".format(byte) }
    }

    private fun tagSeguro(tag: String): String =
        tag.replace(Regex("[^A-Za-z0-9._-]"), "_").ifBlank { "ultima" }

    companion object {
        const val API_URL = "https://api.github.com/repos/artur282/aurea/releases/latest"
    }
}
