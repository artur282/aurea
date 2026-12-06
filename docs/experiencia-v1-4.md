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

## Diferido (ola 2)

- **Vista previa de voz antes de convertir:** requiere sintetizar las primeras
  frases del libro con el motor y la voz elegidos dentro del flujo de detalle;
  no se incluyó para no abrir un pipeline TTS nuevo en esta ola.
- **Historial de saltos:** necesita un modelo de historial en el reproductor y
  una UI de retorno; se posterga para no mezclarlo con el modo bolsillo.
- **Orden manual de sagas:** las colecciones y series existen, pero el orden
  numérico manual requiere una columna/orden persistido y su migración.
- **Transición audio → lectura silenciosa:** «Escuchar desde aquí» ya existe;
  la sincronización bidireccional automática de la página visible queda para la
  ola 2.

## Verificación

- `./gradlew test`: **821 tests** JVM verdes (core 238 · tts 37 · data 77 ·
  app 469; 1 skipped de corpus).
- `./gradlew :app:assembleDebug`: OK.
- Limitaciones: validación física de Bluetooth pendiente; la paleta OLED cubre
  el área de lectura, no toda la pantalla del lector.
