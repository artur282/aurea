package com.artur282.aurea.playback

import com.artur282.aurea.playback.DoubleTapDetector.Button.NEXT
import com.artur282.aurea.playback.DoubleTapDetector.Button.PREVIOUS
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * Contrato JVM del salto de tiempo del doble toque: 30 s adelante con la tecla
 * siguiente, 15 s atrás con la anterior y nunca una posición negativa. El
 * recorte contra la duración real del capítulo lo hace el reproductor.
 */
class DoubleTapSeekTest {

    @Test
    fun laTeclaSiguienteAvanzaTreintaSegundos() {
        assertEquals(90_000L, DoubleTapSeek.targetFrom(60_000L, NEXT))
        assertEquals(30_000L, DoubleTapSeek.targetFrom(0L, NEXT))
    }

    @Test
    fun laTeclaAnteriorRetrocedeQuinceSegundos() {
        assertEquals(45_000L, DoubleTapSeek.targetFrom(60_000L, PREVIOUS))
        assertEquals(1L, DoubleTapSeek.targetFrom(15_001L, PREVIOUS))
    }

    @Test
    fun elRetrocesoNuncaBajaDeCero() {
        assertEquals(0L, DoubleTapSeek.targetFrom(5_000L, PREVIOUS))
        assertEquals(0L, DoubleTapSeek.targetFrom(15_000L, PREVIOUS))
        assertEquals(0L, DoubleTapSeek.targetFrom(0L, PREVIOUS))
    }
}
