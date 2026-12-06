package com.artur282.aurea.player

import com.artur282.aurea.data.JobState
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * Indicador discreto del índice (S4): sólo los capítulos `DONE` llevan el
 * check de listo; cualquier otro estado queda como pendiente y conserva su
 * texto de estado y su navegación.
 */
class HojaCapitulosIndicadorTest {

    @Test
    fun `un capitulo listo muestra el check`() {
        assertEquals(IndicadorCapitulo.LISTO, indicadorDeCapitulo(capitulo(JobState.DONE)))
    }

    @Test
    fun `los estados pendientes no muestran check`() {
        listOf(JobState.PENDING, JobState.RUNNING, JobState.FAILED, JobState.EVICTED, null)
            .forEach { estado ->
                assertEquals(
                    "Estado $estado",
                    IndicadorCapitulo.PENDIENTE,
                    indicadorDeCapitulo(capitulo(estado)),
                )
            }
    }

    private fun capitulo(estado: JobState?) = ChapterItem(
        index = 0,
        title = "Capítulo",
        state = estado,
        progress = 0,
        durationMs = null,
    )
}
