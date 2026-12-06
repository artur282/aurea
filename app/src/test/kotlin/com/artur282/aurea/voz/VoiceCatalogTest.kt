package com.artur282.aurea.voz

import com.artur282.aurea.data.VoiceEntity
import com.artur282.aurea.tts.TtsConfig
import com.artur282.aurea.voz.catalogo.FAMILIA_PIPER
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

/**
 * Contrato del catálogo instalado: cada paquete VITS/Piper da una sola voz
 * monohablante; un paquete Kokoro obsoleto se lista como incompleto.
 */
class VoiceCatalogTest {

    @get:Rule
    val temporaryFolder = TemporaryFolder()

    @Test
    fun `un paquete VITS da una fila instalada monohablante y de familia Piper`() {
        val root = temporaryFolder.newFolder("voices")
        val carpeta = "vits-piper-es_ES-davefx-medium-int8"
        val esperado = crearPaquete(root, carpeta)

        val voz = VoiceCatalog.scan(listOf(root), emptyMap()).single()

        assertEquals(carpeta, voz.id)
        assertEquals("Piper · " + carpeta, voz.name)
        assertEquals("es-ES", voz.language)
        assertEquals(esperado, voz.sizeBytes)
        assertEquals(TtsConfig.VITS_SPEAKER_ID, voz.speakerId)
        assertTrue(voz.installed)
        assertEquals(FAMILIA_PIPER, voz.family)
    }

    @Test
    fun `la fila de room aporta nombre e idioma a una voz`() {
        val root = temporaryFolder.newFolder("voices")
        val carpeta = "vits-piper-es_MX-ald-medium-int8"
        crearPaquete(root, carpeta)
        val fila = VoiceEntity(
            id = carpeta, name = "Ald (México)", language = "es-MX",
            sizeBytes = 1, speakerId = 0, installedAt = 7,
        )

        val voz = VoiceCatalog.scan(listOf(root), mapOf(carpeta to fila)).single()

        assertEquals("Ald (México)", voz.name)
        assertEquals("es-MX", voz.language)
        assertEquals(0, voz.speakerId)
        assertEquals(FAMILIA_PIPER, voz.family)
    }

    @Test
    fun `dos paquetes en la misma raiz dan dos voces`() {
        val root = temporaryFolder.newFolder("voices")
        crearPaquete(root, "vits-piper-es_ES-davefx-medium-int8")
        crearPaquete(root, "vits-piper-es_ES-carlfm-x_low-int8")

        val voces = VoiceCatalog.scan(listOf(root), emptyMap())

        assertEquals(2, voces.size)
        assertTrue(voces.all { it.family == FAMILIA_PIPER })
        assertTrue(voces.all { it.installed })
    }

    @Test
    fun `un paquete Kokoro obsoleto se lista como no instalado`() {
        val root = temporaryFolder.newFolder("voices")
        crearPaqueteKokoro(root, "kokoro-int8-multi-lang-v1_0")

        val voz = VoiceCatalog.scan(listOf(root), emptyMap()).single()

        assertFalse(voz.installed)
        assertEquals("kokoro-int8-multi-lang-v1_0", voz.id)
        assertNull(voz.speakerId)
    }

    @Test
    fun `una carpeta incompleta se lista como no instalada`() {
        val root = temporaryFolder.newFolder("voices")
        File(root, "voz-a-medias").apply { mkdirs() }
            .let { File(it, "model.onnx").writeText("modelo") }

        val voz = VoiceCatalog.scan(listOf(root), emptyMap()).single()

        assertFalse(voz.installed)
        assertEquals("voz-a-medias", voz.id)
        assertEquals(FAMILIA_PIPER, voz.family)
    }

    @Test
    fun `las entradas ocultas como el staging no son voces`() {
        val root = temporaryFolder.newFolder("voices")
        crearPaquete(root, "vits-piper-es_ES-davefx-medium-int8")
        File(root, ".import").mkdirs()
        File(root, ".oculta").mkdirs()

        assertEquals(1, VoiceCatalog.scan(listOf(root), emptyMap()).size)
    }

    @Test
    fun `si el paquete se repite entre raices gana la primera`() {
        val preferida = temporaryFolder.newFolder("filesDir")
        val externa = temporaryFolder.newFolder("mediaDir")
        val carpeta = "vits-piper-es_MX-ald-medium-int8"
        val esperado = crearPaquete(preferida, carpeta, bytesModelo = 128)
        crearPaquete(externa, carpeta, bytesModelo = 4096)

        val voces = VoiceCatalog.scan(listOf(preferida, externa), emptyMap())

        assertEquals(1, voces.size)
        assertEquals(esperado, voces.single().sizeBytes)
    }

    @Test
    fun `borrar una voz borra el paquete en todas las raices`() {
        val raizA = temporaryFolder.newFolder("a")
        val raizB = temporaryFolder.newFolder("b")
        val carpeta = "vits-piper-es_ES-davefx-medium-int8"
        crearPaquete(raizA, carpeta)
        crearPaquete(raizB, carpeta)
        val centinela = File(raizA, "otra-voz").apply { mkdirs() }

        assertTrue(VoiceCatalog.deleteDirectories(listOf(raizA, raizB), carpeta))

        assertFalse(File(raizA, carpeta).exists())
        assertFalse(File(raizB, carpeta).exists())
        assertTrue(centinela.isDirectory)
        assertFalse(VoiceCatalog.deleteDirectories(listOf(raizA), ".."))
    }

    @Test
    fun `borrar tolera un id con sufijo de hablante`() {
        val raiz = temporaryFolder.newFolder("voices")
        val carpeta = "vits-piper-es_ES-davefx-medium-int8"
        crearPaquete(raiz, carpeta)

        assertTrue(VoiceCatalog.deleteDirectories(listOf(raiz), carpeta + ":0"))
        assertFalse(File(raiz, carpeta).exists())
    }

    @Test
    fun `ordenar usa el nombre sin mayusculas o el tamano descendente`() {
        val zeta = VoiceInfo("a", "Zeta", null, 50, null, installed = true)
        val alfa = VoiceInfo("b", "alfa", null, 30, null, installed = true)

        assertEquals(listOf("b", "a"), VoiceCatalog.ordenar(listOf(zeta, alfa), VoiceOrder.NOMBRE).map { it.id })
        assertEquals(listOf("a", "b"), VoiceCatalog.ordenar(listOf(zeta, alfa), VoiceOrder.TAMANO).map { it.id })
    }

    @Test
    fun `el idioma heredado se deduce del nombre de carpeta`() {
        assertEquals("es-ES", languageTagFromId("es_ES-davefx-medium"))
        assertEquals("es-MX", languageTagFromId("vits-piper-es_MX-ald-medium"))
        assertNull(languageTagFromId("voz-sin-pais"))
    }

    @Test
    fun `el tamano se formatea en kb mb y gb`() {
        assertEquals("0 B", formatVoiceSize(0))
        assertEquals("812 B", formatVoiceSize(812))
        assertEquals("2 KB", formatVoiceSize(2048))
        assertEquals("145,0 MB", formatVoiceSize(145L * 1024 * 1024))
        assertEquals("2,50 GB", formatVoiceSize(5L * 1024 * 1024 * 1024 / 2))
    }

    private fun crearPaquete(root: File, nombre: String, bytesModelo: Int = 4096): Long {
        val directorio = File(root, nombre).apply { mkdirs() }
        File(directorio, "model.onnx").writeBytes(ByteArray(bytesModelo))
        File(directorio, "tokens.txt").writeBytes(ByteArray(512))
        File(directorio, "espeak-ng-data/datos.bin").apply {
            parentFile.mkdirs()
            writeBytes(ByteArray(1024))
        }
        return VoiceCatalog.sizeInBytes(directorio)
    }

    private fun crearPaqueteKokoro(root: File, nombre: String): Long {
        val directorio = File(root, nombre).apply { mkdirs() }
        File(directorio, "model.int8.onnx").writeBytes(ByteArray(2048))
        File(directorio, "voices.bin").writeBytes(ByteArray(64))
        File(directorio, "tokens.txt").writeBytes(ByteArray(512))
        File(directorio, "espeak-ng-data/datos.bin").apply {
            parentFile.mkdirs()
            writeBytes(ByteArray(1024))
        }
        return VoiceCatalog.sizeInBytes(directorio)
    }
}
