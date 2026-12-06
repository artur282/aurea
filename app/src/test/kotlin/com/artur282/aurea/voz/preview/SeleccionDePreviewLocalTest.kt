package com.artur282.aurea.voz.preview

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

/**
 * Contrato de [SeleccionDePreviewLocal]: la prueba resuelve la config de la voz
 * pedida (no la predeterminada) y le adjunta la frase fija con su nombre. Sin
 * motor ni Android.
 */
class SeleccionDePreviewLocalTest {

    @get:Rule
    val temporaryFolder = TemporaryFolder()

    @Test
    fun `una voz Piper instalada resuelve su propia config`() {
        val roots = listOf(raizCon(PAQUETE))

        val muestra = SeleccionDePreviewLocal.para(roots, PAQUETE, "Piper · davefx")

        assertNotNull(muestra)
        assertEquals(PAQUETE, muestra?.config?.modelPath?.parentFile?.name)
    }

    @Test
    fun `dos paquetes distintos resuelven cada uno el suyo`() {
        val roots = listOf(raizCon(PAQUETE, OTRO_PAQUETE))

        val primera = SeleccionDePreviewLocal.para(roots, PAQUETE, "Piper · davefx")
        val segunda = SeleccionDePreviewLocal.para(roots, OTRO_PAQUETE, "Piper · carlfm")

        assertEquals(PAQUETE, primera?.config?.modelPath?.parentFile?.name)
        assertEquals(OTRO_PAQUETE, segunda?.config?.modelPath?.parentFile?.name)
        assertFalse(primera?.config?.modelPath == segunda?.config?.modelPath)
    }

    @Test
    fun `el texto de la muestra lleva el nombre visible`() {
        val roots = listOf(raizCon(PAQUETE))

        val muestra = SeleccionDePreviewLocal.para(roots, PAQUETE, "Piper · davefx")

        assertEquals(
            "Hola, soy Piper · davefx. Así suena mi voz en tus audiolibros.",
            muestra?.texto,
        )
    }

    @Test
    fun `una voz cuyo paquete no esta instalado no tiene muestra`() {
        val roots = listOf(raizCon(PAQUETE))

        assertNull(SeleccionDePreviewLocal.para(roots, "otro-paquete", "Otra"))
    }

    @Test
    fun `un paquete Kokoro obsoleto no tiene muestra`() {
        val raiz = temporaryFolder.newFolder("voices")
        val paquete = File(raiz, "kokoro-int8-multi-lang-v1_0").apply { mkdirs() }
        File(paquete, "model.int8.onnx").writeText("modelo")
        File(paquete, "voices.bin").writeBytes(byteArrayOf(1, 2, 3))
        File(paquete, "tokens.txt").writeText("tokens")
        File(paquete, "espeak-ng-data").mkdirs()

        assertNull(
            SeleccionDePreviewLocal.para(
                listOf(raiz),
                "kokoro-int8-multi-lang-v1_0:28",
                "Kokoro · ef_dora",
            ),
        )
    }

    @Test
    fun `sin raices no hay muestra`() {
        assertNull(SeleccionDePreviewLocal.para(emptyList(), PAQUETE, "Voz"))
    }

    /** Raiz de voces con los paquetes Piper pedidos, con las piezas que valida el motor. */
    private fun raizCon(vararg paquetes: String): File {
        val raiz = temporaryFolder.newFolder("voices")
        paquetes.forEach { nombre ->
            val paquete = File(raiz, nombre).apply { mkdirs() }
            File(paquete, "model.onnx").writeText("modelo")
            File(paquete, "tokens.txt").writeText("tokens")
            File(paquete, "espeak-ng-data").mkdirs()
        }
        return raiz
    }

    private companion object {
        const val PAQUETE = "vits-piper-es_ES-davefx-medium-int8"
        const val OTRO_PAQUETE = "vits-piper-es_ES-carlfm-x_low-int8"
    }
}
