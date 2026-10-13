package com.artur282.audilibros.biblioteca

import com.artur282.audilibros.data.BookStatus
import com.artur282.audilibros.data.LibraryRow

/**
 * Estado visual de una tarjeta de la rejilla (`docs/diseno-ui.md` §6). El
 * estado de conversión se deriva de [LibraryRow]: la única verdad sigue siendo
 * `conversion_jobs`, aquí sólo se elige el badge.
 */
sealed interface EstadoLibro {
    /** Sin ningún trabajo empezado. */
    data object SinConvertir : EstadoLibro

    /** Hay un capítulo convirtiéndose: [progreso] va de 0 a 100. */
    data class Convirtiendo(val progreso: Int) : EstadoLibro

    /** Todos los capítulos tienen audio. */
    data object Listo : EstadoLibro

    /** El libro se empezó a escuchar y no se terminó: «Continuar». */
    data object Continuar : EstadoLibro

    /** El libro se terminó de escuchar. */
    data object Escuchado : EstadoLibro

    /** PDF sin capa de texto: se avisa, no se convierte (Q8). */
    data object RequiereOcr : EstadoLibro

    /** Importado sin capítulos conocidos (p. ej. un EPUB a medio dar de alta). */
    data object SinCapitulos : EstadoLibro
}

/**
 * Badge que corresponde a [row]; el aviso de OCR y la conversión en curso
 * tienen prioridad porque describen algo que está pasando ahora. Después, el
 * progreso de escucha manda sobre el recuento de capítulos: un libro a medias
 * se ofrece para continuar y uno terminado se marca como escuchado.
 */
fun estadoDe(row: LibraryRow): EstadoLibro {
    val progreso = row.runningProgress
    val escucha = row.progress
    return when {
        row.book.status == BookStatus.NEEDS_OCR -> EstadoLibro.RequiereOcr
        progreso != null -> EstadoLibro.Convirtiendo(progreso)
        escucha?.completed == true -> EstadoLibro.Escuchado
        escucha != null -> EstadoLibro.Continuar
        row.totalChapters == 0 -> EstadoLibro.SinCapitulos
        row.doneChapters == row.totalChapters -> EstadoLibro.Listo
        else -> EstadoLibro.SinConvertir
    }
}
