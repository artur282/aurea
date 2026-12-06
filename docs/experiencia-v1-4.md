# Experiencia inmersiva v1.4

Rama experiencia-v1-4, issue #9. Cierra la ola de lectura, reproducción y
continuidad pedida el 2026-12-06.

## Entregado

- **Dedo Libre (read-along):** arrastrar el texto pausa el auto-scroll de forma
  indefinida y muestra «Volver al audio actual»; el botón reanuda y vuelve al
  párrafo activo. Sin reanudación automática a los 4 s.
- **Tap-to-seek:** tocar cualquier frase mueve Media3 al `startMs` exacto
  (comportamiento existente, cubierto con tests).
- **Ergonomía del lector:** hoja «Aa» con tamaño, interlineado, margen lateral
  (8–32 dp) y paletas Papel, OLED puro, Sepia y Alto contraste; todo persistido
  en DataStore y aplicado al área de lectura.
- **Estado de capítulo:** el índice del reproductor marca con check los
  capítulos listos y con un círculo tenue los pendientes.
- **Smart Rewind:** al reanudar tras más de 10 minutos se retrocede al inicio de
  la frase activa o 4 s; una pausa corta no rebobina. La reconexión de
  auriculares también dispara el rebobinado mientras el reproductor está en
  pantalla; la detección en segundo plano no se incluyó.
- **Modo Bolsillo:** candado en el reproductor con fondo negro puro, brillo de
  ventana al mínimo y dos controles gigantes (play/pausa y −15 s); salida
  deliberada con long-press.
- **Hero «Seguir escuchando»:** capítulo actual, tiempo restante ajustado a la
  velocidad (p. ej. «14 min a 1.25×») y play directo.
- **Filtros de continuidad:** En curso, Por empezar y Terminados, además de los
  existentes.
- **Háptica:** TextHandleMove al cambiar velocidad en pasos de 0,05× y al
  deslizar el progreso por umbrales.

## Ola 2 entregada

- **Preview de voz antes de convertir:** botón «Escuchar muestra» en el detalle;
  sintetiza 2–3 frases del primer capítulo con la voz del libro (o la
  predeterminada) y la velocidad de Ajustes, sin encolar ni escribir sidecar.
  Se detiene, se deshabilita sin voz/texto y libera motor y AudioTrack al salir.
- **Historial de saltos:** pila de 20 orígenes manuales (scrubber, ±10/30 s,
  bolsillo, capítulo, marcador); «Volver al salto anterior» y hoja con
  capítulo/tiempo/etiqueta. Los seeks de reanudación y smart rewind no entran.
- **Orden de sagas:** verificado que `serie`/`numeroSerie` ya persisten y que
  `BookSort.SERIES` ordena por `seriesIndex`; test que fija el `ORDER BY`. No
  hubo migración ni cambio de modelo.
- **Lectura fluida:** barra fija «Escuchar desde aquí» sobre el primer párrafo
  visible del lector, con audio disponible; reutiliza el salto por párrafo y no
  escribe progreso al hacer scroll. El listado reserva 96 dp para no tapar el
  último párrafo.

## Verificación

- `./gradlew test`: **848 tests** JVM verdes (core 238 · tts 37 · data 78 ·
  app 495; 1 skipped de corpus).
- `./gradlew :app:assembleDebug`: OK.
- Issue #10. Mergeada a `main` y publicada como `v1.4.0`.
- Limitaciones: el preview usa su propio AudioTrack y no pide audio focus (puede
  solaparse con el reproductor global); el motor tarda varios segundos en
  arrancar en emulador; la fila del reproductor pasa a 6 acciones (52 dp mínimo);
  validación física de Bluetooth pendiente; la paleta OLED cubre el área de
  lectura, no toda la pantalla del lector.

## Release

Publicada como [v1.4.0](https://github.com/artur282/aurea/releases/tag/v1.4.0)
el 2026-12-06. Merge `cc5a16c`; APK debug arm64-v8a (64.009.687 bytes,
sha256 `366e7366094ab2eb5d6bbf4c1cfbb2240af1a2e0d3597a7d95fea002bb710e6f`).
