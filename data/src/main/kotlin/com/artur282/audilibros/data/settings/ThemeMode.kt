package com.artur282.audilibros.data.settings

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
        /** Tema con el que arranca la app la primera vez. */
        val POR_DEFECTO = OSCURO

        /** Modo guardado, o [POR_DEFECTO] si falta o no se reconoce. */
        fun fromStored(value: String?): ThemeMode =
            entries.firstOrNull { it.name == value } ?: POR_DEFECTO
    }
}
