package com.artur282.aurea.data.settings

/**
 * Preferencia de tema (docs/diseno-ui.md §1): M3 oscuro por defecto, con claro
 * y «seguir al sistema» como alternativas. Se guarda por [name] en DataStore.
 */
enum class ThemeMode {
    OSCURO,
    CLARO,
    SISTEMA,
    ;

    companion object {
        /** Tema con el que arranca la app la primera vez: Papel (claro). */
        val POR_DEFECTO = CLARO

        /** Modo guardado, o [POR_DEFECTO] si falta o no se reconoce. */
        fun fromStored(value: String?): ThemeMode =
            entries.firstOrNull { it.name == value } ?: POR_DEFECTO
    }
}
