package com.artur282.aurea.voz

import com.artur282.aurea.voz.preview.EstadoDeMuestra
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Contrato de [conPreviewLocal]: la tarjeta de la voz pedida alterna a
 * «Detener» mientras prepara o suena, un error libera esa tarjeta y publica el
 * mensaje, e inactivo apaga el estado sin borrar el último error.
 */
class VocesUiStatePreviewTest {

    @Test
    fun `preparando asocia la voz y limpia el error anterior`() {
        val estado = VocesUiState(previewLocalError = "viejo")
            .conPreviewLocal(CLAVE, EstadoDeMuestra.Preparando)

        assertEquals(CLAVE, estado.previewLocalSonando)
        assertTrue(estado.previewLocalPreparando)
        assertNull(estado.previewLocalError)
    }

    @Test
    fun `sonando ya no esta preparando`() {
        val estado = VocesUiState(previewLocalSonando = CLAVE, previewLocalPreparando = true)
            .conPreviewLocal(CLAVE, EstadoDeMuestra.Sonando)

        assertEquals(CLAVE, estado.previewLocalSonando)
        assertFalse(estado.previewLocalPreparando)
        assertNull(estado.previewLocalError)
    }

    @Test
    fun `inactivo apaga la voz y conserva el ultimo error`() {
        val estado = VocesUiState(
            previewLocalSonando = CLAVE,
            previewLocalPreparando = true,
            previewLocalError = "sin motor",
        ).conPreviewLocal(CLAVE, EstadoDeMuestra.Inactivo)

        assertNull(estado.previewLocalSonando)
        assertFalse(estado.previewLocalPreparando)
        assertEquals("sin motor", estado.previewLocalError)
    }

    @Test
    fun `un error del preview libera la voz y publica el mensaje`() {
        val estado = VocesUiState(previewLocalSonando = CLAVE, previewLocalPreparando = true)
            .conPreviewLocal(CLAVE, EstadoDeMuestra.Error("el altavoz falló"))

        assertNull(estado.previewLocalSonando)
        assertFalse(estado.previewLocalPreparando)
        assertEquals("el altavoz falló", estado.previewLocalError)
    }

    @Test
    fun `error sin clave vigente no inventa una voz sonando`() {
        val estado = VocesUiState().conPreviewLocal(null, EstadoDeMuestra.Error("sin texto"))

        assertNull(estado.previewLocalSonando)
        assertFalse(estado.previewLocalPreparando)
        assertEquals("sin texto", estado.previewLocalError)
    }

    private companion object {
        const val CLAVE = "kokoro-int8-multi-lang-v1_0:28"
    }
}
