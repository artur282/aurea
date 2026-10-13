package com.artur282.audilibros.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Mapeo de una fusión: los campos editados por el usuario (favorito, anclado,
 * voz, fechas) nunca se pierden; los metadatos que falten se rellenan desde el
 * otro lado.
 */
class BookMergeTest {

    @Test
    fun `fusionar dos filas conserva las preferencias y la fecha mas antigua`() {
        val canonical = BookEntity(
            id = SHA,
            title = "Sangre en el diván",
            author = null,
            sourcePath = "sources/$SHA.epub",
            favorite = false,
            pinned = true,
            voiceId = "voz-b",
            addedAt = 200,
            lastOpenedAt = 500,
        )
        val legacy = BookEntity(
            id = "libro-1",
            title = "Sangre en el diván",
            author = "Ibéyise Pacheco",
            sourcePath = "sources/libro-1.epub",
            coverPath = "covers/libro-1.jpg",
            favorite = true,
            pinned = false,
            voiceId = null,
            addedAt = 100,
            lastOpenedAt = 900,
        )

        val merged = BookMerge.mergeRows(canonical, legacy)

        assertEquals(SHA, merged.id)
        assertEquals("Ibéyise Pacheco", merged.author)
        assertEquals("covers/libro-1.jpg", merged.coverPath)
        assertTrue(merged.favorite)
        assertTrue(merged.pinned)
        assertEquals("voz-b", merged.voiceId)
        assertEquals(100L, merged.addedAt)
        assertEquals(900L, merged.lastOpenedAt)
    }

    @Test
    fun `fusionar dos filas prefiere el titulo con edicion del usuario`() {
        val canonical = BookEntity(id = SHA, title = "Mi título editado", sourcePath = "sources/$SHA.epub", addedAt = 1)
        val legacy = BookEntity(id = "libro-1", title = "Título original", sourcePath = "sources/libro-1.epub", addedAt = 0)

        val merged = BookMerge.mergeRows(canonical, legacy)

        assertEquals("Mi título editado", merged.title)
        assertEquals(SHA, merged.id)
    }

    @Test
    fun `absorber una importacion conserva el titulo editado y las preferencias legacy`() {
        val legacy = BookEntity(
            id = "libro-1",
            title = "Mi título editado",
            author = "Autor viejo",
            sourcePath = "sources/libro-1.epub",
            favorite = true,
            pinned = true,
            voiceId = "voz-a",
            addedAt = 10,
            lastOpenedAt = 20,
        )
        val imported = NewBook(
            id = SHA,
            title = "Sangre en el diván",
            author = "Ibéyise Pacheco",
            series = "Serie",
            language = "es",
            format = BookFormat.EPUB,
            sourcePath = "sources/$SHA.epub",
            coverPath = "covers/$SHA.jpg",
        )

        val merged = BookMerge.absorbImported(legacy, imported, preferImportedMetadata = false)

        assertEquals(SHA, merged.id)
        assertEquals("Mi título editado", merged.title)
        assertEquals("Autor viejo", merged.author)
        assertEquals("Serie", merged.series)
        assertEquals("es", merged.language)
        assertEquals("sources/$SHA.epub", merged.sourcePath)
        assertEquals("covers/$SHA.jpg", merged.coverPath)
        assertTrue(merged.favorite)
        assertTrue(merged.pinned)
        assertEquals("voz-a", merged.voiceId)
        assertEquals(10L, merged.addedAt)
        assertEquals(20L, merged.lastOpenedAt)
        assertEquals(BookStatus.IMPORTED, merged.status)
    }

    @Test
    fun `absorber una importacion con sobrescritura prefiere los metadatos nuevos`() {
        val legacy = BookEntity(
            id = "libro-1",
            title = "Mi título editado",
            sourcePath = "sources/libro-1.epub",
            favorite = true,
            addedAt = 10,
        )
        val imported = NewBook(
            id = SHA,
            title = "Sangre en el diván",
            sourcePath = "sources/$SHA.epub",
        )

        val merged = BookMerge.absorbImported(legacy, imported, preferImportedMetadata = true)

        assertEquals("Sangre en el diván", merged.title)
        assertTrue("El favorito no se pierde al sobrescribir", merged.favorite)
        assertEquals(10, merged.addedAt)
    }

    @Test
    fun `un titulo marcador usa el de la importacion`() {
        val legacy = BookEntity(
            id = "libro-1",
            title = "libro-1",
            sourcePath = "",
            addedAt = 0,
        )
        val imported = NewBook(id = SHA, title = "Sangre en el diván", sourcePath = "sources/$SHA.epub")

        val merged = BookMerge.absorbImported(legacy, imported, preferImportedMetadata = false)

        assertEquals("Sangre en el diván", merged.title)
        assertEquals("sources/$SHA.epub", merged.sourcePath)
        assertFalse(merged.pinned)
    }

    private companion object {
        const val SHA = "19f15ae823a8ab58e744283ac896544d23a828569c0cc7c076a8a10aab2a11c4"
    }
}
