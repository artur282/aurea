package com.artur282.aurea.voz

import com.artur282.aurea.data.VoiceEntity
import com.artur282.aurea.tts.KokoroSpanishVoices
import com.artur282.aurea.tts.TtsConfig
import com.artur282.aurea.voz.catalogo.FAMILIA_KOKORO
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
 * Contrato del catálogo instalado: un paquete Kokoro da tres voces españolas y
 * un paquete VITS/Piper da una sola voz monohablante.
 */
class VoiceCatalogTest {

    @get:Rule
    val temporaryFolder = TemporaryFolder()

    @Test
    fun `un paquete completo da una voz por cada hablante español`() {
        val root = temporaryFolder.newFolder("voices")
        val esperado = crearPaquete(root, "kokoro-int8-multi-lang-v1_0")

        val voces = VoiceCatalog.scan(listOf(root), emptyMap())

        assertEquals(KokoroSpanishVoices.ALL.map { KokoroSpanishVoices.idFor("kokoro-int8-multi-lang-v1_0", it.speakerId) }, voces.map { it.id })
        assertTrue(voces.all { it.installed })
        assertTrue(voces.all { it.sizeBytes == esperado })
        assertTrue(voces.all { it.language == "es" })
        assertEquals(KokoroSpanishVoices.ALL.map { it.speakerId }, voces.map { it.speakerId })
        assertTrue(voces.all { it.family == FAMILIA_KOKORO })
    }

    @Test
    fun `un paquete VITS da una fila instalada monohablante y de familia Piper`() {
        val root = temporaryFolder.newFolder("voices")
        val carpeta = "vits-piper-es_ES-davefx-medium-int8"
        val esperado = crearPaqueteVits(root, carpeta)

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
    fun `la fila de room aporta nombre e idioma a una voz VITS`() {
        val root = temporaryFolder.newFolder("voices")
        val carpeta = "vits-piper-es_MX-ald-medium-int8"
        crearPaqueteVits(root, carpeta)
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
    fun `Kokoro y VITS conviven en la misma raiz`() {
        val root = temporaryFolder.newFolder("voices")
        crearPaquete(root, "kokoro-int8-multi-lang-v1_0")
        crearPaqueteVits(root, "vits-piper-es_ES-carlfm-x_low-int8")

        val voces = VoiceCatalog.scan(listOf(root), emptyMap())

        assertEquals(4, voces.size)
        assertEquals(3, voces.count { it.family == FAMILIA_KOKORO })
        assertEquals(
            listOf("vits-piper-es_ES-carlfm-x_low-int8"),
            voces.filter { it.family == FAMILIA_PIPER }.map { it.id },
        )
        assertTrue(voces.all { it.installed })
    }

    @Test
    fun `una carpeta incompleta se lista como no instalada`() {
        val root = temporaryFolder.newFolder("voices")
        File(root, "voz-a-medias").apply { mkdirs() }
            .let { File(it, "model.int8.onnx").writeText("modelo") }

        val voz = VoiceCatalog.scan(listOf(root), emptyMap()).single()

        assertFalse(voz.installed)
        assertEquals("voz-a-medias", voz.id)
        assertEquals(FAMILIA_KOKORO, voz.family)
    }

    @Test
    fun `las entradas ocultas como el staging no son voces`() {
        val root = temporaryFolder.newFolder("voices")
        crearPaquete(root, "kokoro")
        crearPaqueteVits(root, "vits-piper-es_ES-davefx-medium-int8")
        File(root, ".import").mkdirs()
        File(root, ".oculta").mkdirs()

        assertEquals(4, VoiceCatalog.scan(listOf(root), emptyMap()).size)
    }

    @Test
    fun `la fila de room aporta nombre e idioma al hablante`() {
        val root = temporaryFolder.newFolder("voices")
        crearPaquete(root, "kokoro")
        val id = KokoroSpanishVoices.idFor("kokoro", 29)
        val fila = VoiceEntity(
            id = id, name = "Emilia Neural", language = "es-AR",
            sizeBytes = 1, speakerId = 29, installedAt = 7,
        )

        val voz = VoiceCatalog.scan(listOf(root), mapOf(id to fila))
            .first { it.id == id }

        assertEquals("Emilia Neural", voz.name)
        assertEquals("es-AR", voz.language)
        assertEquals(29, voz.speakerId)
    }

    @Test
    fun `si el paquete se repite entre raices gana la primera`() {
        val preferida = temporaryFolder.newFolder("filesDir")
        val externa = temporaryFolder.newFolder("mediaDir")
        val esperado = crearPaquete(preferida, "kokoro", bytesModelo = 128)
        crearPaquete(externa, "kokoro", bytesModelo = 4096)

        val voces = VoiceCatalog.scan(listOf(preferida, externa), emptyMap())

        assertEquals(3, voces.size)
        assertTrue(voces.all { it.sizeBytes == esperado })
    }

    @Test
    fun `si una voz VITS se repite entre raices gana la primera`() {
        val preferida = temporaryFolder.newFolder("filesDir")
        val externa = temporaryFolder.newFolder("mediaDir")
        val esperado = crearPaqueteVits(preferida, "vits-piper-es_MX-ald-medium-int8", bytesModelo = 128)
        crearPaqueteVits(externa, "vits-piper-es_MX-ald-medium-int8", bytesModelo = 4096)

        val voces = VoiceCatalog.scan(listOf(preferida, externa), emptyMap())

        assertEquals(1, voces.size)
        assertEquals(esperado, voces.single().sizeBytes)
    }

    @Test
    fun `borrar una voz borra el paquete compartido en todas las raices`() {
        val raizA = temporaryFolder.newFolder("a")
        val raizB = temporaryFolder.newFolder("b")
        crearPaquete(raizA, "kokoro")
        crearPaquete(raizB, "kokoro")
        val centinela = File(raizA, "otra-voz").apply { mkdirs() }
        val id = KokoroSpanishVoices.idFor("kokoro", 28)

        assertTrue(VoiceCatalog.deleteDirectories(listOf(raizA, raizB), id))

        assertFalse(File(raizA, "kokoro").exists())
        assertFalse(File(raizB, "kokoro").exists())
        assertTrue(centinela.isDirectory)
        assertFalse(VoiceCatalog.deleteDirectories(listOf(raizA), ".."))
    }

    @Test
    fun `borrar una voz VITS usa el nombre de la carpeta`() {
        val raiz = temporaryFolder.newFolder("voices")
        val carpeta = "vits-piper-es_ES-davefx-medium-int8"
        crearPaqueteVits(raiz, carpeta)

        assertTrue(VoiceCatalog.deleteDirectories(listOf(raiz), carpeta))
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
        assertNull(languageTagFromId("kokoro-int8-multi-lang-v1_0"))
    }

    @Test
    fun `el tamano se formatea en kb mb y gb`() {
        assertEquals("0 B", formatVoiceSize(0))
        assertEquals("812 B", formatVoiceSize(812))
        assertEquals("2 KB", formatVoiceSize(2048))
        assertEquals("145,0 MB", formatVoiceSize(145L * 1024 * 1024))
        assertEquals("2,50 GB", formatVoiceSize(5L * 1024 * 1024 * 1024 / 2))
    }

    private fun crearPaquete(root: File, nombre: String, bytesModelo: Int = 2048): Long {
        val directorio = File(root, nombre).apply { mkdirs() }
        File(directorio, "model.int8.onnx").writeBytes(ByteArray(bytesModelo))
        File(directorio, "voices.bin").writeBytes(ByteArray(64))
        File(directorio, "tokens.txt").writeBytes(ByteArray(512))
        File(directorio, "espeak-ng-data/datos.bin").apply {
            parentFile.mkdirs()
            writeBytes(ByteArray(1024))
        }
        return VoiceCatalog.sizeInBytes(directorio)
    }

    private fun crearPaqueteVits(root: File, nombre: String, bytesModelo: Int = 4096): Long {
        val directorio = File(root, nombre).apply { mkdirs() }
        File(directorio, "model.onnx").writeBytes(ByteArray(bytesModelo))
        File(directorio, "tokens.txt").writeBytes(ByteArray(512))
        File(directorio, "espeak-ng-data/datos.bin").apply {
            parentFile.mkdirs()
            writeBytes(ByteArray(1024))
        }
        return VoiceCatalog.sizeInBytes(directorio)
    }
}
