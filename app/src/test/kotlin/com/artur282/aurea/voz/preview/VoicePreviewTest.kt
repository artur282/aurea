package com.artur282.aurea.voz.preview

import com.artur282.aurea.data.BookEntity
import com.artur282.aurea.tts.TtsConfig
import java.io.File
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

/**
 * Contrato de [VoicePreview] con dobles de la sesión de audio: publica la
 * clave de la voz pedida junto con Preparando/Sonando, termina en Inactivo,
 * convierte un fallo en Error, no reinicia la misma voz en curso y no abre
 * motor cuando no hay texto. Nunca toca sherpa-onnx ni AudioTrack.
 */
class VoicePreviewTest {

    @get:Rule
    val temporaryFolder = TemporaryFolder()

    @Test
    fun `suena con la config pedida, su velocidad y termina en inactivo`() {
        val fabrica = FabricaDeSesionesFalsa()
        val preview = VoicePreview(fabrica = fabrica)
        val config = configDePrueba()
        try {
            preview.iniciar(CLAVE, config, velocidad = 2f, textos = listOf(TEXTO))

            esperar("que abra la sesión") { fabrica.abiertas == 1 }
            val sesion = fabrica.ultima()
            assertTrue(sesion.entrandoAReproducir.await(TIEMPO, TimeUnit.SECONDS))
            assertEquals(EstadoDeMuestra.Preparando, preview.estado.value)
            assertEquals(CLAVE, preview.clave.value)

            sesion.continuar.countDown()
            esperar("que la muestra suene") { preview.estado.value == EstadoDeMuestra.Sonando }

            assertEquals(config.copy(lengthScale = 0.5f), fabrica.configs.single())
            assertEquals(listOf(TEXTO), fabrica.textos.single())
            assertTrue(sesion.reproducida)

            sesion.terminar.countDown()
            esperar("que vuelva a inactivo") { preview.estado.value == EstadoDeMuestra.Inactivo }
            assertTrue(sesion.cerrada.await(TIEMPO, TimeUnit.SECONDS))
            assertNull(preview.clave.value)
        } finally {
            fabrica.liberarTodo()
            preview.close()
        }
    }

    @Test
    fun `pedir la misma voz en curso no abre otra sesion`() {
        val fabrica = FabricaDeSesionesFalsa()
        val preview = VoicePreview(fabrica = fabrica)
        try {
            preview.iniciar(CLAVE, configDePrueba(), velocidad = 1f, textos = listOf(TEXTO))
            esperar("que abra la sesión") { fabrica.abiertas == 1 }
            val sesion = fabrica.ultima()
            assertTrue(sesion.entrandoAReproducir.await(TIEMPO, TimeUnit.SECONDS))

            preview.iniciar(CLAVE, configDePrueba(), velocidad = 1f, textos = listOf(TEXTO))

            assertEquals(1, fabrica.abiertas)
            sesion.continuar.countDown()
            sesion.terminar.countDown()
            esperar("que vuelva a inactivo") { preview.estado.value == EstadoDeMuestra.Inactivo }
        } finally {
            fabrica.liberarTodo()
            preview.close()
        }
    }

    @Test
    fun `detener corta la muestra y libera la sesion`() {
        val fabrica = FabricaDeSesionesFalsa()
        val preview = VoicePreview(fabrica = fabrica)
        try {
            preview.iniciar(CLAVE, configDePrueba(), velocidad = 1f, textos = listOf(TEXTO))
            esperar("que abra la sesión") { fabrica.abiertas == 1 }
            val sesion = fabrica.ultima()
            assertTrue(sesion.entrandoAReproducir.await(TIEMPO, TimeUnit.SECONDS))

            preview.detener()

            assertEquals(EstadoDeMuestra.Inactivo, preview.estado.value)
            assertNull(preview.clave.value)
            sesion.continuar.countDown()
            assertTrue(sesion.cerrada.await(TIEMPO, TimeUnit.SECONDS))
        } finally {
            fabrica.liberarTodo()
            preview.close()
        }
    }

    @Test
    fun `un fallo de la sesion se publica como error`() {
        val fabrica = FabricaDeSesionesFalsa().apply {
            alAbrir = { sesion ->
                sesion.termina = false
                sesion.motivoDeFallo = "el altavoz no arrancó"
            }
        }
        val preview = VoicePreview(fabrica = fabrica)
        try {
            preview.iniciar(CLAVE, configDePrueba(), velocidad = 1f, textos = listOf(TEXTO))
            esperar("que abra la sesión") { fabrica.abiertas == 1 }
            val sesion = fabrica.ultima()
            assertTrue(sesion.entrandoAReproducir.await(TIEMPO, TimeUnit.SECONDS))
            sesion.continuar.countDown()
            sesion.terminar.countDown()

            esperar("que publique el error") {
                preview.estado.value ==
                    EstadoDeMuestra.Error("No se pudo reproducir la muestra: el altavoz no arrancó")
            }
            assertTrue(sesion.cerrada.await(TIEMPO, TimeUnit.SECONDS))
            assertNull(preview.clave.value)
        } finally {
            fabrica.liberarTodo()
            preview.close()
        }
    }

    @Test
    fun `si la sesion no abre el motor se publica el error`() {
        val fabrica = FabricaDeSesionesFalsa().apply {
            alAbrir = { throw IllegalStateException("falta el modelo") }
        }
        val preview = VoicePreview(fabrica = fabrica)
        try {
            preview.iniciar(CLAVE, configDePrueba(), velocidad = 1f, textos = listOf(TEXTO))

            esperar("que publique el error de apertura") {
                preview.estado.value ==
                    EstadoDeMuestra.Error("No se pudo escuchar la muestra: falta el modelo")
            }
            assertNull(preview.clave.value)
        } finally {
            fabrica.liberarTodo()
            preview.close()
        }
    }

    @Test
    fun `sin texto no abre la sesion y muestra el error`() {
        val fabrica = FabricaDeSesionesFalsa()
        val preview = VoicePreview(fabrica = fabrica)
        try {
            preview.iniciar(CLAVE, configDePrueba(), velocidad = 1f, textos = listOf("  ", ""))

            assertEquals(
                EstadoDeMuestra.Error("No hay texto para la muestra"),
                preview.estado.value,
            )
            assertEquals(0, fabrica.abiertas)
            assertNull(preview.clave.value)
        } finally {
            preview.close()
        }
    }

    @Test
    fun `otra voz reemplaza la muestra en curso`() {
        val fabrica = FabricaDeSesionesFalsa()
        val preview = VoicePreview(fabrica = fabrica)
        try {
            preview.iniciar("voz:28", configDePrueba(28), velocidad = 1f, textos = listOf(TEXTO))
            esperar("que abra la primera") { fabrica.abiertas == 1 }
            val primera = fabrica.ultima()
            assertTrue(primera.entrandoAReproducir.await(TIEMPO, TimeUnit.SECONDS))

            preview.iniciar("voz:29", configDePrueba(29), velocidad = 1f, textos = listOf(TEXTO))

            assertEquals("voz:29", preview.clave.value)
            esperar("que abra la segunda") { fabrica.abiertas == 2 }
            val segunda = fabrica.ultima()
            assertEquals("voz:29", preview.clave.value)
            primera.continuar.countDown()
            assertTrue(primera.cerrada.await(TIEMPO, TimeUnit.SECONDS))
            assertTrue(segunda.entrandoAReproducir.await(TIEMPO, TimeUnit.SECONDS))
            segunda.continuar.countDown()
            segunda.terminar.countDown()
            esperar("que termine la segunda") {
                preview.estado.value == EstadoDeMuestra.Inactivo
            }
        } finally {
            fabrica.liberarTodo()
            preview.close()
        }
    }

    @Test
    fun `la sobrecarga con libro conserva su id como clave y no duplica`() {
        val fabrica = FabricaDeSesionesFalsa()
        val preview = VoicePreview(fabrica = fabrica)
        val libro = BookEntity(
            id = "libro-1",
            title = "Uno",
            sourcePath = "/tmp/libro.epub",
            addedAt = 0L,
        )
        try {
            preview.iniciar(libro, configDePrueba(), velocidad = 1f, textos = listOf(TEXTO))
            esperar("que abra la sesión") { fabrica.abiertas == 1 }
            val sesion = fabrica.ultima()
            assertTrue(sesion.entrandoAReproducir.await(TIEMPO, TimeUnit.SECONDS))
            assertEquals("libro-1", preview.clave.value)

            preview.iniciar(libro, configDePrueba(), velocidad = 1f, textos = listOf(TEXTO))

            assertEquals(1, fabrica.abiertas)
            sesion.continuar.countDown()
            sesion.terminar.countDown()
            esperar("que vuelva a inactivo") { preview.estado.value == EstadoDeMuestra.Inactivo }
        } finally {
            fabrica.liberarTodo()
            preview.close()
        }
    }

    private fun esperar(descripcion: String, condicion: () -> Boolean) {
        val limite = System.nanoTime() + TimeUnit.SECONDS.toNanos(TIEMPO)
        while (!condicion()) {
            if (System.nanoTime() > limite) fail("No se cumplió: " + descripcion)
            Thread.sleep(5L)
        }
    }

    private fun configDePrueba(speakerId: Int = 28): TtsConfig {
        val paquete = temporaryFolder.newFolder()
        return TtsConfig(
            modelPath = File(paquete, "model.int8.onnx").apply { writeText("modelo") },
            voicesPath = File(paquete, "voices.bin").apply { writeBytes(byteArrayOf(1, 2, 3)) },
            tokensPath = File(paquete, "tokens.txt").apply { writeText("tokens") },
            espeakDataDir = File(paquete, "espeak-ng-data").apply { mkdirs() },
            speakerId = speakerId,
        )
    }

    private companion object {
        const val CLAVE = "kokoro-int8-multi-lang-v1_0:28"
        const val TEXTO = "Hola, soy Kokoro · ef_dora. Así suena mi voz en tus audiolibros."
        const val TIEMPO = 2L
    }
}

/** Fábrica de sesiones falsas: registra config/textos y deja controlar el audio. */
private class FabricaDeSesionesFalsa : FabricaDeSesionDeMuestra {

    val configs = CopyOnWriteArrayList<TtsConfig>()
    val textos = CopyOnWriteArrayList<List<String>>()
    private val sesiones = CopyOnWriteArrayList<SesionFalsa>()
    var alAbrir: (SesionFalsa) -> Unit = {}

    val abiertas: Int get() = sesiones.size

    override fun abrir(config: TtsConfig, textos: List<String>): SesionDeMuestra {
        configs += config
        this.textos += textos
        val sesion = SesionFalsa()
        sesiones += sesion
        alAbrir(sesion)
        return sesion
    }

    fun ultima(): SesionFalsa = sesiones.last()

    /** Desbloquea todo lo que quede para que no queden hilos colgados. */
    fun liberarTodo() {
        sesiones.forEach { sesion ->
            sesion.continuar.countDown()
            sesion.terminar.countDown()
        }
    }
}

/**
 * Sesión falsa: [reproducir] espera a [continuar] (así el test observa
 * Preparando) y [esperarFin] espera a [terminar] (así observa Sonando).
 */
private class SesionFalsa : SesionDeMuestra {

    val entrandoAReproducir = CountDownLatch(1)
    val continuar = CountDownLatch(1)
    val terminar = CountDownLatch(1)
    val cerrada = CountDownLatch(1)

    var reproducida = false
    var termina = true
    override var motivoDeFallo: String? = null

    override fun reproducir() {
        reproducida = true
        entrandoAReproducir.countDown()
        continuar.await()
    }

    override fun esperarFin(tiempoMaximoMs: Long): Boolean {
        terminar.await()
        return termina
    }

    override fun close() {
        cerrada.countDown()
    }
}
