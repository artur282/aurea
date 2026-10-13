package com.artur282.audilibros.gutendex

import com.artur282.audilibros.core.online.LibroGutendex
import java.text.NumberFormat

/**
 * Traducción de un [LibroGutendex] a los textos de la ficha: autores, temas y
 * descargas con el separador de miles local. Vive fuera de la pantalla para
 * poder probarse en JVM sin Compose.
 */
internal fun autoresDe(libro: LibroGutendex): String {
    val autores = libro.autores.take(2).joinToString(", ")
    return autores.ifBlank { "Autor sin declarar" }
}

/** Los dos primeros temas unidos, o `null` si el libro no declara ninguno. */
internal fun temasDe(libro: LibroGutendex): String? =
    libro.temas.take(2).joinToString(" · ").takeIf { it.isNotBlank() }

/** Contador de descargas con el separador de miles de la configuración local. */
internal fun formatearDescargas(descargas: Int): String =
    NumberFormat.getIntegerInstance().format(descargas.toLong())
