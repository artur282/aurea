package com.artur282.audilibros.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Identidad canónica de un libro: SHA-256 en minúsculas. Las filas con
 * cualquier otro id son legacy y sólo se reutilizan si título y tamaño
 * coinciden con el contenido que se está importando.
 */
class BookIdentityTest {

    @Test
    fun `un sha 256 en minusculas es canonico`() {
        assertTrue(BookIdentity.isCanonical(SHA))
    }

    @Test
    fun `un id legacy no es canonico`() {
        assertFalse(BookIdentity.isCanonical("libro-1"))
        assertFalse(BookIdentity.isCanonical("19F15AE823A8AB58E744283AC896544D23A828569C0CC7C076A8A10AAB2A11C4"))
        assertFalse(BookIdentity.isCanonical(""))
    }

    @Test
    fun `el match legacy exige mismo titulo normalizado y mismo tamano`() {
        val candidates = listOf(
            BookIdentity.Candidate(id = "libro-1", title = "  SANGRE en el diván ", sourceSizeBytes = 454_678),
            BookIdentity.Candidate(id = "libro-2", title = "Sangre en el diván", sourceSizeBytes = 1),
        )

        assertEquals(
            "libro-1",
            BookIdentity.findLegacyMatch("Sangre en el diván", 454_678, candidates),
        )
    }

    @Test
    fun `un tamano distinto no es el mismo libro`() {
        val candidates = listOf(
            BookIdentity.Candidate(id = "libro-1", title = "Sangre en el diván", sourceSizeBytes = 1),
        )

        assertNull(BookIdentity.findLegacyMatch("Sangre en el diván", 454_678, candidates))
    }

    @Test
    fun `un origen desaparecido no confirma identidad`() {
        val candidates = listOf(
            BookIdentity.Candidate(id = "libro-1", title = "Sangre en el diván", sourceSizeBytes = null),
        )

        assertNull(BookIdentity.findLegacyMatch("Sangre en el diván", 454_678, candidates))
    }

    @Test
    fun `una fila canonica nunca es candidata legacy`() {
        val candidates = listOf(
            BookIdentity.Candidate(id = SHA, title = "Sangre en el diván", sourceSizeBytes = 454_678),
        )

        assertNull(BookIdentity.findLegacyMatch("Sangre en el diván", 454_678, candidates))
    }

    private companion object {
        const val SHA = "19f15ae823a8ab58e744283ac896544d23a828569c0cc7c076a8a10aab2a11c4"
    }
}
