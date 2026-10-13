package android.net

import android.os.Parcel

/**
 * `Uri` de mentira para los tests JVM: `android.net.Uri` no expone constructor
 * (es de paquete) y en el jar simulado `parse`/`EMPTY` no funcionan, así que el
 * único doble posible se declara dentro de `android.net`.
 *
 * Sólo se usa como valor opaco que los dobles ignoran: los métodos delegables
 * lanzan y [toString] devuelve el texto dado.
 */
class UriDePrueba(private val texto: String = "content://arbol") : Uri() {

    override fun buildUpon(): Uri.Builder = error("UriDePrueba no construye")

    override fun describeContents(): Int = 0

    override fun writeToParcel(destino: Parcel, flags: Int) = Unit

    override fun getAuthority(): String? = null

    override fun getEncodedAuthority(): String? = null

    override fun getEncodedFragment(): String? = null

    override fun getEncodedPath(): String? = null

    override fun getEncodedQuery(): String? = null

    override fun getEncodedSchemeSpecificPart(): String? = null

    override fun getEncodedUserInfo(): String? = null

    override fun getFragment(): String? = null

    override fun getHost(): String? = null

    override fun getLastPathSegment(): String? = null

    override fun getPath(): String? = null

    override fun getPathSegments(): List<String> = emptyList()

    override fun getPort(): Int = -1

    override fun getQuery(): String? = null

    override fun getScheme(): String? = "content"

    override fun getSchemeSpecificPart(): String? = null

    override fun getUserInfo(): String? = null

    override fun isHierarchical(): Boolean = true

    override fun isRelative(): Boolean = false

    override fun toString(): String = texto
}
