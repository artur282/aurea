package com.artur282.aurea.ui

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Visibilidad de la barra inferior: sólo los cuatro destinos de nivel
 * superior la muestran. Detalle, reproductor, lector y las pantallas
 * secundarias (a las que se entra desde ⋮ o desde Ajustes) la ocultan para no
 * robarles alto ni competir con su propio «atrás».
 */
class BarraNavegacionTest {

    @Test
    fun `las cuatro pestanas de nivel superior muestran la barra`() {
        assertTrue(mostrarBarraNavegacion(Rutas.BIBLIOTECA))
        assertTrue(mostrarBarraNavegacion(Rutas.COLA))
        assertTrue(mostrarBarraNavegacion(Rutas.VOCES))
        assertTrue(mostrarBarraNavegacion(Rutas.AJUSTES))
    }

    @Test
    fun `sin entrada en el back stack no hay barra`() {
        assertFalse(mostrarBarraNavegacion(null))
    }

    @Test
    fun `detalle reproductor y lector ocultan la barra`() {
        assertFalse(mostrarBarraNavegacion(Rutas.DETALLE))
        assertFalse(mostrarBarraNavegacion(Rutas.REPRODUCTOR))
        assertFalse(mostrarBarraNavegacion(Rutas.LECTOR))
        // También con la ruta ya rellenada, por si el destino se consulta
        // desde otra fuente que no devuelve el patrón.
        assertFalse(mostrarBarraNavegacion("libro/libro-1"))
        assertFalse(mostrarBarraNavegacion("reproducir/libro-1?capitulo=2&posicion=65000"))
        assertFalse(mostrarBarraNavegacion("leer/libro-1?capitulo=1"))
    }

    @Test
    fun `las pantallas secundarias ocultan la barra`() {
        assertFalse(mostrarBarraNavegacion(Rutas.COLECCIONES))
        assertFalse(mostrarBarraNavegacion(Rutas.ESTADISTICAS))
        assertFalse(mostrarBarraNavegacion(Rutas.DIAGNOSTICO))
        assertFalse(mostrarBarraNavegacion(Rutas.DICCIONARIO))
        assertFalse(mostrarBarraNavegacion(Rutas.ALMACENAMIENTO))
        assertFalse(mostrarBarraNavegacion(Rutas.VOZ))
        assertFalse(mostrarBarraNavegacion(Rutas.CONVERSION))
    }

    @Test
    fun `las pestanas principales no muestran el atras aunque haya pila`() {
        assertFalse(mostrarBotonAtras(Rutas.BIBLIOTECA, true))
        assertFalse(mostrarBotonAtras(Rutas.COLA, true))
        assertFalse(mostrarBotonAtras(Rutas.VOCES, true))
        assertFalse(mostrarBotonAtras(Rutas.AJUSTES, true))
        assertTrue(mostrarBotonAtras(Rutas.DETALLE, true))
        assertTrue(mostrarBotonAtras(Rutas.REPRODUCTOR, true))
        assertFalse(mostrarBotonAtras(Rutas.DETALLE, false))
    }

    @Test
    fun `una ruta desconocida oculta la barra`() {
        assertFalse(mostrarBarraNavegacion(""))
        assertFalse(mostrarBarraNavegacion("otra"))
        // «ajustes/…» es una subpantalla: no debe colarse por prefijo.
        assertFalse(mostrarBarraNavegacion(Rutas.AJUSTES + "/extra"))
    }
}
