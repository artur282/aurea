package com.artur282.audilibros.voz.catalogo

import java.text.Normalizer
import java.util.Locale

/**
 * Filtro de la lista de voces en línea: texto libre (nombre, idioma o id) y,
 * opcionalmente, género y país. Los campos se combinan con Y; un campo nulo o
 * vacío no filtra.
 *
 * Toda la lógica es pura y sin estado para que la UI y los tests JVM usen
 * exactamente las mismas reglas.
 */
data class FiltroDeVoces(
    val texto: String = "",
    val genero: GeneroDeVoz? = null,
    val pais: String? = null,
) {

    /** ¿Hay algún criterio puesto? La UI lo usa para el recuento. */
    val activo: Boolean
        get() = texto.isNotBlank() || genero != null || pais != null

    /** ¿Pasa [voz] el filtro? */
    fun coincide(voz: VozRemota): Boolean {
        if (genero != null && voz.genero != genero) return false
        if (pais != null && voz.pais != pais) return false
        val consulta = normalizar(texto)
        if (consulta.isEmpty()) return true
        return CAMPOS_BUSCABLES.any { campo -> normalizar(campo(voz)).contains(consulta) }
    }

    /** Las voces de [voces] que pasan el filtro, en el mismo orden. */
    fun aplicar(voces: List<VozRemota>): List<VozRemota> = voces.filter(::coincide)

    private companion object {

        /** Campos por los que busca el texto libre, en orden de relevancia. */
        val CAMPOS_BUSCABLES: List<(VozRemota) -> String> = listOf(
            { it.nombre },
            { it.idioma },
            { it.id },
        )

        /** Minúsculas sin acentos: «dániela», «DANIELA» y «daniela» coinciden. */
        fun normalizar(texto: String): String = Normalizer
            .normalize(texto, Normalizer.Form.NFD)
            .replace(MARCAS_DIACRITICAS, "")
            .lowercase(Locale.ROOT)
            .trim()

        val MARCAS_DIACRITICAS = Regex("\\p{Mn}+")
    }
}
