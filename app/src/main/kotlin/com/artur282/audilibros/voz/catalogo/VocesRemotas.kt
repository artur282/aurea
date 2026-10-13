package com.artur282.audilibros.voz.catalogo

/**
 * Una muestra reproducible de la voz: el MP3 del mirror `rhasspy/piper-voices`
 * que se escucha en streaming desde la hoja del catálogo.
 */
data class MuestraDeVoz(
    val titulo: String,
    val url: String,
    val speakerId: Int?,
)

/**
 * De dónde sale el modelo. GitHub publica un `.tar.bz2` con checksum en el
 * asset; Hugging Face publica el repositorio fichero a fichero (con `lfs.oid`
 * por fichero grande) y se usa como alternativa cuando el release falla.
 */
enum class OrigenDeVoz { GITHUB_TARBZ2, HUGGINGFACE_ARCHIVOS }

/**
 * Una fuente de descarga verificable.
 *
 * En [OrigenDeVoz.GITHUB_TARBZ2] la [url] es el `.tar.bz2`, [sha256] el
 * `digest` del asset y [sizeBytes] su tamaño. En
 * [OrigenDeVoz.HUGGINGFACE_ARCHIVOS] la [url] es la base del repositorio
 * (`<base>/api/models/…/tree/main` lista y `<base>/resolve/main/<ruta>`
 * descarga), el checksum va por fichero (`lfs.oid`) y [sha256] es `null`.
 */
data class FuenteDeVoz(
    val origen: OrigenDeVoz,
    val url: String,
    val sha256: String?,
    val sizeBytes: Long,
)

/** Una voz remota del catálogo verificado. */
data class VozRemota(
    val id: String,
    val nombre: String,
    val idioma: String,
    val speakerId: Int?,
    val sizeBytes: Long,
    val muestras: List<MuestraDeVoz>,
    val fuentes: List<FuenteDeVoz>,
    /** País/acento derivado del id (`es-ES`, `es-MX`, `es-AR`…); `null` si no lo trae. */
    val pais: String? = null,
    /** Género curado; «sin dato» mientras el nombre no lo establezca. */
    val genero: GeneroDeVoz = GeneroDeVoz.SIN_DATO,
)

/**
 * Catálogo de voces sherpa-onnx descargables, verificado contra las fuentes
 * oficiales el 2026-09-13: los 25 assets `vits-piper-es*` del release
 * `tts-models` de k2-fsa con su nombre, tamaño y `sha256` (el `digest` que
 * publica `api.github.com/repos/k2-fsa/sherpa-onnx/releases/tags/tts-models`),
 * el total de ficheros de cada mirror `csukuangfj/vits-piper-*` y la
 * existencia de la muestra MP3 en `rhasspy/piper-voices` (HTTP 200
 * `audio/mpeg`).
 *
 * La API no publica `digest` para `es-glados-medium`: su `sha256` se calculó
 * descargando el tarball oficial y hasheándolo. Las variantes `fp16`/`int8`
 * sólo existen como asset de GitHub (el mirror de Hugging Face no las
 * publica) y comparten la muestra de su modelo base —mismo hablante—, rotulada
 * como «voz base». `GLaDOS` y `Miro` no tienen muestra pública: se ofrecen
 * «sin vista previa», nunca con una muestra falsa. Los `mls_*` sólo existen
 * en el mirror de Hugging Face.
 */
object VocesRemotas {

    private const val TARBALLS =
        "https://github.com/k2-fsa/sherpa-onnx/releases/download/tts-models"
    private const val MIRROR = "https://huggingface.co/csukuangfj"
    private const val MUESTRAS =
        "https://huggingface.co/rhasspy/piper-voices/resolve/main/es"

    /** Un asset con sus datos verificados; `sha256` es `null` si no hay tarball. */
    private data class AssetDelRelease(
        val id: String,
        val nombre: String,
        val sha256: String?,
        val sizeBytes: Long,
        val mirrorBytes: Long? = null,
    )

    /**
     * Los 25 assets `vits-piper-es*` del release `tts-models`, en el orden que
     * los publica GitHub (base, `fp16` e `int8` de cada voz).
     */
    private val ASSETS_DEL_RELEASE: List<AssetDelRelease> = listOf(
        AssetDelRelease(
            id = "es-glados-medium", nombre = "GLaDOS · medium",
            sha256 = "6d65dba9ca1bb59f2241b6f8f3f5f03b8a12544244b7caf405672bdb6c2d4d08",
            sizeBytes = 67_204_723, mirrorBytes = 81_123_820,
        ),
        AssetDelRelease(
            id = "es_AR-daniela-high-fp16", nombre = "Daniela · high fp16",
            sha256 = "efe8b6a931c61cdc0b4b41ba79af089b4b25f637ea45c90c7cca61884cbe0dd1",
            sizeBytes = 58_533_984, mirrorBytes = null,
        ),
        AssetDelRelease(
            id = "es_AR-daniela-high-int8", nombre = "Daniela · high int8",
            sha256 = "7218f0a119e4c16533ac187f71ab3019f2092f1594e43fef8392ae1f5b64abab",
            sizeBytes = 35_069_782, mirrorBytes = null,
        ),
        AssetDelRelease(
            id = "es_AR-daniela-high", nombre = "Daniela · high",
            sha256 = "71cbf6b7f646ab74f3c51336151abef41e6c54467ac929ffdb19ed706a07dd7b",
            sizeBytes = 115_562_134, mirrorBytes = 131_854_267,
        ),
        AssetDelRelease(
            id = "es_ES-carlfm-x_low-fp16", nombre = "CarlFM · x_low fp16",
            sha256 = "65f953ebdbac6b325b09d6ec58293b78104692bdf2eb7515c00a64411d25610e",
            sizeBytes = 16_519_586, mirrorBytes = null,
        ),
        AssetDelRelease(
            id = "es_ES-carlfm-x_low-int8", nombre = "CarlFM · x_low int8",
            sha256 = "fe5b74e55254e2a568a4e4d73fcfcc02580c7957fc337777adf46e5fdfe10218",
            sizeBytes = 13_356_095, mirrorBytes = null,
        ),
        AssetDelRelease(
            id = "es_ES-carlfm-x_low", nombre = "CarlFM · x_low",
            sha256 = "15585c5add2ab1915ce69e8c966c7c9fb0b6afb21f9b92f18110fda5a4787f99",
            sizeBytes = 26_520_563, mirrorBytes = 46_131_805,
        ),
        AssetDelRelease(
            id = "es_ES-davefx-medium-fp16", nombre = "DaveFX · medium fp16",
            sha256 = "604087d0701eaff11319882ad2b1fac78db3d91e662f20b3e3be729fe1934d2b",
            sizeBytes = 35_898_551, mirrorBytes = null,
        ),
        AssetDelRelease(
            id = "es_ES-davefx-medium-int8", nombre = "DaveFX · medium int8",
            sha256 = "8bb8ac1cefb727caec9bd9c6c3185c673c8b42c53bd29bb25d5a7715dac37125",
            sizeBytes = 21_171_632, mirrorBytes = null,
        ),
        AssetDelRelease(
            id = "es_ES-davefx-medium", nombre = "DaveFX · medium",
            sha256 = "a3f6beb54a9cb893279f72978a22f807a4d9fc9c7848157b524d5cc7b7f58b22",
            sizeBytes = 67_184_952, mirrorBytes = 81_203_135,
        ),
        AssetDelRelease(
            id = "es_ES-glados-medium-fp16", nombre = "GLaDOS · medium fp16",
            sha256 = "7d1fd68db3ed49eb84b8678bd6bc4e5bf9dd8c2ac76b26bb03fec6b46da80cd9",
            sizeBytes = 35_889_267, mirrorBytes = null,
        ),
        AssetDelRelease(
            id = "es_ES-glados-medium-int8", nombre = "GLaDOS · medium int8",
            sha256 = "e53ca3bcce7ed004428fd14dc5b5ff17b83d2da4ffa191e2b279435ba728f740",
            sizeBytes = 21_193_827, mirrorBytes = null,
        ),
        AssetDelRelease(
            id = "es_ES-glados-medium", nombre = "GLaDOS · medium",
            sha256 = "dfd13b3994a4ed8739eaeaa34a811bfc1dc1c71e9c8f95d890dc77395271f671",
            sizeBytes = 67_214_285, mirrorBytes = 81_123_820,
        ),
        AssetDelRelease(
            id = "es_ES-miro-high-fp16", nombre = "Miro · high fp16",
            sha256 = "a9a7c30380dfe711892a327eb1a7a7db93ab2e1292488824a0096cc4f9532356",
            sizeBytes = 35_869_800, mirrorBytes = null,
        ),
        AssetDelRelease(
            id = "es_ES-miro-high-int8", nombre = "Miro · high int8",
            sha256 = "412fffeb1e02ef6356c31d85f7f2639f66f1f82fe23117f225c374097a96e4c1",
            sizeBytes = 21_273_088, mirrorBytes = null,
        ),
        AssetDelRelease(
            id = "es_ES-miro-high", nombre = "Miro · high",
            sha256 = "15c7593c9e6eed29b48df983708672091c6ce3556485f351c2eb917cf3e5c2db",
            sizeBytes = 67_162_898, mirrorBytes = 81_156_603,
        ),
        AssetDelRelease(
            id = "es_ES-sharvard-medium-fp16", nombre = "Sharvard · medium fp16",
            sha256 = "72bca80bba7ab78e3a49d97393840e2452f2b7c42370e9f1d5b0762b70b911ee",
            sizeBytes = 41_936_560, mirrorBytes = null,
        ),
        AssetDelRelease(
            id = "es_ES-sharvard-medium-int8", nombre = "Sharvard · medium int8",
            sha256 = "bf5507cbdedea650365bd6175b3164a8ecca5847533ddf97afcba9d76ea599d1",
            sizeBytes = 23_477_120, mirrorBytes = null,
        ),
        AssetDelRelease(
            id = "es_ES-sharvard-medium", nombre = "Sharvard · medium",
            sha256 = "b30a7a83df0518f0ee1c7039506648cade99f1f9b498fc49ed2ced2e2536bb5a",
            sizeBytes = 80_318_184, mirrorBytes = 94_735_673,
        ),
        AssetDelRelease(
            id = "es_MX-ald-medium-fp16", nombre = "Ald · medium fp16",
            sha256 = "d3c7fb175f06d40595a135140af17f8ca553001ec35bda256977405a39879ad4",
            sizeBytes = 35_908_235, mirrorBytes = null,
        ),
        AssetDelRelease(
            id = "es_MX-ald-medium-int8", nombre = "Ald · medium int8",
            sha256 = "447e82d080719409db08e54a4b6eec2e4b6ba850b98dcaf09d3fc67bf30ff692",
            sizeBytes = 21_283_187, mirrorBytes = null,
        ),
        AssetDelRelease(
            id = "es_MX-ald-medium", nombre = "Ald · medium",
            sha256 = "c60cf7bc853eb01a875fba0756523fecf9d9f46c763b19785d223fc981fb4fb6",
            sizeBytes = 67_196_497, mirrorBytes = 81_203_240,
        ),
        AssetDelRelease(
            id = "es_MX-claude-high-fp16", nombre = "Claude · high fp16",
            sha256 = "0cd86b81d1dfb40babb0d7f2c821451a7d661f825ab16a023a6e79d653e206cf",
            sizeBytes = 35_879_528, mirrorBytes = null,
        ),
        AssetDelRelease(
            id = "es_MX-claude-high-int8", nombre = "Claude · high int8",
            sha256 = "0f9fc9c07d2e17bdc0f5f33a657addae92085da85704cb86a861e59d32f3bbfa",
            sizeBytes = 21_216_685, mirrorBytes = null,
        ),
        AssetDelRelease(
            id = "es_MX-claude-high", nombre = "Claude · high",
            sha256 = "ec33fb689c248fe64810aab564cba97babf0f506672cfd404928d46e751a4721",
            sizeBytes = 67_207_890, mirrorBytes = 81_125_851,
        ),
    )

    /** Voces que sólo publica el mirror de Hugging Face (sin asset en el release). */
    private val VOCES_SOLO_MIRROR: List<AssetDelRelease> = listOf(
        AssetDelRelease(
            id = "es_ES-mls_9972-low", nombre = "MLS 9972 · low",
            sha256 = null,
            sizeBytes = 81_105_546, mirrorBytes = 81_105_546,
        ),
        AssetDelRelease(
            id = "es_ES-mls_10246-low", nombre = "MLS 10246 · low",
            sha256 = null,
            sizeBytes = 81_105_548, mirrorBytes = 81_105_548,
        ),
    )

    /** Voces del mirror con más de un hablante (la ficha del modelo los cuenta). */
    private val MODELOS_MULTIHABLANTE = setOf("es_ES-sharvard-medium")

    /** Carpeta de la muestra en `rhasspy/piper-voices`, por modelo base. */
    private val CARPETAS_DE_MUESTRA = mapOf(
        "es_AR-daniela-high" to "es_AR/daniela/high",
        "es_ES-carlfm-x_low" to "es_ES/carlfm/x_low",
        "es_ES-davefx-medium" to "es_ES/davefx/medium",
        "es_ES-mls_9972-low" to "es_ES/mls_9972/low",
        "es_ES-mls_10246-low" to "es_ES/mls_10246/low",
        "es_ES-sharvard-medium" to "es_ES/sharvard/medium",
        "es_MX-ald-medium" to "es_MX/ald/medium",
        "es_MX-claude-high" to "es_MX/claude/high",
    )

    private const val SUFIJO_FP16 = "-fp16"
    private const val SUFIJO_INT8 = "-int8"

    /** Todas las voces, en el orden del catálogo. */
    val TODAS: List<VozRemota> = (ASSETS_DEL_RELEASE + VOCES_SOLO_MIRROR).map(::aVoz)

    /** La voz [id] del catálogo, o `null` si no existe. */
    fun porId(id: String): VozRemota? = TODAS.firstOrNull { it.id == id }

    private fun aVoz(asset: AssetDelRelease) = VozRemota(
        id = asset.id,
        nombre = asset.nombre,
        idioma = MetadatosDeVoz.idiomaDeId(asset.id),
        speakerId = null,
        sizeBytes = asset.sizeBytes,
        muestras = muestrasDe(asset.id),
        fuentes = listOfNotNull(
            asset.sha256?.let { tarball(asset.id, it, asset.sizeBytes) },
            asset.mirrorBytes?.let { mirror(asset.id, it) },
        ),
        pais = MetadatosDeVoz.paisDeId(asset.id),
        genero = MetadatosDeVoz.generoDeId(asset.id),
    )

    /**
     * Muestras públicas de la voz. Las variantes comparten la de su modelo
     * base (se rotula «voz base»); una voz sin carpeta en el mirror no recibe
     * ninguna, para no ofrecer una muestra falsa.
     */
    private fun muestrasDe(id: String): List<MuestraDeVoz> {
        val modeloBase = id.removeSuffix(SUFIJO_FP16).removeSuffix(SUFIJO_INT8)
        val carpeta = CARPETAS_DE_MUESTRA[modeloBase] ?: return emptyList()
        val hablantes = if (modeloBase in MODELOS_MULTIHABLANTE) 2 else 1
        val esVariante = modeloBase != id
        return (0 until hablantes).map { indice ->
            muestra(
                titulo = tituloDeMuestra(hablantes, indice, esVariante),
                carpeta = carpeta,
                speakerId = indice,
            )
        }
    }

    private fun tituloDeMuestra(hablantes: Int, indice: Int, esVariante: Boolean): String {
        val titulo = if (hablantes > 1) "Hablante ${indice + 1}" else "Muestra"
        return if (esVariante) "$titulo (voz base)" else titulo
    }

    private fun tarball(id: String, sha256: String, sizeBytes: Long) = FuenteDeVoz(
        origen = OrigenDeVoz.GITHUB_TARBZ2,
        url = "$TARBALLS/vits-piper-$id.tar.bz2",
        sha256 = sha256,
        sizeBytes = sizeBytes,
    )

    private fun mirror(id: String, sizeBytes: Long) = FuenteDeVoz(
        origen = OrigenDeVoz.HUGGINGFACE_ARCHIVOS,
        url = "$MIRROR/vits-piper-$id",
        sha256 = null,
        sizeBytes = sizeBytes,
    )

    private fun muestra(titulo: String, carpeta: String, speakerId: Int) = MuestraDeVoz(
        titulo = titulo,
        url = "$MUESTRAS/$carpeta/samples/speaker_$speakerId.mp3",
        speakerId = speakerId,
    )
}
