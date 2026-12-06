package com.artur282.aurea.player

/**
 * Un salto manual del reproductor: el capítulo y la posición donde estaba el
 * audio antes de que el usuario se moviera, con una [etiqueta] que explica
 * qué lo movió (un seek, un cambio de capítulo o un marcador).
 */
data class Salto(
    val chapterIndex: Int,
    val positionMs: Long,
    val etiqueta: String,
)

/** Etiquetas visibles que acompañan a cada salto manual en el historial. */
object EtiquetasDeSalto {

    /** Seek manual, retroceso/avance de 10/30 s o rebobinado del modo bolsillo. */
    const val SALTO_MANUAL = "Salto manual"

    /** Cambio de capítulo desde el transporte o la hoja de capítulos. */
    const val CAMBIO_DE_CAPITULO = "Cambio de capítulo"

    /** Salto a un marcador del libro. */
    const val MARCADOR = "Marcador"
}

/**
 * Pila acotada de los últimos saltos manuales del reproductor, el más
 * reciente al final. [registrar] apila el origen de un salto; [anterior]
 * devuelve y quita el último —el destino de «Volver al salto anterior»— y
 * [saltos] publica una copia del más reciente al más viejo para la hoja del
 * historial.
 *
 * Sólo se guardan los saltos que pidió el usuario: los seeks automáticos de
 * la reanudación y del rebobinado inteligente llaman al reproductor
 * directamente y nunca pasan por aquí.
 */
class HistorialDeSaltos(private val tope: Int = TOPE_POR_DEFECTO) {

    init {
        require(tope > 0) { "El tope del historial debe ser positivo: $tope" }
    }

    private val pila = ArrayDeque<Salto>()

    /** Los saltos del más reciente al más viejo. */
    val saltos: List<Salto> get() = pila.reversed()

    /** El salto que devolvería [anterior], sin quitarlo; nulo si no hay. */
    val ultimo: Salto? get() = pila.lastOrNull()

    /** Verdadero cuando no queda ningún salto que recordar. */
    val vacio: Boolean get() = pila.isEmpty()

    /**
     * Apila [salto]. Cuando la pila supera el [tope], se descarta siempre el
     * salto más viejo.
     */
    fun registrar(salto: Salto) {
        pila.addLast(salto)
        while (pila.size > tope) pila.removeFirst()
    }

    /** Quita y devuelve el último salto, o nulo si el historial está vacío. */
    fun anterior(): Salto? = pila.removeLastOrNull()

    /** Olvida todos los saltos; el reproductor lo usa al cambiar de libro. */
    fun limpiar() {
        pila.clear()
    }

    companion object {

        /** Tope de saltos recordados: al superarlo se descarta el más viejo. */
        const val TOPE_POR_DEFECTO = 20
    }
}