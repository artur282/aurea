package com.artur282.aurea.voz.catalogo

import com.artur282.aurea.tts.KokoroSpanishVoices
import com.artur282.aurea.tts.TtsConfig

/** Etiqueta de familia de las 3 voces del paquete Kokoro compartido. */
const val FAMILIA_KOKORO = "Kokoro"

/** Etiqueta de familia de los modelos Piper/VITS, uno por voz. */
const val FAMILIA_PIPER = "Piper"

/** Una muestra reproducible de la voz. Kokoro no publica muestras en espanol. */
data class MuestraDeVoz(
    val titulo: String,
    val url: String,
    val speakerId: Int?,
)

/** De donde sale el modelo. El catalogo Kokoro usa el release de GitHub. */
enum class OrigenDeVoz { GITHUB_TARBZ2, HUGGINGFACE_ARCHIVOS }

/** Una fuente de descarga verificable (sha256 del asset del release). */
data class FuenteDeVoz(
    val origen: OrigenDeVoz,
    val url: String,
    val sha256: String?,
    val sizeBytes: Long,
)

/**
 * Una voz remota del catalogo verificado.
 *
 * packageId es la carpeta que se instala: las 3 voces espanolas de Kokoro
 * comparten un unico paquete de 126 MiB, asi que descargarlo una sola vez
 * sirve para las tres y se distinguen por speakerId. Cada voz Piper/VITS es
 * un tarball independiente y monohablante (speakerId 0).
 *
 * [familia] etiqueta el motor para la UI: [FAMILIA_KOKORO] o [FAMILIA_PIPER].
 */
data class VozRemota(
    val id: String,
    val nombre: String,
    val idioma: String,
    val speakerId: Int?,
    val sizeBytes: Long,
    val muestras: List<MuestraDeVoz>,
    val fuentes: List<FuenteDeVoz>,
    val pais: String? = null,
    val genero: GeneroDeVoz = GeneroDeVoz.SIN_DATO,
    val packageId: String = id,
    val familia: String = FAMILIA_KOKORO,
)

/**
 * Catalogo de voces descargables.
 *
 * Fuente: release `tts-models` de k2-fsa/sherpa-onnx
 * (https://github.com/k2-fsa/sherpa-onnx/releases/download/tts-models). Los
 * sha256 son el digest publicado de cada asset y los tamanos son los bytes
 * del tarball, verificados el 2026-12-06.
 *
 * - **3 voces Kokoro 82M:** comparten `kokoro-int8-multi-lang-v1_0.tar.bz2`
 *   (126 MiB) y la misma carpeta instalada. Es el unico paquete oficial con
 *   voces espanolas: ef_dora (sid 28), em_alex (29) y em_santa (53); el
 *   paquete v1.1 no las incluye. No hay muestras publicas en espanol, asi que
 *   se ofrecen sin vista previa en vez de inventar una muestra de otro idioma.
 * - **7 modelos Piper/VITS int8:** un tarball por voz, todos espanoles
 *   (5 es-ES y 2 es-MX), monohablantes. El id y la carpeta son el nombre del
 *   asset sin `.tar.bz2`; pais, idioma y genero salen de [MetadatosDeVoz].
 *
 * El orden importa: la provision automatica instala la primera voz del
 * catalogo, que debe seguir siendo Kokoro.
 */
object VocesRemotas {

    private const val TARBALLS =
        "https://github.com/k2-fsa/sherpa-onnx/releases/download/tts-models"

    private const val KOKORO_ASSET = "kokoro-int8-multi-lang-v1_0.tar.bz2"
    private const val KOKORO_SHA256 =
        "72c347230107ef8a31098ec4d468a605244beef5f1ed00db97efa13518800653"
    private const val KOKORO_SIZE_BYTES = 132_353_410L

    /** Asset Piper del release con su tamano y sha256 publicados. */
    private data class PiperAsset(val id: String, val sizeBytes: Long, val sha256: String)

    private val PIPER_ASSETS: List<PiperAsset> = listOf(
        PiperAsset(
            id = "vits-piper-es_ES-sharvard-medium-int8",
            sizeBytes = 23_477_120L,
            sha256 = "bf5507cbdedea650365bd6175b3164a8ecca5847533ddf97afcba9d76ea599d1",
        ),
        PiperAsset(
            id = "vits-piper-es_ES-miro-high-int8",
            sizeBytes = 21_273_088L,
            sha256 = "412fffeb1e02ef6356c31d85f7f2639f66f1f82fe23117f225c374097a96e4c1",
        ),
        PiperAsset(
            id = "vits-piper-es_ES-glados-medium-int8",
            sizeBytes = 21_193_827L,
            sha256 = "e53ca3bcce7ed004428fd14dc5b5ff17b83d2da4ffa191e2b279435ba728f740",
        ),
        PiperAsset(
            id = "vits-piper-es_ES-davefx-medium-int8",
            sizeBytes = 21_171_632L,
            sha256 = "8bb8ac1cefb727caec9bd9c6c3185c673c8b42c53bd29bb25d5a7715dac37125",
        ),
        PiperAsset(
            id = "vits-piper-es_ES-carlfm-x_low-int8",
            sizeBytes = 13_356_095L,
            sha256 = "fe5b74e55254e2a568a4e4d73fcfcc02580c7957fc337777adf46e5fdfe10218",
        ),
        PiperAsset(
            id = "vits-piper-es_MX-claude-high-int8",
            sizeBytes = 21_216_685L,
            sha256 = "0f9fc9c07d2e17bdc0f5f33a657addae92085da85704cb86a861e59d32f3bbfa",
        ),
        PiperAsset(
            id = "vits-piper-es_MX-ald-medium-int8",
            sizeBytes = 21_283_187L,
            sha256 = "447e82d080719409db08e54a4b6eec2e4b6ba850b98dcaf09d3fc67bf30ff692",
        ),
    )

    private val KOKORO: List<VozRemota> = KokoroSpanishVoices.ALL.map { voz ->
        VozRemota(
            id = KokoroSpanishVoices.idFor(KokoroSpanishVoices.PACKAGE_ID, voz.speakerId),
            nombre = "Kokoro · " + voz.name,
            idioma = "es",
            speakerId = voz.speakerId,
            sizeBytes = KOKORO_SIZE_BYTES,
            muestras = emptyList(),
            fuentes = listOf(
                FuenteDeVoz(
                    origen = OrigenDeVoz.GITHUB_TARBZ2,
                    url = "$TARBALLS/$KOKORO_ASSET",
                    sha256 = KOKORO_SHA256,
                    sizeBytes = KOKORO_SIZE_BYTES,
                ),
            ),
            pais = "es-ES",
            genero = if (voz.gender == "F") GeneroDeVoz.MUJER else GeneroDeVoz.HOMBRE,
            packageId = KokoroSpanishVoices.PACKAGE_ID,
        )
    }

    private val PIPER: List<VozRemota> = PIPER_ASSETS.map { asset ->
        VozRemota(
            id = asset.id,
            nombre = "Piper · " + (MetadatosDeVoz.nombreDeId(asset.id) ?: asset.id),
            idioma = MetadatosDeVoz.idiomaDeId(asset.id),
            speakerId = TtsConfig.VITS_SPEAKER_ID,
            sizeBytes = asset.sizeBytes,
            muestras = emptyList(),
            fuentes = listOf(
                FuenteDeVoz(
                    origen = OrigenDeVoz.GITHUB_TARBZ2,
                    url = "$TARBALLS/${asset.id}.tar.bz2",
                    sha256 = asset.sha256,
                    sizeBytes = asset.sizeBytes,
                ),
            ),
            pais = MetadatosDeVoz.paisDeId(asset.id),
            genero = MetadatosDeVoz.generoDeId(asset.id),
            packageId = asset.id,
            familia = FAMILIA_PIPER,
        )
    }

    /** Catalogo completo: primero las 3 Kokoro y despues los 7 Piper/VITS. */
    val TODAS: List<VozRemota> = KOKORO + PIPER

    /** La voz [id] del catalogo, o null si no existe. */
    fun porId(id: String): VozRemota? = TODAS.firstOrNull { it.id == id }
}
