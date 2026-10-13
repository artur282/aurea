package com.artur282.audilibros.conversion

import android.content.pm.ServiceInfo
import android.os.Build
import java.io.IOException
import java.util.concurrent.ExecutionException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Contrato de [ForegroundStartPolicy]: un bloqueo del sistema se reconoce
 * aunque venga envuelto, se traduce a un motivo accionable y los errores
 * ajenos conservan su mensaje original.
 */
class ForegroundStartPolicyTest {

    @Test
    fun `un IllegalStateException directo se marca como bloqueo de primer plano`() {
        assertTrue(ForegroundStartPolicy.isBlocked(IllegalStateException("start not allowed")))
    }

    @Test
    fun `el bloqueo se detecta aunque el sistema lo envuelva`() {
        assertTrue(
            ForegroundStartPolicy.isBlocked(
                ExecutionException(IllegalStateException("start not allowed")),
            ),
        )
    }

    @Test
    fun `un error ajeno no se confunde con un bloqueo de primer plano`() {
        assertFalse(ForegroundStartPolicy.isBlocked(IOException("sin espacio")))
    }

    @Test
    fun `el mensaje de bloqueo pide reabrir la app y reintentar`() {
        val mensaje = ForegroundStartPolicy.failureMessage(
            IllegalStateException("background start not allowed"),
        )

        assertTrue(mensaje.contains("primer plano"))
        assertTrue(mensaje.contains("reintent"))
        assertTrue(mensaje.contains("background start not allowed"))
    }

    @Test
    fun `los errores ajenos conservan su mensaje`() {
        assertEquals("sin espacio", ForegroundStartPolicy.failureMessage(IOException("sin espacio")))
    }

    @Test
    fun `un error sin mensaje usa el nombre del tipo`() {
        assertEquals("IOException", ForegroundStartPolicy.failureMessage(IOException()))
    }

    @Test
    fun `desde Android 10 el primer plano se declara como mediaProcessing`() {
        assertEquals(
            ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROCESSING,
            ForegroundStartPolicy.mediaProcessingType(Build.VERSION_CODES.Q),
        )
        assertEquals(
            ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROCESSING,
            ForegroundStartPolicy.mediaProcessingType(Build.VERSION_CODES.BAKLAVA),
        )
    }

    @Test
    fun `antes de Android 10 el primer plano no declara tipo`() {
        assertEquals(
            ForegroundStartPolicy.NO_SERVICE_TYPE,
            ForegroundStartPolicy.mediaProcessingType(Build.VERSION_CODES.O),
        )
        assertEquals(
            ForegroundStartPolicy.NO_SERVICE_TYPE,
            ForegroundStartPolicy.mediaProcessingType(Build.VERSION_CODES.P),
        )
    }
}
