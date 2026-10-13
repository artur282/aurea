package com.artur282.audilibros.voz.descarga

import com.artur282.audilibros.voz.catalogo.FuenteDeVoz
import com.artur282.audilibros.voz.catalogo.OrigenDeVoz
import com.artur282.audilibros.voz.catalogo.VozRemota
import java.io.File

/** Fase visible de una descarga de voz. */
enum class FaseDeDescarga { DESCARGANDO, VERIFICANDO, EXTRAYENDO }

/**
 * Progreso de una descarga de voz.
 *
 * [bytes]/[totalBytes] son los del fichero o repositorio que se está bajando
 * (`totalBytes = -1` cuando la fuente no declara tamaño, como el tar.bz2 en
 * extracción). [archivosHechos]/[archivosTotales] sólo tienen sentido en el
 * mirror de Hugging Face (fichero a fichero); en GitHub el tarball es 1 de 1.
 */
data class ProgresoDeDescarga(
    val vozId: String,
    val fuente: OrigenDeVoz,
    val fase: FaseDeDescarga,
    val bytes: Long,
    val totalBytes: Long,
    val archivosHechos: Int,
    val archivosTotales: Int,
) {
    /** El origen declaró un tamaño: la barra puede ser determinada. */
    val hayTotal: Boolean get() = totalBytes > 0
}

/**
 * Descarga e instala una voz remota en `filesDir/voices/<id>/`.
 *
 * La implementación real ([DescargadorDeVocesHttp]) verifica checksum, extrae
 * y publica la carpeta con el rename atómico de la importación SAF; aquí sólo
 * se fija el contrato para que el ViewModel y los tests usen dobles.
 */
interface DescargadorDeVoces {

    /**
     * Descarga [voz] desde [fuente], verifica su integridad y la instala.
     *
     * @param onProgress se invoca en el hilo de E/S con cada fase y avance.
     * @return la carpeta instalada (`voices/<id>`).
     * @throws ChecksumInvalidoException si el contenido no coincide con el
     *   checksum publicado; el staging se limpia y el `.part` se descarta.
     */
    suspend fun descargar(
        voz: VozRemota,
        fuente: FuenteDeVoz,
        onProgress: (ProgresoDeDescarga) -> Unit = {},
    ): File
}
