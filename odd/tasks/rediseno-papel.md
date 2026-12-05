# Rediseño UI — dirección "Papel"

Objetivo: reemplazar el tema M3 ámbar oscuro por la dirección **Papel** elegida
del prototipo `docs/prototipos-rediseno/prototipo-b-papel.html`. Rama
`rediseno-papel`. Runner: Gradle (`:app:testDebugUnitTest`, `:core:test`,
`:tts:test`, `:data:test`) y `:app:assembleDebug`.

## Specs

- **S1** Sistema único "Papel": papel cálido, tinta, verde bosque y terracota;
  bordes de tinta de 1.5 dp y sombras duras de riso (offset, sin blur).
- **S2** Paleta clara (defecto del modo claro): paper `#EFE6D6`, card `#FBF6EA`,
  ink `#1B1712`, muted `#6F6352`, green `#26453A`, terra `#C0502E`,
  sand `#D8CEB6`, mustard `#E8C170`.
- **S3** Paleta oscura "Papel nocturno" coherente: fondo tinta cálida, texto
  pergamino, mismos acentos (verde/terracota/mostaza) ajustados para contraste.
- **S4** Tipografía: Bricolage Grotesque para display/headline/title, Literata
  para body y lectura (interlineado amplio), JetBrains Mono para labels,
  tiempos y sellos.
- **S5** Kit rediseñado: chips con borde (seleccionado = tinta), botón primario
  verde con sombra dura, botón tonal/contorno, badges tipo sello, barra de
  progreso fina, cabecera de sección mono, tarjeta con borde+sombra, hojas con
  borde y radio 24 arriba.
- **S6** Biblioteca: cabecera "áurea." con punto terracota, título grande,
  tarjeta "Seguir leyendo" con ondas, chips, rejilla de 2 columnas con sello de
  estado, mini-player verde con borde y sombra.
- **S7** Detalle: portada con borde, sellos, fila de datos, botón "Continuar"
  verde, sinopsis y capítulos con filetes.
- **S8** Reproductor: portada con cinta y sombra dura, controles con caja y
  sombra, barra tipo onda.
- **S9** Read-along: texto sobre "página" con subrayado tipo marcador.
- **S10** Resto de pantallas (voces, ajustes, estadísticas, colecciones,
  almacenamiento, conversión, onboarding, lector, hojas) adoptan tokens y kit
  sin romper semántica, test tags ni content descriptions.
- **S11** Suites JVM verdes y `:app:assembleDebug` OK.
- **S12** `docs/diseno-ui.md` actualizado en el mismo commit.

## Tasks

- [x] T1 Fuentes OFL + tema (Color, Type, Theme, Shapes, sombra) — S1-S4
- [x] T2 Kit de componentes — S5
- [x] T3 Biblioteca (barra, tarjeta, carrusel, pantalla) — S6
- [x] T4 Detalle del libro — S7
- [x] T5 Reproductor + read-along + hojas — S8-S9
- [x] T6 Pantallas secundarias (tokens + onboarding) — S10
- [x] T7 Tests completos y docs — S11-S12

## Log

- **L1** (2026-12-05) Pedido del usuario: «actualmente la aplicacion tiene un
  diseno muy generico / usando esta skill https://github.com/Leonxlnx/taste-skill
  cambia el diseno por uno mas creativo que sea acorde al tipo de aplicacion /
  (haz 3 prototipos de diseno y muestramelos para ver cual me gusta y puedas
  proceder con el desarrollo)».
- **L2** (2026-12-05) Se entregaron tres prototipos (Nocturno, Papel, Ondas) en
  `docs/prototipos-rediseno/`. El usuario eligió **B · Papel**.
- **L3** (2026-12-05) Implementado T1-T6: fuentes variables (Bricolage,
  Literata, JetBrains Mono) + licencias OFL, tema claro/oscuro Papel, kit con
  bordes y sombra dura, biblioteca de 2 columnas, detalle, reproductor,
  read-along, onboarding y barra superior. Verificado en AVD API 37
  (onboarding, biblioteca vacía y con libro, voces, detalle). `:app:testDebugUnitTest`
  verde. Capturas del reproductor y read-along reales en `docs/rediseno-papel/`.
- **L4** (2026-12-05) `./gradlew test` verde en los 4 módulos (se actualizó
  `ThemeModeTest` al nuevo defecto claro). `:app:assembleDebug` OK. Documentación
  de diseño actualizada y capturas en `docs/rediseno-papel/`.
- **L5** (2026-12-05) Revisión previa al merge. Se corrigió el mini-player: la
  conexión se leía una sola vez fuera del slot que `Scaffold` subcompone y
  quedaba en null; ahora se lee dentro de `bottomBar`. Se eliminó Roboto Flex
  sin uso (1,8 MB), imports muertos y restos del tema anterior en la doc;
  «SESIÓN NOCTURNA» pasó a «SESIÓN DE HOY». Verificado en claro y oscuro.
