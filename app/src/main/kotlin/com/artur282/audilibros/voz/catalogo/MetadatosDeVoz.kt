package com.artur282.audilibros.voz.catalogo

/**
 * Género del hablante. Sólo se etiqueta lo que está establecido (el nombre de
 * la voz, la ficha del modelo); lo demás queda [SIN_DATO], nunca inventado.
 */
enum class GeneroDeVoz(val etiqueta: String) {
    HOMBRE("Hombre"),
    MUJER("Mujer"),
    SIN_DATO("Sin dato"),
}

/**
 * Metadatos que el release no publica pero sí el id oficial del asset
 * (`es_<PAÍS>-<nombre>-<calidad>[-fp16|-int8]`, o `es-<nombre>-<calidad>` sin
 * país). Son funciones puras: la UI y los tests JVM comparten la misma fuente.
 */
object MetadatosDeVoz {

    /**
     * Género establecido por el nombre de la voz. `daniela` es nombre de mujer
     * y `davefx`/`carlfm` de hombre; el resto (incluido el multi-hablante
     * `sharvard`) no tiene género documentado y queda «sin dato».
     */
    private val GENERO_POR_NOMBRE = mapOf(
        "daniela" to GeneroDeVoz.MUJER,
        "davefx" to GeneroDeVoz.HOMBRE,
        "carlfm" to GeneroDeVoz.HOMBRE,
    )

    /** País/acento (`es-ES`, `es-MX`, `es-AR`…) o `null` si el id no lo trae. */
    fun paisDeId(id: String): String? {
        val conPais = id.removePrefix(PREFIJO_LOCALE).takeIf { it != id } ?: return null
        val codigo = conPais.substringBefore('-')
        return "es-$codigo".takeIf { codigo.length == CODIGO_PAIS }
    }

    /** Idioma para mostrar: el país derivado del id o, si no lo trae, «es». */
    fun idiomaDeId(id: String): String = paisDeId(id) ?: IDIOMA_GENERICO

    /** Género curado por nombre; «sin dato» si no está establecido. */
    fun generoDeId(id: String): GeneroDeVoz {
        val nombre = id.removePrefix(PREFIJO_LOCALE)
            .substringAfter('-', missingDelimiterValue = "")
            .substringBefore('-')
        return GENERO_POR_NOMBRE[nombre] ?: GeneroDeVoz.SIN_DATO
    }

    private const val PREFIJO_LOCALE = "es_"
    private const val CODIGO_PAIS = 2
    private const val IDIOMA_GENERICO = "es"
}
