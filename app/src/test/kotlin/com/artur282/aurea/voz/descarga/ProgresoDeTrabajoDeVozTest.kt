package com.artur282.aurea.voz.descarga

import androidx.work.Data
import com.artur282.aurea.voz.catalogo.OrigenDeVoz
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * El progreso de la descarga viaja por `setProgress` de WorkManager: estos
 * tests fijan que el ida y vuelta no pierde fases, bytes ni contadores, y que
 * un progreso corrupto no se reconstruye (la UI cae a «Comprobando»).
 */
class ProgresoDeTrabajoDeVozTest {

    private val descargando = ProgresoDeDescarga(
        vozId = VOZ_ID,
        fuente = OrigenDeVoz.GITHUB_TARBZ2,
        fase = FaseDeDescarga.DESCARGANDO,
        bytes = 4_096,
        totalBytes = 132_353_410,
        archivosHechos = 0,
        archivosTotales = 1,
    )

    @Test
    fun `el progreso va y vuelve sin perder campos`() {
        val datos = ProgresoDeTrabajoDeVoz.datosDe(descargando)

        assertEquals(descargando, ProgresoDeTrabajoDeVoz.desdeDatos(datos))
    }

    @Test
    fun `el total desconocido y la fase de extraccion sobreviven al viaje`() {
        val extrayendo = descargando.copy(
            fase = FaseDeDescarga.EXTRAYENDO,
            bytes = 0,
            totalBytes = -1,
            archivosHechos = 12,
            archivosTotales = 0,
        )

        assertEquals(
            extrayendo,
            ProgresoDeTrabajoDeVoz.desdeDatos(ProgresoDeTrabajoDeVoz.datosDe(extrayendo)),
        )
    }

    @Test
    fun `un Data vacio no se puede reconstruir`() {
        assertNull(ProgresoDeTrabajoDeVoz.desdeDatos(Data.EMPTY))
    }

    @Test
    fun `una fase desconocida no se puede reconstruir`() {
        val datos = Data.Builder()
            .putString(ProgresoDeTrabajoDeVoz.KEY_FASE, "PINTANDO")
            .putString(ProgresoDeTrabajoDeVoz.KEY_FUENTE, OrigenDeVoz.GITHUB_TARBZ2.name)
            .putString(ProgresoDeTrabajoDeVoz.KEY_VOZ_ID, VOZ_ID)
            .build()

        assertNull(ProgresoDeTrabajoDeVoz.desdeDatos(datos))
    }

    @Test
    fun `una fuente desconocida no se puede reconstruir`() {
        val datos = Data.Builder()
            .putString(ProgresoDeTrabajoDeVoz.KEY_FASE, FaseDeDescarga.DESCARGANDO.name)
            .putString(ProgresoDeTrabajoDeVoz.KEY_FUENTE, "DROPBOX")
            .putString(ProgresoDeTrabajoDeVoz.KEY_VOZ_ID, VOZ_ID)
            .build()

        assertNull(ProgresoDeTrabajoDeVoz.desdeDatos(datos))
    }

    @Test
    fun `un progreso sin voz no se puede reconstruir`() {
        val datos = Data.Builder()
            .putString(ProgresoDeTrabajoDeVoz.KEY_FASE, FaseDeDescarga.DESCARGANDO.name)
            .putString(ProgresoDeTrabajoDeVoz.KEY_FUENTE, OrigenDeVoz.GITHUB_TARBZ2.name)
            .build()

        assertNull(ProgresoDeTrabajoDeVoz.desdeDatos(datos))
    }

    private companion object {
        const val VOZ_ID = "kokoro-int8-multi-lang-v1_0:28"
    }
}
