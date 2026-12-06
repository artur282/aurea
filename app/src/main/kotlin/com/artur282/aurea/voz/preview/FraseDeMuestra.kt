package com.artur282.aurea.voz.preview

/**
 * Frase fija de la prueba local de una voz.
 *
 * Nombra la voz para que quien prueba compruebe de un vistazo que suena la que
 * eligió (las 3 Kokoro comparten paquete), y es corta para que el motor tarde
 * poco. No depende de un libro ni de un capítulo: la muestra sirve desde el
 * gestor de voces, donde no hay texto que leer.
 */
object FraseDeMuestra {

    /** [nombre] es el nombre visible de la voz; si viene vacío se dice «esta voz». */
    fun para(nombre: String): String {
        val visible = nombre.trim().ifEmpty { "esta voz" }
        return "Hola, soy $visible. Así suena mi voz en tus audiolibros."
    }
}
