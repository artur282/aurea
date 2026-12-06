package com.artur282.aurea.core.update

/**
 * Versión semántica mínima de las releases de Áurea: acepta tags con o sin
 * prefijo `v` y compara major/minor/patch. Un tag sin patch se completa con 0.
 * No modela pre-releases: el repo publica versiones estables.
 */
data class VersionAurea(
    val major: Int,
    val minor: Int,
    val patch: Int,
) : Comparable<VersionAurea> {

    override fun compareTo(other: VersionAurea): Int =
        compareValuesBy(this, other, { it.major }, { it.minor }, { it.patch })

    override fun toString(): String = major.toString() + "." + minor + "." + patch

    companion object {

        private val PATTERN = Regex("""^\s*v?(\d+)(?:\.(\d+))?(?:\.(\d+))?""")

        /** Parsea `v1.4.0`, `1.4` o `1`; devuelve null si no hay dígitos. */
        fun parse(texto: String?): VersionAurea? {
            val match = PATTERN.find(texto ?: return null) ?: return null
            val major = match.groupValues[1].toIntOrNull() ?: return null
            val minor = match.groupValues[2].toIntOrNull() ?: 0
            val patch = match.groupValues[3].toIntOrNull() ?: 0
            return VersionAurea(major, minor, patch)
        }

        /** true si [candidata] es estrictamente posterior a [actual]. */
        fun esMasNueva(actual: String?, candidata: String?): Boolean {
            val versionActual = parse(actual) ?: return false
            val versionCandidata = parse(candidata) ?: return false
            return versionCandidata > versionActual
        }
    }
}
