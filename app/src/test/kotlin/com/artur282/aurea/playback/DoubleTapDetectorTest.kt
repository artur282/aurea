package com.artur282.aurea.playback

import com.artur282.aurea.playback.DoubleTapDetector.Button.NEXT
import com.artur282.aurea.playback.DoubleTapDetector.Button.PREVIOUS
import com.artur282.aurea.playback.DoubleTapDetector.Tap
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * Contrato JVM del detector del doble toque: distingue el primer toque del
 * doble dentro de la ventana, despacha sin perder pulsaciones cuando la
 * ventana se pasa o cambia la tecla, y queda limpio tras un doble o un
 * [DoubleTapDetector.reset]. La ruta real desde el auricular hasta
 * `onMediaButtonEvent` queda pendiente de verificación física.
 */
class DoubleTapDetectorTest {

    @Test
    fun elPrimerToqueQuedaPendiente() {
        val detector = DoubleTapDetector()

        assertEquals(Tap.First(NEXT), detector.onTap(NEXT, 1_000L))
        assertEquals(NEXT, detector.pending())
    }

    @Test
    fun elSegundoToqueDentroDeLaVentanaEsDoble() {
        val detector = DoubleTapDetector()

        detector.onTap(NEXT, 1_000L)

        assertEquals(Tap.DoubleTap(NEXT), detector.onTap(NEXT, 1_300L))
        assertNull(detector.pending())
    }

    @Test
    fun elLimiteDeLaVentanaTodaviaEsDoble() {
        val detector = DoubleTapDetector()

        detector.onTap(PREVIOUS, 0L)

        assertEquals(
            Tap.DoubleTap(PREVIOUS),
            detector.onTap(PREVIOUS, DoubleTapDetector.WINDOW_MS),
        )
    }

    @Test
    fun fueraDeLaVentanaSeDespachaLaPendienteYLaNuevaQuedaEnEspera() {
        val detector = DoubleTapDetector()

        detector.onTap(NEXT, 0L)

        assertEquals(
            Tap.Flush(pending = NEXT, button = NEXT),
            detector.onTap(NEXT, DoubleTapDetector.WINDOW_MS + 1),
        )
        assertEquals(NEXT, detector.pending())
    }

    @Test
    fun unaTeclaDistintaDentroDeLaVentanaTambienDespachaLaPendiente() {
        val detector = DoubleTapDetector()

        detector.onTap(NEXT, 0L)

        assertEquals(
            Tap.Flush(pending = NEXT, button = PREVIOUS),
            detector.onTap(PREVIOUS, 120L),
        )
        assertEquals(PREVIOUS, detector.pending())
    }

    @Test
    fun despuesDeUnDobleElSiguienteToqueEmpiezaDeCero() {
        val detector = DoubleTapDetector()

        detector.onTap(NEXT, 0L)
        detector.onTap(NEXT, 100L)

        assertEquals(Tap.First(NEXT), detector.onTap(NEXT, 200L))
    }

    @Test
    fun resetOlvidaLaPulsacionPendiente() {
        val detector = DoubleTapDetector()

        detector.onTap(NEXT, 0L)
        detector.reset()

        assertNull(detector.pending())
        assertEquals(Tap.First(NEXT), detector.onTap(NEXT, 100L))
    }

    @Test
    fun unRelojQueRetrocedeNoSeConfundeConDoble() {
        val detector = DoubleTapDetector()

        detector.onTap(NEXT, 1_000L)

        assertEquals(
            Tap.Flush(pending = NEXT, button = NEXT),
            detector.onTap(NEXT, 999L),
        )
    }
}
