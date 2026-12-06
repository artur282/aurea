package com.artur282.aurea.core.update

import com.artur282.aurea.core.json.JsonLigero
import com.artur282.aurea.core.json.JsonValor
import com.artur282.aurea.core.json.comoLista
import com.artur282.aurea.core.json.comoLargo
import com.artur282.aurea.core.json.comoObjeto
import com.artur282.aurea.core.json.comoTexto

/** Asset descargable de una release; [sha256] llega en el campo `digest` si existe. */
data class AssetDeRelease(
    val nombre: String,
    val url: String,
    val bytes: Long,
    val sha256: String?,
)

/** Release de GitHub ya normalizada para el actualizador de la app. */
data class ReleaseDeGitHub(
    val tag: String,
    val nombre: String,
    val notas: String,
    val apk: AssetDeRelease?,
)

/**
 * Decodifica la respuesta de `/repos/artur282/aurea/releases/latest` usando el
 * JSON ligero de :core. Elige el APK del release (prefiere arm64) y descarta
 * assets sin URL. Es puro para poder testearlo sin red.
 */
object ReleaseGitHubJson {

    fun parse(json: String): ReleaseDeGitHub? {
        val raiz = runCatching { JsonLigero.parse(json) }.getOrNull()?.comoObjeto()
            ?: return null
        val tag = raiz["tag_name"].comoTexto()?.trim()?.takeIf { it.isNotEmpty() }
            ?: return null
        val apk = raiz["assets"].comoLista()
            .mapNotNull { it.comoObjeto() }
            .mapNotNull { asset -> assetDe(asset) }
            .filter { it.nombre.endsWith(".apk", ignoreCase = true) }
            .maxByOrNull { if (it.nombre.contains("arm64", ignoreCase = true)) 1 else 0 }
        return ReleaseDeGitHub(
            tag = tag,
            nombre = raiz["name"].comoTexto()?.trim()?.takeIf { it.isNotEmpty() } ?: tag,
            notas = raiz["body"].comoTexto().orEmpty(),
            apk = apk,
        )
    }

    private fun assetDe(asset: JsonValor.Objeto): AssetDeRelease? {
        val nombre = asset["name"].comoTexto()?.trim()?.takeIf { it.isNotEmpty() } ?: return null
        val url = asset["browser_download_url"].comoTexto()?.trim()
            ?.takeIf { it.startsWith("https://") } ?: return null
        val bytes = asset["size"].comoLargo() ?: 0L
        val digest = asset["digest"].comoTexto()
            ?.removePrefix("sha256:")
            ?.takeIf { it.length == 64 }
        return AssetDeRelease(nombre = nombre, url = url, bytes = bytes, sha256 = digest)
    }
}
