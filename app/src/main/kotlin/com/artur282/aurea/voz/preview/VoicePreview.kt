package com.artur282.aurea.voz.preview

import com.artur282.aurea.data.BookEntity
import com.artur282.aurea.tts.TtsConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.runInterruptible

/** Estado observable de la muestra de voz. */
sealed interface EstadoDeMuestra {

    /** No hay muestra en curso. */
    data object Inactivo : EstadoDeMuestra

    /** Cargando el motor o esperando el primer audio. */
    data object Preparando : EstadoDeMuestra

    /** La muestra se está reproduciendo. */
    data object Sonando : EstadoDeMuestra

    /** Algo falló; [mensaje] es lo que verá el usuario. */
    data class Error(val mensaje: String) : EstadoDeMuestra
}

/**
 * Muestra de voz: sintetiza unas pocas frases y las reproduce en orden, sin
 * crear capítulos ni sidecars.
 *
 * Sirve a los dos puntos de la app que prueban una voz: el detalle del libro
 * (frases del primer capítulo, con [iniciar] sobre un [BookEntity]) y el gestor
 * de voces (una frase fija con el nombre de la voz, con la sobrecarga por
 * [clave]). En ambos casos la config la resuelve el llamador: aquí no se elige
 * la voz por defecto.
 *
 * Todo el trabajo (apertura del motor, síntesis y reproducción) corre en
 * [scope], que por defecto usa [Dispatchers.IO]. [iniciar] vuelve de inmediato
 * y la UI observa [estado] y [clave]. [detener] cancela la muestra en curso y
 * [close] libera el scope; la pantalla debe llamar a [close] al salir.
 *
 * **Velocidad:** la conversión sintetiza a 1× y el reproductor global aplica la
 * velocidad al reproducir. Aquí no hay Media3: la velocidad vigente se aplica
 * al motor con `lengthScale` (menor escala = voz más rápida), de modo que la
 * muestra suena al mismo ritmo que tendrá el audiolibro.
 *
 * **Recursos:** el motor, el [com.artur282.aurea.tts.AudioPlayer] y el
 * [com.artur282.aurea.tts.SpeechPipeline] viven dentro de una
 * [SesionDeMuestra] que se libera en el `finally` tanto al terminar como al
 * detener. La síntesis nativa no es interrumpible; [detener] corta el audio ya
 * encolado y espera (en segundo plano) a que el motor pueda cerrarse sin tocar
 * memoria liberada.
 */
class VoicePreview(
    private val scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.IO),
    private val fabrica: FabricaDeSesionDeMuestra = FabricaDeSesionDeMuestra { config, textos ->
        SesionSpeechPipeline(config, textos)
    },
) : AutoCloseable {

    private val _estado = MutableStateFlow<EstadoDeMuestra>(EstadoDeMuestra.Inactivo)

    /** Estado actual de la muestra; la UI lo colecciona y pinta play/stop. */
    val estado: StateFlow<EstadoDeMuestra> = _estado.asStateFlow()

    private val _clave = MutableStateFlow<String?>(null)

    /**
     * Clave de la muestra vigente mientras prepara o suena; `null` si no hay
     * nada. El detalle usa el id del libro y el gestor de voces el id de la
     * voz, así la UI sabe qué tarjeta alternar a «Detener» y cuál volver a
     * «Probar».
     */
    val clave: StateFlow<String?> = _clave.asStateFlow()

    private var trabajo: Job? = null
    private var cerrado = false

    /** Token de la muestra vigente: un trabajo viejo no pisa el estado nuevo. */
    @Volatile
    private var token: Any? = null

    /**
     * Sintetiza y reproduce [textos] con [configVoz] y [velocidad], asociados a
     * [book].
     *
     * Es la muestra del detalle: una segunda llamada para el mismo libro
     * mientras prepara o suena no duplica el trabajo.
     *
     * @param textos frases ya seleccionadas y normalizadas (ver
     *   [SeleccionDeMuestra]); las vacías se ignoran.
     */
    fun iniciar(
        book: BookEntity,
        configVoz: TtsConfig,
        velocidad: Float,
        textos: List<String>,
    ) {
        iniciar(clave = book.id, configVoz = configVoz, velocidad = velocidad, textos = textos)
    }

    /**
     * Sintetiza y reproduce [textos] con [configVoz] y [velocidad], asociados a
     * [clave] (el id de la voz en el gestor).
     *
     * Repetir la misma [clave] mientras prepara o suena no reinicia el audio;
     * una clave distinta corta la anterior. [clave] queda disponible en
     * [VoicePreview.clave] sólo mientras la muestra está activa.
     *
     * @param textos frases listas para sintetizar (ver [FraseDeMuestra] y
     *   [SeleccionDeMuestra]); las vacías se ignoran.
     */
    fun iniciar(
        clave: String,
        configVoz: TtsConfig,
        velocidad: Float,
        textos: List<String>,
    ) {
        if (cerrado) return
        val frases = textos.filter { it.isNotBlank() }
        if (frases.isEmpty()) {
            detener()
            _estado.value = EstadoDeMuestra.Error("No hay texto para la muestra")
            return
        }
        val estadoActual = _estado.value
        val sigueActiva = estadoActual is EstadoDeMuestra.Preparando ||
            estadoActual is EstadoDeMuestra.Sonando
        if (_clave.value == clave && sigueActiva) return
        detener()
        _clave.value = clave
        val miToken = Any()
        token = miToken
        _estado.value = EstadoDeMuestra.Preparando
        trabajo = scope.launch {
            var sesion: SesionDeMuestra? = null

            fun publicar(nuevo: EstadoDeMuestra) {
                if (token !== miToken) return
                if (nuevo is EstadoDeMuestra.Inactivo || nuevo is EstadoDeMuestra.Error) {
                    _clave.value = null
                }
                _estado.value = nuevo
            }
            try {
                currentCoroutineContext().ensureActive()
                val nueva = fabrica.abrir(configVoz.paraVelocidad(velocidad), frases)
                sesion = nueva
                currentCoroutineContext().ensureActive()
                nueva.reproducir()
                currentCoroutineContext().ensureActive()
                publicar(EstadoDeMuestra.Sonando)
                val termino = runInterruptible { nueva.esperarFin(TIEMPO_MAXIMO_MS) }
                when {
                    termino -> publicar(EstadoDeMuestra.Inactivo)
                    currentCoroutineContext().isActive -> publicar(
                        EstadoDeMuestra.Error(
                            "No se pudo reproducir la muestra: " +
                                (nueva.motivoDeFallo ?: "tiempo agotado"),
                        ),
                    )
                }
            } catch (cancelada: CancellationException) {
                throw cancelada
            } catch (error: Exception) {
                if (currentCoroutineContext().isActive) {
                    publicar(
                        EstadoDeMuestra.Error(
                            "No se pudo escuchar la muestra: " + mensajeBreve(error),
                        ),
                    )
                }
            } finally {
                sesion?.close()
            }
        }
    }

    /** Corta la muestra en curso y vuelve a [EstadoDeMuestra.Inactivo]. */
    fun detener() {
        token = null
        trabajo?.cancel()
        trabajo = null
        _clave.value = null
        _estado.value = EstadoDeMuestra.Inactivo
    }

    /** Detiene la muestra y libera el scope; no se puede volver a iniciar. */
    override fun close() {
        cerrado = true
        detener()
        scope.cancel()
    }

    /**
     * Aplica la velocidad de escucha al motor: Kokoro usa `lengthScale` como
     * duración por fonema, así que la escala es inversa a la velocidad.
     */
    private fun TtsConfig.paraVelocidad(velocidad: Float): TtsConfig {
        val ritmo = velocidad.takeIf { it.isFinite() && it > 0f } ?: 1f
        val escala = lengthScale.takeIf { it > 0f } ?: 1f
        return copy(lengthScale = escala / ritmo)
    }

    private companion object {
        /** Margen amplio: el motor tarda en cargar y la síntesis es lenta. */
        const val TIEMPO_MAXIMO_MS = 180_000L
    }
}
