package com.artur282.audilibros.red

import com.sun.net.httpserver.HttpServer
import java.io.File
import java.net.InetSocketAddress
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

/**
 * Contrato de [DescargadorHttpUrlConnection] contra un servidor HTTP local de
 * verdad (JDK `HttpServer`, sin red externa): descarga completa, 4xx como
 * [ErrorHttp], reanudación por `Range` (206), 416 como «ya completo» y
 * cancelación que conserva el `.part` para el siguiente intento.
 */
class DescargadorHttpUrlConnectionTest {

    @get:Rule
    val temporal = TemporaryFolder()

    private val descargador = DescargadorHttpUrlConnection(userAgent = "Audilibros/0.1 (test)")
    private lateinit var server: HttpServer

    private val base: String get() = "http://127.0.0.1:${server.address.port}"

    @After
    fun pararServidor() {
        if (::server.isInitialized) server.stop(0)
    }

    @Test
    fun `descarga el fichero entero y declara el tamano`() = runBlocking {
        arrancar()
        montarDescargaCompleta("/libro")
        val destino = temporal.newFile("libro.epub")

        val respuesta = descargador.descargar("$base/libro", destino) { _, _ -> }

        assertEquals(200, respuesta.codigoHttp)
        assertEquals(CONTENIDO.size.toLong(), respuesta.bytesTotales)
        assertFalse(respuesta.reanudada)
        assertArrayEquals(CONTENIDO, destino.readBytes())
    }

    @Test
    fun `un error http viaja con su codigo`() = runBlocking {
        arrancar()
        server.createContext("/privado") { exchange ->
            exchange.sendResponseHeaders(403, -1)
            exchange.close()
        }
        val destino = temporal.newFile("privado.epub")

        val error = runCatching {
            descargador.descargar("$base/privado", destino) { _, _ -> }
        }.exceptionOrNull()

        assertTrue(error is ErrorHttp)
        assertEquals(403, (error as ErrorHttp).codigo)
    }

    @Test
    fun `reanuda con Range y continua el part existente`() = runBlocking {
        arrancar()
        montarDescargaConRango("/libro")
        val destino = temporal.newFile("libro.epub")
        destino.writeBytes(CONTENIDO.copyOfRange(0, 1000))

        val respuesta = descargador.descargar("$base/libro", destino) { _, _ -> }

        assertEquals(206, respuesta.codigoHttp)
        assertTrue(respuesta.reanudada)
        assertEquals(CONTENIDO.size.toLong(), respuesta.bytesTotales)
        assertArrayEquals(CONTENIDO, destino.readBytes())
    }

    @Test
    fun `un 416 se acepta como descarga ya completa`() = runBlocking {
        arrancar()
        server.createContext("/libro") { exchange ->
            exchange.sendResponseHeaders(416, -1)
            exchange.close()
        }
        val destino = temporal.newFile("libro.epub")
        destino.writeBytes(CONTENIDO)

        val respuesta = descargador.descargar("$base/libro", destino) { _, _ -> }

        assertEquals(416, respuesta.codigoHttp)
        assertTrue(respuesta.reanudada)
        assertEquals(CONTENIDO.size.toLong(), respuesta.bytesTotales)
        assertArrayEquals(CONTENIDO, destino.readBytes())
    }

    @Test
    fun `cancelar no borra el part y deja bytes reanudables`() = runBlocking {
        arrancar()
        montarDescargaLenta("/lento")
        val destino = File(temporal.newFolder("parcial"), "libro.tar.bz2.part")
        val primerTrozo = CompletableDeferred<Unit>()

        val job = launch(Dispatchers.IO) {
            descargador.descargar("$base/lento", destino) { _, _ ->
                primerTrozo.complete(Unit)
            }
        }
        primerTrozo.await()
        job.cancelAndJoin()

        val escritos = destino.length()
        assertTrue("No se escribió nada", escritos > 0)
        assertTrue("Se completó pese a cancelar", escritos < CONTENIDO.size)
    }

    @Test
    fun `getTexto lee el cuerpo y falla con ErrorHttp si no es 200`() = runBlocking {
        arrancar()
        server.createContext("/json") { exchange ->
            val bytes = """{"ok":true}""".toByteArray()
            exchange.sendResponseHeaders(200, bytes.size.toLong())
            exchange.responseBody.use { it.write(bytes) }
        }

        assertEquals("""{"ok":true}""", descargador.getTexto("$base/json"))

        val error = runCatching { descargador.getTexto("$base/ausente") }.exceptionOrNull()
        assertTrue(error is ErrorHttp)
        assertEquals(404, (error as ErrorHttp).codigo)
    }

    private fun arrancar() {
        server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        server.createContext("/ausente") { exchange ->
            exchange.sendResponseHeaders(404, -1)
            exchange.close()
        }
        server.start()
    }

    private fun montarDescargaCompleta(ruta: String) {
        server.createContext(ruta) { exchange ->
            exchange.sendResponseHeaders(200, CONTENIDO.size.toLong())
            exchange.responseBody.use { it.write(CONTENIDO) }
        }
    }

    private fun montarDescargaConRango(ruta: String) {
        server.createContext(ruta) { exchange ->
            val desde = exchange.requestHeaders.getFirst("Range")
                ?.removePrefix("bytes=")
                ?.substringBefore('-')
                ?.toIntOrNull() ?: 0
            val restantes = CONTENIDO.size - desde
            exchange.responseHeaders.add(
                "Content-Range",
                "bytes $desde-${CONTENIDO.size - 1}/${CONTENIDO.size}",
            )
            exchange.sendResponseHeaders(206, restantes.toLong())
            exchange.responseBody.use { it.write(CONTENIDO, desde, restantes) }
        }
    }

    private fun montarDescargaLenta(ruta: String) {
        server.createContext(ruta) { exchange ->
            exchange.sendResponseHeaders(200, CONTENIDO.size.toLong())
            exchange.responseBody.use { salida ->
                CONTENIDO.toList().chunked(64).forEach { trozo ->
                    runCatching {
                        salida.write(trozo.toByteArray())
                        salida.flush()
                    }
                    Thread.sleep(20)
                }
            }
        }
    }

    private companion object {
        val CONTENIDO = ByteArray(4096) { indice -> (indice % 251).toByte() }
    }
}
