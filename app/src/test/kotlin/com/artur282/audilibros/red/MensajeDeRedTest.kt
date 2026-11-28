package com.artur282.audilibros.red

import com.artur282.audilibros.voz.descarga.ChecksumInvalidoException
import java.io.IOException
import java.net.ConnectException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Contrato de [MensajeDeRed]: cada familia de fallo de una descarga manual
 * tiene un aviso honesto y accionable; un fallo desconocido conserva su
 * mensaje técnico en vez de mentir.
 */
class MensajeDeRedTest {

    @Test
    fun `sin conexion los tres tipos de fallo comparten el aviso`() {
        assertEquals(MensajeDeRed.SIN_CONEXION, MensajeDeRed.desde(UnknownHostException("dns")))
        assertEquals(MensajeDeRed.SIN_CONEXION, MensajeDeRed.desde(ConnectException("rechazada")))
        assertEquals(MensajeDeRed.SIN_CONEXION, MensajeDeRed.desde(SocketTimeoutException("tarde")))
    }

    @Test
    fun `un error http conserva el codigo y propone reintentar`() {
        assertEquals(
            "El servidor respondió HTTP 404. Vuelve a intentarlo.",
            MensajeDeRed.desde(ErrorHttp(404, "https://archive.org/x")),
        )
        assertEquals(
            "El servidor falló (HTTP 503). Vuelve a intentarlo.",
            MensajeDeRed.desde(ErrorHttp(503, "https://github.com/x")),
        )
        assertEquals(
            "El servidor está ocupado (HTTP 429). Vuelve a intentarlo.",
            MensajeDeRed.desde(ErrorHttp(429, "https://huggingface.co/x")),
        )
    }

    @Test
    fun `la descarga corrupta tiene su mensaje`() {
        assertEquals(
            "La descarga llegó corrupta; se descartó",
            MensajeDeRed.desde(ChecksumInvalidoException("voz.onnx")),
        )
    }

    @Test
    fun `el disco lleno dice lo necesario y lo libre`() {
        val mensaje = MensajeDeRed.desde(EspacioInsuficienteException(40L * 1024 * 1024, 0))

        assertTrue(mensaje.contains("No hay espacio suficiente en disco"))
        assertTrue(mensaje.contains("40 MB"))
    }

    @Test
    fun `un fallo desconocido conserva su mensaje`() {
        assertEquals("disco roto", MensajeDeRed.desde(IOException("disco roto")))

        val sinMensaje = MensajeDeRed.desde(RuntimeException())
        assertEquals("RuntimeException", sinMensaje)
    }
}
