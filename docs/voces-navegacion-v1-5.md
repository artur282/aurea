# Voces, conversión y navegación v1.5

Rama `voces-navegacion-v1-5`, epic #11. Cierra el pedido de mejorar la
gestión de voces, el gestor de conversión y la navegación, y corrige que las
tres voces Kokoro sonaran iguales al probarlas.

## Entregado

### #12 · Voces y preview local
- «Probar/Detener» por tarjeta resuelve la config de ESA voz con
  `VoiceResolver.findInstalled(roots, id)`, no la predeterminada: las tres
  Kokoro (`ef_dora` 28, `em_alex` 29, `em_santa` 53) suenan distinto.
- Preview local con `VoicePreview` y costura inyectable; estados
  `Inactivo/Preparando/Sonando/Error` y descarte de trabajos viejos.
- Paquete Kokoro compartido: una descarga sirve para las tres; uso real en
  disco, filtros, orden e importación. No se inventan muestras remotas.

### #13 · VITS/Piper
- `TtsConfig.kind` (KOKORO/VITS) y `TtsEngine` con
  `OfflineTtsVitsModelConfig`; `VoiceFiles` detecta `voices.bin` o
  `.onnx`+tokens+espeak; `VoiceId` acepta `paquete:sid` y `paquete[:0]`;
  resolver e importador aceptan ambos layouts.
- Siete voces Piper int8 ES/ES-MX del release `tts-models` de
  k2-fsa/sherpa-onnx, con SHA-256 y tamaño verificados.
- `VoiceCatalog` lista cada speaker Kokoro o la carpeta VITS una sola vez, con
  `family` (`Piper`/`Kokoro`).

### #14 · Gestor de conversión
- Resumen global con libro activo, listos/total, porcentaje y contadores.
- Tarjetas por libro con portada, título, autor, progreso y capítulo activo;
  acciones Pausar/Reanudar/Reintentar.
- Estado vacío con CTA a Biblioteca.

### #15 · Navegación
- Barra inferior de cuatro pestañas: Biblioteca · Conversión · Voces · Ajustes;
  sólo en rutas top-level.
- Menú ⋮ reducido a Colecciones, Estadísticas y Diagnóstico.
- Mini-player sin doble inset; pestañas Portada/Read-along segmentadas y
  accesibles.

## Verificación

- `./gradlew test :app:assembleDebug :app:compileDebugAndroidTestKotlin`:
  **924 tests** JVM verdes (core 238 · tts 48 · data 78 · app 559; 1 skipped de
  corpus), 0 fallos; build y androidTest de app compilan.
- Commits por feature: `85bff73` (#13), `aba0df0` (#12), `798fd09` (#14),
  `206599e` (#15).

## Límites

- La aceptación audible de las tres Kokoro y la prueba física del doble toque
  Bluetooth siguen pendientes en el S23; no se corrieron instrumentados.
- El preview local usa un `AudioTrack` propio y no pide audio focus; el motor
  tarda varios segundos en arrancar en emulador.
