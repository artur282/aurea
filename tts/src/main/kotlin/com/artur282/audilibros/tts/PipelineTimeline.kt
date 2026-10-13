package com.artur282.audilibros.tts

/**
 * Contabilidad pura (sin `android.*`) del timeline audible de una lectura.
 *
 * El pipeline encola frames PCM de forma contigua, pero la síntesis puede
 * llegar tarde y dejar el `AudioTrack` seco: ese silencio real no está en los
 * frames y sólo se detecta con los underruns del reproductor. [addGap] lo
 * inserta en el timeline para que [addFrames] devuelva el arranque/fin **real**
 * de cada frase y su hueco ([Segment.gapMs]).
 *
 * La aritmética es entera: `frames * 1000 / sampleRate` trunca, que es lo
 * correcto para un log en milisegundos (nunca adelanta el fin de una frase).
 */
class PipelineTimeline(val sampleRate: Int) {

    init {
        require(sampleRate > 0) { "sampleRate debe ser positivo: $sampleRate" }
    }

    /** Frames acumulados de audio (sin contar silencios). */
    var frames: Long = 0L
        private set

    /** Posición real del timeline en ms, silencios incluidos. */
    var timelineMs: Long = 0L
        private set

    private var pendingGapMs: Long = 0L

    /**
     * Añade [frameCount] frames generados a [frameSampleRate] y devuelve su
     * hueco en el timeline real. Un cambio de frecuencia de muestreo es un
     * error de integración (el `AudioTrack` se creó para una sola): se rechaza.
     */
    fun addFrames(frameCount: Int, frameSampleRate: Int = sampleRate): Segment {
        require(frameCount >= 0) { "frameCount negativo: $frameCount" }
        require(frameSampleRate == sampleRate) {
            "sampleRate cambió: el timeline es de $sampleRate Hz y llegaron " +
                "$frameSampleRate Hz"
        }
        val gapMs = pendingGapMs
        pendingGapMs = 0L
        val startMs = timelineMs + gapMs
        val endMs = startMs + toMs(frameCount.toLong())
        timelineMs = endMs
        frames += frameCount
        return Segment(startMs = startMs, endMs = endMs, frames = frameCount, gapMs = gapMs)
    }

    /** Inserta [gapMs] de silencio real antes de la próxima frase. */
    fun addGap(gapMs: Long) {
        require(gapMs >= 0) { "gapMs negativo: $gapMs" }
        pendingGapMs += gapMs
    }

    /** Convierte [frames] a milisegundos truncando (nunca sobreestima). */
    fun toMs(frames: Long): Long = frames * 1000L / sampleRate

    /** Tramo de una frase en el timeline audible. */
    data class Segment(
        val startMs: Long,
        val endMs: Long,
        val frames: Int,
        val gapMs: Long,
    )
}
