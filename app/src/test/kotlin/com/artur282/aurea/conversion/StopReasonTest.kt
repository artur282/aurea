package com.artur282.aurea.conversion

import androidx.work.WorkInfo
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class StopReasonTest {

    @Test
    fun traduceLosMotivosConocidosANombresLegibles() {
        assertEquals("cancelado por la app", StopReason.describe(WorkInfo.STOP_REASON_CANCELLED_BY_APP))
        assertEquals(
            "timeout del servicio en primer plano",
            StopReason.describe(WorkInfo.STOP_REASON_FOREGROUND_SERVICE_TIMEOUT),
        )
        assertEquals("cuota de ejecución agotada", StopReason.describe(WorkInfo.STOP_REASON_QUOTA))
        assertEquals("no detenido", StopReason.describe(WorkInfo.STOP_REASON_NOT_STOPPED))
    }

    @Test
    fun unMotivoNuevoConservaElNumeroCrudo() {
        val desconocido = StopReason.describe(123_456)
        assertTrue("Debe conservar el código: $desconocido", desconocido.contains("123456"))
    }
}
