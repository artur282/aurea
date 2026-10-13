package com.artur282.audilibros.player

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.unit.dp

/**
 * Iconos Material que no viajan en `material-icons-core` (sólo trae el set
 * esencial): transporte, sueño, velocidad, cola y marcador. Se construyen con
 * el mismo `pathData` oficial para no añadir el artefacto `extended` entero por
 * cinco iconos.
 */
internal object IconosReproductor {

    val Pausa: ImageVector by lazy {
        icono("ReproductorPausa", "M6 19h4V5H6v14zm8-14v14h4V5h-4z")
    }

    val Anterior: ImageVector by lazy {
        icono("ReproductorAnterior", "M6 6h2v12H6zm3.5 6l8.5 6V6z")
    }

    val Siguiente: ImageVector by lazy {
        icono("ReproductorSiguiente", "M6 18l8.5-6L6 6v12zM16 6v12h2V6h-2z")
    }

    val Retroceder: ImageVector by lazy {
        icono("ReproductorRetroceder", REPLAY)
    }

    val Avanzar: ImageVector by lazy {
        icono("ReproductorAvanzar", "M4 18l8.5-6L4 6v12zm9-12v12l8.5-6L13 6z")
    }

    val Noche: ImageVector by lazy {
        icono(
            "ReproductorNoche",
            "M12 3c-4.97 0-9 4.03-9 9s4.03 9 9 9 9-4.03 9-9c0-.46-.04-.92-.1-1.36-.98 " +
                "1.37-2.58 2.26-4.4 2.26-2.98 0-5.4-2.42-5.4-5.4 0-1.81.89-3.42 " +
                "2.26-4.4-.44-.06-.9-.1-1.36-.1z",
        )
    }

    val Velocidad: ImageVector by lazy {
        icono(
            "ReproductorVelocidad",
            "M20.38 8.57l-1.23 1.85a8 8 0 0 1-.22 7.58L5.07 17.99A8 8 0 0 1 " +
                "15.58 6.85l1.85-1.23A10 10 0 0 0 3.35 19a2 2 0 0 0 1.72 1h13.85a2 2 0 0 " +
                "0 1.74-1 10 10 0 0 0-.27-10.44zm-9.79 6.84a2 2 0 0 0 2.83 0l5.66-8.49-8.49 " +
                "5.66a2 2 0 0 0 0 2.83z",
        )
    }

    val Cola: ImageVector by lazy {
        icono(
            "ReproductorCola",
            "M15 6H3v2h12V6zm0 4H3v2h12v-2zM3 16h8v-2H3v2zM17 6v8.18c-.31-.11-.65-.18-1-.18-" +
                "1.66 0-3 1.34-3 3s1.34 3 3 3 3-1.34 3-3V8h3V6h-5z",
        )
    }

    val Marcador: ImageVector by lazy {
        icono("ReproductorMarcador", "M17 3H7c-1.1 0-2 .9-2 2v16l7-3 7 3V5c0-1.1-.9-2-2-2z")
    }

    private fun icono(nombre: String, pathData: String): ImageVector = ImageVector.Builder(
        name = nombre,
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f,
    ).addPath(
        pathData = PathParser().parsePathString(pathData).toNodes(),
        fill = SolidColor(Color.Black),
    ).build()

    private const val REPLAY =
        "M12 5V1L7 6l5 5V7c3.31 0 6 2.69 6 6s-2.69 6-6 6-6-2.69-6-6H4c0 4.42 3.58 8 8 " +
            "8s8-3.58 8-8-3.58-8-8-8z"
}
