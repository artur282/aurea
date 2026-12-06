package com.artur282.aurea.voz.catalogo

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
 * (`vits-piper-es_ES-<nombre>-<calidad>[-int8]`, o `es_<PAÍS>-<nombre>-<calidad>`
 * sin el prefijo del tarball). Son funciones puras: la UI y los tests JVM
 * comparten la misma fuente.
 */
object MetadatosDeVoz {

    private const val IDIOMA_GENERICO = "es"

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

    /** Locale español en cualquier posición: admite el prefijo del asset. */
    private val LOCALE_ES = Regex("""(?:^|[-_])es_([A-Z]{2})(?=[-_]|$)""")

    /** `es_XX-<nombre>-`: el nombre es lo que sigue al locale. */
    private val NOMBRE_DE_VOZ = Regex("""(?:^|[-_])es_[A-Z]{2}-([^-\s]+)""")

    /**
     * País/acento (`es-ES`, `es-MX`, `es-AR`…) buscado en cualquier punto del
     * id, para aceptar tanto `es_ES-davefx-medium` como el nombre completo del
     * asset `vits-piper-es_ES-davefx-medium-int8`. Null si el id no lo trae.
     */
    fun paisDeId(id: String): String? =
        LOCALE_ES.find(id)?.let { match -> "es-" + match.groupValues[1] }

    /** Idioma para mostrar: el país derivado del id o, si no lo trae, «es». */
    fun idiomaDeId(id: String): String = paisDeId(id) ?: IDIOMA_GENERICO

    /** Nombre corto del modelo (`davefx`), o null si el id no lo trae. */
    fun nombreDeId(id: String): String? = NOMBRE_DE_VOZ.find(id)?.groupValues?.get(1)

    /** Género curado por nombre; «sin dato» si no está establecido. */
    fun generoDeId(id: String): GeneroDeVoz =
        nombreDeId(id)?.let { nombre -> GENERO_POR_NOMBRE[nombre] } ?: GeneroDeVoz.SIN_DATO
}
