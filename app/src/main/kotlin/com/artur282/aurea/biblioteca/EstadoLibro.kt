package com.artur282.aurea.biblioteca

import com.artur282.aurea.data.BookStatus
import com.artur282.aurea.data.LibraryRow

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
 * Avance de escucha del libro en 0..1, o `null` si nunca se abrió.
 *
 * Se calcula sobre capítulos: el índice del capítulo del progreso más la
 * fracción consumida de ese capítulo, dividido por el total. No necesita la
 * duración de todos los capítulos, que no está cargada en la biblioteca. Con
 * libros de muchos capítulos cortos el resultado es una estimación, y por eso
 * la UI lo muestra redondeado a porcentaje.
 */
fun progresoDeEscucha(row: LibraryRow): Float? {
    val punto = row.progress ?: return null
    if (punto.completed) return 1f
    val capitulos = row.totalChapters.coerceAtLeast(1)
    val duracion = row.progressChapterDurationMs ?: 0L
    val dentro = if (duracion > 0L) {
        (punto.positionMs.toFloat() / duracion).coerceIn(0f, 1f)
    } else {
        0f
    }
    return ((punto.chapterIndex + dentro) / capitulos).coerceIn(0f, 1f)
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
