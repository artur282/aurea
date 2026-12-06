# Ola 1.5 — voces, conversión y navegación

Rama `voces-navegacion-v1-5`, issue #11. Cierra cuatro frentes de UX:
catálogo de voces y preview real, gestor de conversión, navegación principal
y el bug de las tres voces Kokoro que suenan iguales.

## Specs

- **S1 (bug de voces)**: «Probar» en una voz instalada sintetiza una muestra
  corta con el `speakerId`/config de esa voz, no con la predeterminada. Cada
  una de las 3 Kokoro suena distinta; se puede detener y muestra errores.
- **S2 (catálogo)**: sumar 7 voces Piper/VITS españolas int8 del release
  `tts-models` de k2-fsa con SHA-256, tamaño y source; el motor soporta Kokoro
  y VITS, y el importador/`VoiceFiles` aceptan ambos layouts. La UI distingue
  familia (Kokoro/Piper) y permite probar cada voz instalada.
- **S3 (gestor de voces)**: explicar el paquete Kokoro compartido (una descarga
  de 126 MB sirve para las 3), mostrar uso real en disco, orden/filtros e
  importación; no inventar muestras remotas.
- **S4 (conversión)**: pantalla de conversión más intuitiva: resumen global,
  libro activo, progreso por libro, capítulos, y acciones pausar/reanudar/
  reintentar/vaciar completados. Accesible como pestaña propia.
- **S5 (navegación)**: barra inferior con Biblioteca · Conversión · Voces ·
  Ajustes; el menú ⋮ queda para Colecciones, Estadísticas, Diagnóstico y el
  resto. La barra se oculta en detalle/reproductor/lector; el mini-player y la
  barra no se pisan. Pestañas del reproductor (Portada/Read-along) más claras.
- **S6**: tests JVM verdes, `:app:assembleDebug` OK, docs e issue.

## Tasks

- [x] T1 Preview por voz + gestor de voces — S1/S3 — issue #12 (`aba0df0`)
- [x] T2 Motor VITS/Piper + catálogo — S2 — issue #13 (`85bff73`)
- [x] T3 Gestor de conversión — S4 — issue #14 (`798fd09`)
- [x] T4 Navegación inferior — S5 — issue #15 (`206599e`)
- [x] T5 Integración, tests y docs — S6 (inline)

## Log

- **L1** (2026-12-06) Pedido del usuario: mejorar gestión de voces y preview
  sin descarga, gestor de conversión, navegación entre pestañas y corregir que
  las 3 voces Kokoro suenen iguales.
- **L2** (2026-12-06) Corrección de proceso: los commits de feature se separan
  por frente y cada uno referencia su issue. #12 voces/preview, #13 VITS/Piper,
  #14 conversión, #15 navegación; #11 queda como epic de la ola.
- **L3** (2026-12-06) Entregado: preview local por speaker Kokoro, 7 voces
  Piper VITS, cola de conversión con tarjetas y navegación inferior de 4 tabs.
  923 tests JVM verdes (core 238 · tts 48 · data 78 · app 559; 1 skipped);
  `:app:assembleDebug` y `:app:compileDebugAndroidTestKotlin` OK. Commits
  `85bff73` (#13), `aba0df0` (#12), `798fd09` (#14), `206599e` (#15). Docs y
  README actualizados. Sin merge ni release.
