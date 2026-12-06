package com.artur282.aurea.voz.preview

import com.artur282.aurea.tts.KokoroSpanishVoices
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

/**
 * Contrato de [SeleccionDePreviewLocal]: la prueba resuelve la config de la
 * voz pedida con su propio speakerId (las 3 Kokoro comparten paquete pero no
 * hablante) y le adjunta la frase fija con su nombre. Sin motor ni Android.
 */
class SeleccionDePreviewLocalTest {

    @get:Rule
    val temporaryFolder = TemporaryFolder()

    @Test
    fun `cada voz Kokoro resuelve su propio hablante`() {
        val roots = listOf(paqueteKokoro())

        val muestras = KokoroSpanishVoices.ALL.map { voz ->
            val id = KokoroSpanishVoices.idFor(KokoroSpanishVoices.PACKAGE_ID, voz.speakerId)
            SeleccionDePreviewLocal.para(roots, id, "Kokoro · " + voz.name)
        }

        assertEquals(KokoroSpanishVoices.ALL.map { it.speakerId }, muestras.map { it?.config?.speakerId })
        assertEquals(1, muestras.mapNotNull { it?.config?.modelPath }.distinct().size)
    }

    @Test
    fun `la config apunta al paquete compartido y no a otra voz`() {
        val roots = listOf(paqueteKokoro())
        val id = KokoroSpanishVoices.idFor(KokoroSpanishVoices.PACKAGE_ID, 29)

        val muestra = SeleccionDePreviewLocal.para(roots, id, "Kokoro · em_alex")

        assertNotNull(muestra)
        assertEquals(
            KokoroSpanishVoices.PACKAGE_ID,
            muestra?.config?.modelPath?.parentFile?.name,
        )
        assertEquals(29, muestra?.config?.speakerId)
    }

    @Test
    fun `el texto de la muestra lleva el nombre visible`() {
        val roots = listOf(paqueteKokoro())
        val id = KokoroSpanishVoices.idFor(KokoroSpanishVoices.PACKAGE_ID, 28)

        val muestra = SeleccionDePreviewLocal.para(roots, id, "Kokoro · ef_dora")

        assertEquals(
            "Hola, soy Kokoro · ef_dora. Así suena mi voz en tus audiolibros.",
            muestra?.texto,
        )
    }

    @Test
    fun `una voz cuyo paquete no esta instalado no tiene muestra`() {
        val roots = listOf(paqueteKokoro())

        assertNull(
            SeleccionDePreviewLocal.para(
                roots,
                KokoroSpanishVoices.idFor("otro-paquete", 28),
                "Otra",
            ),
        )
    }

    @Test
    fun `sin raices no hay muestra`() {
        assertNull(SeleccionDePreviewLocal.para(emptyList(), "paquete:28", "Voz"))
    }

    /** Crea el paquete Kokoro completo con las 4 piezas que valida el motor. */
    private fun paqueteKokoro(): File {
        val raiz = temporaryFolder.newFolder("voices")
        val paquete = File(raiz, KokoroSpanishVoices.PACKAGE_ID).apply { mkdirs() }
        File(paquete, "model.int8.onnx").writeText("modelo")
        File(paquete, "voices.bin").writeBytes(byteArrayOf(1, 2, 3))
        File(paquete, "tokens.txt").writeText("tokens")
        File(paquete, "espeak-ng-data").mkdirs()
        return raiz
    }
}
