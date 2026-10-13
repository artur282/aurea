package com.artur282.audilibros.almacenamiento

import com.artur282.audilibros.conversion.ConversionStorage
import com.artur282.audilibros.data.ConversionJobEntity
import com.artur282.audilibros.data.ConversionJobRepository
import com.artur282.audilibros.data.FakeConversionJobDao
import com.artur282.audilibros.data.JobState
import java.io.File
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

/**
 * Contrato de [CacheManager] con directorios temporales y el DAO falso: el uso
 * se desglosa por raíz, `freedBytes` cuadra con lo borrado, el límite se
 * respeta desalojando del más antiguo al más reciente (LRU) y **nunca** se
 * toca el libro que suena ni lo que la política protege (anclado, marcado o
 * sin escuchar).
 */
class CacheManagerTest {

    @get:Rule
    val temporaryFolder = TemporaryFolder()

    private lateinit var storage: ConversionStorage
    private lateinit var jobDao: FakeConversionJobDao
    private lateinit var cache: CacheManager

    @Before
    fun configurar() {
        storage = ConversionStorage(temporaryFolder.newFolder("files"))
        jobDao = FakeConversionJobDao()
        cache = CacheManager(storage, ConversionJobRepository(jobDao) { INSTANT })
    }

    @Test
    fun `usage desglosa audio, libros y texto preparado`() {
        escribir(File(storage.audioRoot, "libro/0.ogg"), AUDIO_BYTES)
        escribir(File(storage.audioRoot, "libro/0.json"), SIDECAR_BYTES)
        escribir(File(storage.sourcesRoot, "libro.epub"), LIBRO_BYTES)
        escribir(File(storage.stagedRoot, "libro/0.txt"), STAGED_BYTES)

        val uso = cache.usage()

        assertEquals(AUDIO_BYTES + SIDECAR_BYTES, uso.audioBytes)
        assertEquals(LIBRO_BYTES, uso.librosBytes)
        assertEquals(STAGED_BYTES, uso.stagedBytes)
        assertEquals(
            AUDIO_BYTES + SIDECAR_BYTES + LIBRO_BYTES + STAGED_BYTES,
            uso.totalBytes,
        )
    }

    @Test
    fun `evictListened borra audio y sidecar, marca EVICTED y cuadra freedBytes`() = runTest {
        val primero = publicar("libro", 0)
        val segundo = publicar("libro", 1, audioBytes = 2048L, sidecarBytes = 100L)

        val reporte = cache.evictListened()

        assertFalse(File(primero.audioPath!!).exists())
        assertFalse(File(primero.sidecarPath!!).exists())
        assertFalse(File(segundo.audioPath!!).exists())
        assertEquals(2, reporte.chapters)
        assertEquals(AUDIO_BYTES + SIDECAR_BYTES + 2048 + 100, reporte.freedBytes)
        assertTrue(jobDao.jobs.all { it.state == JobState.EVICTED })
        assertTrue(jobDao.jobs.all { it.progress == 0 })
        assertTrue(jobDao.jobs.all { it.audioPath == null && it.sidecarPath == null })
    }

    @Test
    fun `evictListened nunca toca el libro que esta sonando`() = runTest {
        val sonando = publicar("libro-sonando", 0)
        val otro = publicar("libro-otro", 0)

        val reporte = cache.evictListened(protegidoBookId = "libro-sonando")

        assertTrue(File(sonando.audioPath!!).exists())
        assertEquals(
            JobState.DONE,
            jobDao.jobs.first { it.bookId == "libro-sonando" }.state,
        )
        assertFalse(File(otro.audioPath!!).exists())
        assertEquals(1, reporte.chapters)
        assertEquals(AUDIO_BYTES + SIDECAR_BYTES, reporte.freedBytes)
    }

    @Test
    fun `evictListened no toca anclados, marcados ni lo no escuchado`() = runTest {
        val anclado = publicar("anclado", 0)
        val marcado = publicar("marcado", 0)
        val sinEscuchar = publicar("sin-escuchar", 0, listened = false)
        jobDao.seedPinned("anclado")
        jobDao.seedBookmark("marcado", 0)
        val escuchado = publicar("escuchado", 0)

        val reporte = cache.evictListened()

        assertEquals(
            listOf("escuchado"),
            jobDao.jobs.filter { it.state == JobState.EVICTED }.map { it.bookId },
        )
        assertTrue(File(anclado.audioPath!!).exists())
        assertTrue(File(marcado.audioPath!!).exists())
        assertTrue(File(sinEscuchar.audioPath!!).exists())
        assertFalse(File(escuchado.audioPath!!).exists())
        assertEquals(1, reporte.chapters)
    }

    @Test
    fun `enforceLimit no desaloja nada si el audio ya cabe`() = runTest {
        val job = publicar("libro", 0)

        val reporte = cache.enforceLimit(AUDIO_BYTES + SIDECAR_BYTES)

        assertEquals(0, reporte.chapters)
        assertEquals(0, reporte.freedBytes)
        assertTrue(File(job.audioPath!!).exists())
        assertEquals(JobState.DONE, jobDao.jobs.single().state)
    }

    @Test
    fun `enforceLimit desaloja del mas antiguo al mas reciente hasta caber`() = runTest {
        val antiguo = publicar("libro-viejo", 0, updatedAt = INSTANT)
        val medio = publicar("libro-medio", 0, updatedAt = INSTANT + 10)
        val reciente = publicar("libro-nuevo", 0, updatedAt = INSTANT + 20)
        val capitulo = AUDIO_BYTES + SIDECAR_BYTES

        val reporte = cache.enforceLimit(limitBytes = capitulo * 2)

        assertEquals(1, reporte.chapters)
        assertEquals(capitulo, reporte.freedBytes)
        assertFalse(File(antiguo.audioPath!!).exists())
        assertTrue(File(medio.audioPath!!).exists())
        assertTrue(File(reciente.audioPath!!).exists())
        assertEquals(
            JobState.EVICTED,
            jobDao.jobs.first { it.bookId == "libro-viejo" }.state,
        )
    }

    @Test
    fun `enforceLimit salta el libro protegido y desaloja el siguiente`() = runTest {
        val protegido = publicar("libro-protegido", 0, updatedAt = INSTANT)
        val siguiente = publicar("libro-siguiente", 0, updatedAt = INSTANT + 10)
        val capitulo = AUDIO_BYTES + SIDECAR_BYTES

        val reporte = cache.enforceLimit(
            limitBytes = capitulo,
            protegidoBookId = "libro-protegido",
        )

        assertTrue(File(protegido.audioPath!!).exists())
        assertFalse(File(siguiente.audioPath!!).exists())
        assertEquals(1, reporte.chapters)
        assertEquals(capitulo, reporte.freedBytes)
    }

    @Test(expected = IllegalArgumentException::class)
    fun `un limite no positivo se rechaza`() = runTest {
        cache.enforceLimit(limitBytes = 0)
    }

    private fun publicar(
        bookId: String,
        chapterIndex: Int,
        audioBytes: Long = AUDIO_BYTES,
        sidecarBytes: Long = SIDECAR_BYTES,
        updatedAt: Long = INSTANT,
        listened: Boolean = true,
    ): ConversionJobEntity {
        val audio = escribir(File(storage.audioRoot, "$bookId/$chapterIndex.ogg"), audioBytes)
        val sidecar = escribir(File(storage.audioRoot, "$bookId/$chapterIndex.json"), sidecarBytes)
        val job = ConversionJobEntity(
            bookId = bookId,
            chapterIndex = chapterIndex,
            state = JobState.DONE,
            progress = 100,
            attempts = 1,
            audioPath = audio.absolutePath,
            sidecarPath = sidecar.absolutePath,
            updatedAt = updatedAt,
        )
        jobDao.seed(listOf(job))
        if (listened) {
            jobDao.seedListening(bookId, chapterIndex = chapterIndex + 1, updatedAt = updatedAt)
        }
        return job
    }

    private fun escribir(file: File, bytes: Long): File {
        file.parentFile?.mkdirs()
        file.writeBytes(ByteArray(bytes.toInt()))
        return file
    }

    private companion object {
        const val INSTANT = 1_700_000_000_000L
        const val AUDIO_BYTES = 1024L
        const val SIDECAR_BYTES = 128L
        const val LIBRO_BYTES = 4096L
        const val STAGED_BYTES = 64L
    }
}
