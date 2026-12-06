package com.artur282.aurea.core.update

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class VersionAureaTest {

    @Test
    fun parseaTagsConYsinV() {
        assertEquals(VersionAurea(1, 4, 0), VersionAurea.parse("v1.4.0"))
        assertEquals(VersionAurea(1, 4, 0), VersionAurea.parse("1.4.0"))
        assertEquals(VersionAurea(2, 0, 0), VersionAurea.parse("v2"))
        assertEquals(VersionAurea(1, 5, 0), VersionAurea.parse("1.5"))
        assertNull(VersionAurea.parse(null))
        assertNull(VersionAurea.parse("sin version"))
    }

    @Test
    fun comparaMajorMinorPatch() {
        assertTrue(VersionAurea(1, 5, 0) > VersionAurea(1, 4, 9))
        assertTrue(VersionAurea(2, 0, 0) > VersionAurea(1, 99, 99))
        assertEquals(0, VersionAurea(1, 4, 0).compareTo(VersionAurea(1, 4, 0)))
    }

    @Test
    fun esMasNuevaSoloSiEsEstrictamentePosterior() {
        assertTrue(VersionAurea.esMasNueva("1.4.0", "v1.5.0"))
        assertFalse(VersionAurea.esMasNueva("1.4.0", "v1.4.0"))
        assertFalse(VersionAurea.esMasNueva("1.5.0", "v1.4.9"))
        assertFalse(VersionAurea.esMasNueva(null, "v2.0.0"))
    }
}
