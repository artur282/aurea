package com.artur282.audilibros.almacenamiento

import com.artur282.audilibros.conversion.ConversionStorage
import com.artur282.audilibros.data.ConversionJobEntity
import com.artur282.audilibros.data.ConversionJobRepository
import java.io.File

/**
 * Uso de disco de la app, desglosado por raíz:
 *
 * - [audioBytes] es la caché evictable: audio publicado y sidecars.
 * - [librosBytes] son los orígenes copiados al importar (EPUB/PDF).
 * - [stagedBytes] es el texto preparado por la pantalla de conversión.
 */
data class StorageUsage(
    val audioBytes: Long = 0,
    val librosBytes: Long = 0,
    val stagedBytes: Long = 0,
) {
    val totalBytes: Long get() = audioBytes + librosBytes + stagedBytes
}

/** Resultado de una operación de desalojo: capítulos liberados y bytes reales. */
data class EvictionReport(
    val chapters: Int = 0,
    val freedBytes: Long = 0,
) {
    val vacio: Boolean get() = chapters == 0
}

/**
 * Política de caché de la fase 6: mide el uso de [ConversionStorage] y libera
 * audio ya escuchado cuando se pasa del límite.
 *
 * El desalojo borra el audio y su sidecar y marca el capítulo `EVICTED`
 * (`ConversionJobRepository.markEvicted`), **sin borrar** el libro ni el
 * capítulo: el usuario puede reconvertirlo desde el detalle. Los candidatos
 * —y su orden LRU— los decide el SQL del DAO, que ya excluye anclados y
 * marcados; aquí sólo se filtran el libro en reproducción y las reglas de
 * corte del límite.
 */
class CacheManager(
    private val storage: ConversionStorage,
    private val jobs: ConversionJobRepository,
) {

    /** Uso actual de cada raíz; recorre el disco, no Room. */
    fun usage(): StorageUsage = StorageUsage(
        audioBytes = sizeOf(storage.audioRoot),
        librosBytes = sizeOf(storage.sourcesRoot),
        stagedBytes = sizeOf(storage.stagedRoot),
    )

    /**
     * Libera capítulos escuchados, del más antiguo al más reciente, hasta que
     * la caché de audio quepa en [limitBytes]. Si ya cabe no toca nada.
     *
     * @param protegidoBookId libro que está sonando y no puede desalojarse.
     * @throws IllegalArgumentException si [limitBytes] no es positivo.
     */
    suspend fun enforceLimit(
        limitBytes: Long,
        protegidoBookId: String? = null,
    ): EvictionReport {
        require(limitBytes > 0) { "El límite de caché debe ser positivo: $limitBytes" }
        val uso = usage()
        if (uso.audioBytes <= limitBytes) return EvictionReport()
        return liberar(
            audioInicial = uso.audioBytes,
            protegidoBookId = protegidoBookId,
            alcanzado = { restante -> restante <= limitBytes },
        )
    }

    /** Libera **todo** el audio escuchado, sin esperar a un límite. */
    suspend fun evictListened(protegidoBookId: String? = null): EvictionReport =
        liberar(
            audioInicial = Long.MAX_VALUE,
            protegidoBookId = protegidoBookId,
            alcanzado = { false },
        )

    private suspend fun liberar(
        audioInicial: Long,
        protegidoBookId: String?,
        alcanzado: (restante: Long) -> Boolean,
    ): EvictionReport {
        var capitulos = 0
        var liberados = 0L
        var restante = audioInicial
        for (candidate in jobs.evictionCandidates()) {
            if (alcanzado(restante)) break
            if (candidate.bookId == protegidoBookId) continue
            if (jobs.markEvicted(candidate.bookId, candidate.chapterIndex) == 0) continue
            val bytes = borrarFicheros(candidate)
            capitulos++
            liberados += bytes
            restante -= bytes
        }
        return EvictionReport(chapters = capitulos, freedBytes = liberados)
    }

    private fun borrarFicheros(job: ConversionJobEntity): Long =
        listOfNotNull(job.audioPath, job.sidecarPath).sumOf(::borrarFichero)

    /** Borra [path] y devuelve sus bytes; 0 si ya no existía o no se pudo borrar. */
    private fun borrarFichero(path: String): Long {
        val file = File(path)
        val bytes = file.length()
        return if (file.delete()) bytes else 0L
    }

    private fun sizeOf(root: File): Long =
        root.walkTopDown().filter { it.isFile }.sumOf { it.length() }
}
