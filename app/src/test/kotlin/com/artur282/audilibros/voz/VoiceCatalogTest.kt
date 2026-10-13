package com.artur282.audilibros.voz

import com.artur282.audilibros.data.VoiceEntity
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

/**
 * Pruebas JVM de [VoiceCatalog] con directorios temporales: validación de las
 * 3 piezas con [com.artur282.audilibros.tts.VoiceFiles], tamaño real en disco,
 * mapeo disco ↔ fila de Room, orden y borrado seguro.
 */
class VoiceCatalogTest {

    @get:Rule
    val temporaryFolder = TemporaryFolder()

    @Test
    fun `scan valida las tres piezas y suma el tamano en disco`() {
        val root = temporaryFolder.newFolder("voices")
        val esperado = crearVoz(root, "es_ES-davefx-medium", completa = true)

        val voz = VoiceCatalog.scan(listOf(root), emptyMap()).single()

        assertEquals("es_ES-davefx-medium", voz.id)
        assertEquals("es_ES-davefx-medium", voz.name)
        assertEquals("es-ES", voz.language)
        assertEquals(esperado, voz.sizeBytes)
        assertNull(voz.speakerId)
        assertTrue(voz.installed)
    }

    @Test
    fun `una carpeta incompleta se lista como no instalada`() {
        val root = temporaryFolder.newFolder("voices")
        val directorio = File(root, "voz-a-medias").apply { mkdirs() }
        File(directorio, "voz-a-medias.onnx").writeText("modelo")

        val voz = VoiceCatalog.scan(listOf(root), emptyMap()).single()

        assertFalse(voz.installed)
    }

    @Test
    fun `las entradas ocultas como el staging no son voces`() {
        val root = temporaryFolder.newFolder("voices")
        crearVoz(root, "voz-buena", completa = true)
        File(root, ".import").apply { mkdirs() }
        File(root, ".oculta").apply { mkdirs() }

        val ids = VoiceCatalog.scan(listOf(root), emptyMap()).map { it.id }

        assertEquals(listOf("voz-buena"), ids)
    }

    @Test
    fun `la fila de room aporta nombre idioma y hablante`() {
        val root = temporaryFolder.newFolder("voices")
        crearVoz(root, "voz-de-room", completa = true)
        val fila = VoiceEntity(
            id = "voz-de-room",
            name = "Helena Neural",
            language = "es-MX",
            sizeBytes = 1,
            speakerId = 1,
            installedAt = 7,
        )

        val voz = VoiceCatalog.scan(listOf(root), mapOf(fila.id to fila)).single()

        assertEquals("Helena Neural", voz.name)
        assertEquals("es-MX", voz.language)
        assertEquals(1, voz.speakerId)
    }

    @Test
    fun `si el id se repite entre raices gana la primera`() {
        val preferida = temporaryFolder.newFolder("filesDir")
        val externa = temporaryFolder.newFolder("mediaDir")
        val esperado = crearVoz(preferida, "voz-repetida", completa = true, bytesModelo = 128)
        crearVoz(externa, "voz-repetida", completa = true, bytesModelo = 4096)

        val voz = VoiceCatalog.scan(listOf(preferida, externa), emptyMap()).single()

        assertEquals("Debe medir la copia de la primera raíz", esperado, voz.sizeBytes)
    }

    @Test
    fun `borrar quita la carpeta de todas las raices y rechaza ids inseguros`() {
        val raizA = temporaryFolder.newFolder("a")
        val raizB = temporaryFolder.newFolder("b")
        crearVoz(raizA, "voz-a-borrar", completa = true)
        crearVoz(raizB, "voz-a-borrar", completa = true)
        val centinela = File(raizA, "otra-voz").apply { mkdirs() }

        assertTrue(VoiceCatalog.deleteDirectories(listOf(raizA, raizB), "voz-a-borrar"))

        assertFalse(File(raizA, "voz-a-borrar").exists())
        assertFalse(File(raizB, "voz-a-borrar").exists())
        assertTrue(centinela.isDirectory)
        assertFalse(VoiceCatalog.deleteDirectories(listOf(raizA), ".."))
        assertTrue(raizA.isDirectory)
    }

    @Test
    fun `ordenar usa el nombre sin mayusculas o el tamano descendente`() {
        val zeta = VoiceInfo("a", "Zeta", null, 50, null, installed = true)
        val alfa = VoiceInfo("b", "alfa", null, 30, null, installed = true)

        assertEquals(
            listOf("b", "a"),
            VoiceCatalog.ordenar(listOf(zeta, alfa), VoiceOrder.NOMBRE).map { it.id },
        )
        assertEquals(
            listOf("a", "b"),
            VoiceCatalog.ordenar(listOf(zeta, alfa), VoiceOrder.TAMANO).map { it.id },
        )
    }

    @Test
    fun `el idioma se deduce del nombre piper`() {
        assertEquals("es-ES", languageTagFromId("es_ES-davefx-medium"))
        assertEquals("es-MX", languageTagFromId("vits-piper-es_MX-ald-medium"))
        assertEquals("en-US", languageTagFromId("en_US-lessac-medium"))
        assertNull(languageTagFromId("mi-voz"))
        assertNull(languageTagFromId("espeak-ng-data"))
    }

    @Test
    fun `el tamano se formatea en kb mb y gb`() {
        assertEquals("0 B", formatVoiceSize(0))
        assertEquals("812 B", formatVoiceSize(812))
        assertEquals("2 KB", formatVoiceSize(2048))
        assertEquals("145,0 MB", formatVoiceSize(145L * 1024 * 1024))
        assertEquals("2,50 GB", formatVoiceSize(5L * 1024 * 1024 * 1024 / 2))
    }

    private fun crearVoz(
        root: File,
        id: String,
        completa: Boolean,
        bytesModelo: Int = 2048,
    ): Long {
        val directorio = File(root, id).apply { mkdirs() }
        File(directorio, "$id.onnx").writeBytes(ByteArray(bytesModelo))
        if (completa) {
            File(directorio, "tokens.txt").writeBytes(ByteArray(512))
            File(directorio, "espeak-ng-data").apply { mkdirs() }
            File(directorio, "espeak-ng-data/datos.bin").writeBytes(ByteArray(1024))
        }
        return VoiceCatalog.sizeInBytes(directorio)
    }
}
