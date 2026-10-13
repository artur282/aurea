package com.artur282.audilibros.voz

import kotlinx.coroutines.flow.StateFlow

/**
 * Reproductor de la muestra MP3 de una voz del catálogo remoto.
 *
 * [urlSonando] es la URL que suena ahora mismo (`null` si nada); la UI la usa
 * para alternar «Muestra»/«Detener». La implementación real es
 * [ExoPlayerMuestra]; los tests pasan dobles.
 */
interface ReproductorDeMuestra {

    val urlSonando: StateFlow<String?>

    /** Reproduce [url] en streaming, cortando lo que estuviera sonando. */
    fun reproducir(url: String)

    /** Corta la reproducción actual. */
    fun detener()

    /** Libera el reproductor; se llama al salir de la pantalla. */
    fun liberar()
}
