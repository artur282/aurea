package com.artur282.audilibros.voz.catalogo

import com.artur282.audilibros.tts.KokoroSpanishVoices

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
 * sirve para las tres. El id de cada voz es paquete:sid.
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
)

/**
 * Catalogo de voces Kokoro 82M descargables.
 *
 * Fuente: release tts-models de k2-fsa, asset kokoro-int8-multi-lang-v1_0.tar.bz2
 * (sha256 publicado como digest del asset, verificado el 2026-11-28). Es el
 * unico paquete oficial con voces espanolas: ef_dora (sid 28), em_alex (29) y
 * em_santa (53). El paquete v1.1 no las incluye, por eso no se ofrece.
 *
 * Las 3 voces comparten el mismo tarball y la misma carpeta instalada; no hay
 * muestras publicas en espanol, asi que se ofrecen sin vista previa en vez de
 * inventar una muestra de otro idioma.
 */
object VocesRemotas {

    private const val TARBALLS =
        "https://github.com/k2-fsa/sherpa-onnx/releases/download/tts-models"
    private const val ASSET = "kokoro-int8-multi-lang-v1_0.tar.bz2"
    private const val SHA256 =
        "72c347230107ef8a31098ec4d468a605244beef5f1ed00db97efa13518800653"
    private const val SIZE_BYTES = 132_353_410L

    val TODAS: List<VozRemota> = KokoroSpanishVoices.ALL.map { voz ->
        VozRemota(
            id = KokoroSpanishVoices.idFor(KokoroSpanishVoices.PACKAGE_ID, voz.speakerId),
            nombre = "Kokoro · " + voz.name,
            idioma = "es",
            speakerId = voz.speakerId,
            sizeBytes = SIZE_BYTES,
            muestras = emptyList(),
            fuentes = listOf(
                FuenteDeVoz(
                    origen = OrigenDeVoz.GITHUB_TARBZ2,
                    url = "$TARBALLS/$ASSET",
                    sha256 = SHA256,
                    sizeBytes = SIZE_BYTES,
                ),
            ),
            pais = "es-ES",
            genero = if (voz.gender == "F") GeneroDeVoz.MUJER else GeneroDeVoz.HOMBRE,
            packageId = KokoroSpanishVoices.PACKAGE_ID,
        )
    }

    /** La voz [id] del catalogo, o null si no existe. */
    fun porId(id: String): VozRemota? = TODAS.firstOrNull { it.id == id }
}
