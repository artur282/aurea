package com.artur282.aurea.voz.descarga

import androidx.work.Data
import com.artur282.aurea.voz.catalogo.OrigenDeVoz

/**
 * Traducción entre [ProgresoDeDescarga] y el [Data] que el trabajo de voz
 * publica con `setProgress`.
 *
 * Vive aparte del Worker para poder probar el ida y vuelta en JVM sin
 * WorkManager ni Android: si el progreso persistido no se puede reconstruir
 * (clave ausente o valor desconocido), la UI muestra «Comprobando» en vez de
 * una barra inventada.
 */
internal object ProgresoDeTrabajoDeVoz {

    /** [FaseDeDescarga.name] en curso. */
    const val KEY_FASE = "fase"

    /** [OrigenDeVoz.name] de la fuente que se descarga. */
    const val KEY_FUENTE = "fuente"

    /** Id de la voz (paquete:sid) que se instala. */
    const val KEY_VOZ_ID = "vozId"

    /** Bytes descargados del fichero o repositorio en curso. */
    const val KEY_BYTES = "bytes"

    /** Bytes totales declarados; `-1` si la fuente no los publica. */
    const val KEY_TOTAL_BYTES = "totalBytes"

    /** Ficheros completados (mirror de Hugging Face). */
    const val KEY_ARCHIVOS_HECHOS = "archivosHechos"

    /** Ficheros totales del mirror; `0` en el tarball de GitHub. */
    const val KEY_ARCHIVOS_TOTALES = "archivosTotales"

    /** Serializa [progreso] al progreso de WorkManager. */
    fun datosDe(progreso: ProgresoDeDescarga): Data = Data.Builder()
        .putString(KEY_FASE, progreso.fase.name)
        .putString(KEY_FUENTE, progreso.fuente.name)
        .putString(KEY_VOZ_ID, progreso.vozId)
        .putLong(KEY_BYTES, progreso.bytes)
        .putLong(KEY_TOTAL_BYTES, progreso.totalBytes)
        .putInt(KEY_ARCHIVOS_HECHOS, progreso.archivosHechos)
        .putInt(KEY_ARCHIVOS_TOTALES, progreso.archivosTotales)
        .build()

    /** Reconstruye el progreso, o `null` si [datos] no es un progreso válido. */
    fun desdeDatos(datos: Data): ProgresoDeDescarga? {
        val fase = datos.getString(KEY_FASE)
            ?.let { nombre -> FaseDeDescarga.entries.firstOrNull { it.name == nombre } }
            ?: return null
        val fuente = datos.getString(KEY_FUENTE)
            ?.let { nombre -> OrigenDeVoz.entries.firstOrNull { it.name == nombre } }
            ?: return null
        val vozId = datos.getString(KEY_VOZ_ID)?.takeIf { it.isNotBlank() } ?: return null
        return ProgresoDeDescarga(
            vozId = vozId,
            fuente = fuente,
            fase = fase,
            bytes = datos.getLong(KEY_BYTES, 0L),
            totalBytes = datos.getLong(KEY_TOTAL_BYTES, -1L),
            archivosHechos = datos.getInt(KEY_ARCHIVOS_HECHOS, 0),
            archivosTotales = datos.getInt(KEY_ARCHIVOS_TOTALES, 0),
        )
    }
}
