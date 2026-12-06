# Biblioteca completa

**Objetivo:** la biblioteca deja de repartir libros entre carrusel y rejilla, y
cada tarjeta muestra avance, acción de escucha y anclaje.
**Rama:** `feat/biblioteca-completa` (stack sobre `fix/biblioteca-carrusel-detalle`).
**Runner:** `./gradlew --offline :app:testDebugUnitTest` · `:data:test`.

## Specs

**S1 — La rejilla es la biblioteca.** `BibliotecaUiState.rejilla` devuelve
**todos** los libros de la consulta vigente. El carrusel «Continuar escuchando»
sigue siendo un atajo y puede repetir un libro. Ningún libro desaparece de la
rejilla por tener progreso.

**S2 — La tarjeta muestra el avance de escucha.** Barra fina bajo la portada y
porcentaje en la píldora de estado cuando el libro está en curso
(`estadoDe(row) == Continuar`). `Escuchado` conserva su píldora y su barra
llena.

**S3 — La tarjeta ofrece escuchar sin entrar al detalle.** Botón circular de
play sobre la portada cuando `doneChapters > 0` y el libro no se está
convirtiendo. Tocar la tarjeta sigue abriendo el detalle y la pulsación larga
sigue entrando en selección.

**S4 — Anclados primero.** `ORDER BY b.pinned DESC` precede a cualquier
criterio de orden, y el chip «Anclados» filtra `b.pinned = 1`.

**S5 — «Tus Documentos» con contador.** La cabecera de la rejilla muestra
cuántos libros está pintando.

## Tasks

| ID | Spec | Tarea | Estado |
| --- | --- | --- | --- |
| T1 | S1 | `rejilla` = todos los libros + test de estado | hecho |
| T2 | S2 | `progresoDeEscucha` puro, barra y porcentaje en la tarjeta | hecho |
| T3 | S3 | Botón de play en la tarjeta con `onReproducir` | hecho |
| T4 | S4 | `pinned DESC` en la consulta + chip `ANCLADOS` + tests | hecho |
| T5 | S5 | Contador en la cabecera de sección | hecho |
| T6 | — | Docs y suite completa | hecho |

## Log

L1 — «ok ahora necesit necesito que mejores la bibliteca de libros ya que como
esta ahora es muy basica sumado al bug que encontramos anteriormente»

L2 — Decisión de diseño: la rejilla es la biblioteca **completa** y el carrusel
es un atajo que puede repetir libros. Repartir la colección entre los dos era
lo que hacía desaparecer un libro de «Tus Documentos» en cuanto se abría.

L3 — Verificación: `:app:testDebugUnitTest` y `:data:test` verdes, incluidos
los tests nuevos de `progresoDeEscucha`, del reparto carrusel/rejilla y del
prefijo `b.pinned DESC`. Sin dispositivo conectado no se pudo revisar la
tarjeta compuesta; el APK queda para la aceptación en el S23.
