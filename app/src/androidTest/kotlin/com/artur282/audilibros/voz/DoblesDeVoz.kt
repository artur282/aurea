package com.artur282.audilibros.voz

import com.artur282.audilibros.voz.catalogo.FuenteDeVoz
import com.artur282.audilibros.voz.catalogo.VozRemota
import com.artur282.audilibros.voz.descarga.DescargadorDeVoces
import com.artur282.audilibros.voz.descarga.FaseDeDescarga
import com.artur282.audilibros.voz.descarga.ProgresoDeDescarga
import java.io.File
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * [DescargadorDeVoces] de mentira para los tests instrumentados: publica dos
 * pasos de progreso, falla si se configuró [error] y, si no, delega en
 * [alInstalar] para que el test cree (o no) la voz en disco; el ViewModel hará
 * la reconciliación real.
 */
class DescargadorDeVocesFalso(
    private val error: Throwable? = null,
    private val alInstalar: (VozRemota) -> File? = { null },
) : DescargadorDeVoces {

    var llamadas: Int = 0
        private set

    var ultimaFuente: FuenteDeVoz? = null
        private set

    override suspend fun descargar(
        voz: VozRemota,
        fuente: FuenteDeVoz,
        onProgress: (ProgresoDeDescarga) -> Unit,
    ): File {
        llamadas++
        ultimaFuente = fuente
        onProgress(
            ProgresoDeDescarga(
                vozId = voz.id,
                fuente = fuente.origen,
                fase = FaseDeDescarga.DESCARGANDO,
                bytes = 10,
                totalBytes = 100,
                archivosHechos = 0,
                archivosTotales = 1,
            ),
        )
        error?.let { throw it }
        onProgress(
            ProgresoDeDescarga(
                vozId = voz.id,
                fuente = fuente.origen,
                fase = FaseDeDescarga.EXTRAYENDO,
                bytes = 100,
                totalBytes = -1,
                archivosHechos = 1,
                archivosTotales = 0,
            ),
        )
        return alInstalar(voz) ?: error("El test no preparó ninguna instalación")
    }
}

/** [ReproductorDeMuestra] de mentira: recuerda la URL como si sonara. */
class ReproductorDeMuestraFalso : ReproductorDeMuestra {

    private val _urlSonando = MutableStateFlow<String?>(null)
    override val urlSonando: StateFlow<String?> = _urlSonando.asStateFlow()

    var liberado: Boolean = false
        private set

    override fun reproducir(url: String) {
        _urlSonando.value = url
    }

    override fun detener() {
        _urlSonando.value = null
    }

    override fun liberar() {
        liberado = true
        _urlSonando.value = null
    }
}
