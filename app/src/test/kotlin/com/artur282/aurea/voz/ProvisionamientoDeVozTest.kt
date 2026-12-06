package com.artur282.aurea.voz

import androidx.work.Data
import androidx.work.WorkInfo
import androidx.work.workDataOf
import com.artur282.aurea.voz.catalogo.OrigenDeVoz
import com.artur282.aurea.voz.descarga.FaseDeDescarga
import com.artur282.aurea.voz.descarga.ProgresoDeDescarga
import com.artur282.aurea.voz.descarga.ProgresoDeTrabajoDeVoz
import com.artur282.aurea.voz.descarga.VozWorker
import java.util.UUID
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * Traducción estado de WorkManager → estado que observa la UI. Cubre el
 * arranque sin trabajo, el trabajo en curso con y sin progreso, el éxito sin
 * voz verificable, el fallo con y sin mensaje, la cancelación y el reintento
 * (trabajo activo conviviendo con el fallo anterior).
 */
class ProvisionamientoDeVozTest {

    private val progreso = ProgresoDeDescarga(
        vozId = VOZ_ID,
        fuente = OrigenDeVoz.GITHUB_TARBZ2,
        fase = FaseDeDescarga.DESCARGANDO,
        bytes = 2_048,
        totalBytes = 132_353_410,
        archivosHechos = 0,
        archivosTotales = 1,
    )

    @Test
    fun `sin voz ni trabajo el estado es comprobando`() {
        assertEquals(
            EstadoProvisionalVoz.Comprobando,
            EstadoDeTrabajoDeVoz.desde(instalada = false, infos = emptyList()),
        )
    }

    @Test
    fun `con la voz instalada el estado es instalada aunque no haya trabajo`() {
        assertEquals(
            EstadoProvisionalVoz.Instalada,
            EstadoDeTrabajoDeVoz.desde(instalada = true, infos = emptyList()),
        )
    }

    @Test
    fun `un trabajo en espera sin progreso muestra comprobando`() {
        assertEquals(
            EstadoProvisionalVoz.Comprobando,
            EstadoDeTrabajoDeVoz.desde(
                instalada = false,
                infos = listOf(info(WorkInfo.State.ENQUEUED)),
            ),
        )
    }

    @Test
    fun `un trabajo en curso con progreso muestra descargando`() {
        assertEquals(
            EstadoProvisionalVoz.Descargando(progreso),
            EstadoDeTrabajoDeVoz.desde(
                instalada = false,
                infos = listOf(
                    info(
                        WorkInfo.State.RUNNING,
                        progress = ProgresoDeTrabajoDeVoz.datosDe(progreso),
                    ),
                ),
            ),
        )
    }

    @Test
    fun `un progreso corrupto en un trabajo en curso cae a comprobando`() {
        assertEquals(
            EstadoProvisionalVoz.Comprobando,
            EstadoDeTrabajoDeVoz.desde(
                instalada = false,
                infos = listOf(info(WorkInfo.State.RUNNING, progress = Data.EMPTY)),
            ),
        )
    }

    @Test
    fun `un trabajo terminado con exito sin voz verificable es error`() {
        assertEquals(
            EstadoProvisionalVoz.Error("La voz se descargó pero no se pudo verificar."),
            EstadoDeTrabajoDeVoz.desde(
                instalada = false,
                infos = listOf(info(WorkInfo.State.SUCCEEDED)),
            ),
        )
    }

    @Test
    fun `un trabajo fallido conserva el mensaje del worker`() {
        assertEquals(
            EstadoProvisionalVoz.Error("El servidor respondió HTTP 503 en https://voz"),
            EstadoDeTrabajoDeVoz.desde(
                instalada = false,
                infos = listOf(
                    info(
                        WorkInfo.State.FAILED,
                        output = workDataOf(VozWorker.KEY_ERROR to "El servidor respondió HTTP 503 en https://voz"),
                    ),
                ),
            ),
        )
    }

    @Test
    fun `un trabajo fallido sin mensaje usa el error generico`() {
        assertEquals(
            EstadoProvisionalVoz.Error(VozWorker.MENSAJE_ERROR_GENERICO),
            EstadoDeTrabajoDeVoz.desde(
                instalada = false,
                infos = listOf(info(WorkInfo.State.FAILED)),
            ),
        )
    }

    @Test
    fun `un trabajo cancelado se informa como error`() {
        assertEquals(
            EstadoProvisionalVoz.Error("La descarga de la voz se canceló."),
            EstadoDeTrabajoDeVoz.desde(
                instalada = false,
                infos = listOf(info(WorkInfo.State.CANCELLED)),
            ),
        )
    }

    @Test
    fun `un reintento en curso gana al fallo anterior`() {
        val reintento = info(
            WorkInfo.State.ENQUEUED,
            progress = ProgresoDeTrabajoDeVoz.datosDe(progreso),
        )
        val falloAnterior = info(WorkInfo.State.FAILED)

        assertEquals(
            EstadoProvisionalVoz.Descargando(progreso),
            EstadoDeTrabajoDeVoz.desde(instalada = false, infos = listOf(falloAnterior, reintento)),
        )
    }

    @Test
    fun `la voz instalada gana al trabajo fallido`() {
        assertEquals(
            EstadoProvisionalVoz.Instalada,
            EstadoDeTrabajoDeVoz.desde(
                instalada = true,
                infos = listOf(info(WorkInfo.State.FAILED)),
            ),
        )
    }

    private fun info(
        state: WorkInfo.State,
        progress: Data = Data.EMPTY,
        output: Data = Data.EMPTY,
    ): WorkInfo = WorkInfo(UUID.randomUUID(), state, emptySet(), output, progress)

    private companion object {
        const val VOZ_ID = "kokoro-int8-multi-lang-v1_0:28"
    }
}
