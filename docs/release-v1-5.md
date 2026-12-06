# Release v1.5.0 — Navegación, voces y auditoría UX

Publicada el 2026-12-06 desde `main` (merge `d398132`).

## Resumen

Suma a v1.4.0 las olas de voces/navegación y actualizaciones, más todas las
correcciones de la auditoría UX/UI. La app sigue siendo 100 % offline para
conversión y reproducción; la red se usa para el catálogo manual de voces y
para buscar actualizaciones.

## Navegación y shell

- Barra inferior de 4 pestañas (Biblioteca, Cola, Voces, Ajustes) con pila por
  pestaña y sin duplicar entradas.
- Menú ⋮ acotado a Colecciones, Estadísticas y Diagnóstico; oculto en el
  reproductor, el lector y Ajustes.
- La X de la búsqueda limpia la consulta; atrás cierra búsqueda y selección y
  el onboarding vuelve al paso anterior.
- El detalle muestra el título del libro; el mini player tiene un solo target
  para abrir el reproductor y un botón para cerrarlo.
- Botones de barra a 48dp y pantalla de carga mientras DataStore resuelve el
  primer arranque.

## Voces y actualizaciones

- 7 voces Piper y preview local por voz; paquete Kokoro compartido.
- Catálogo en línea virtualizado, con búsqueda, país y género; «Todos» limpia
  la búsqueda e «Importar voz» deja de ser la acción principal.
- La voz por defecto (~126 MB) ya no se descarga al arrancar: se pide desde el
  aviso de la Biblioteca, con aviso de Wi-Fi.
- Actualizaciones desde GitHub Releases: chequeo, descarga verificada e
  instalación con confirmación del sistema.

## Conversión y reproducción

- «Convertir todo» en el detalle, sin depender del modo selección.
- La pantalla avanzada de conversión acepta EPUB y PDF; botones sin desborde y
  error descartable.
- Cola global con pausar/reanudar todo, confirmación al vaciar completados y
  sin tarjeta técnica cuando no hay trabajo.
- Reproductor: acciones en dos filas de 3, explicación de «Marcadores»
  deshabilitado, riel con semantics de seek y targets de 48dp.
- Lector sin botones repetidos por párrafo ni dos «atrás»; read-along con
  auto-scroll toggle real, tipografía de Ajustes y navegación de capítulo.
- Hoja de cola presentada como «A continuación»; velocidad con «Listo» y
  «Cancelar».

## Biblioteca, colecciones y ajustes

- Detalle simplificado: muestra de voz dentro del selector, exportaciones
  diferenciadas, borrar al final con confirmación y aviso de voz descartable.
- Selección con pista de pulsación larga y «Seleccionar todo»; informe de
  importación con hasta 10 fallos.
- Colecciones y etiquetas navegables: abrir, renombrar, agregar y quitar libros.
- Almacenamiento pide confirmación antes de liberar o ajustar.
- Estadísticas con estado vacío; Diagnóstico con copy entendible.
- Ajustes con repetir introducción, permisos de la app y borrar todos los datos.

## Correcciones técnicas

- `MediaFormat.getInteger(key, default)` protegido por versión para minSdk 26
  (API 29+), con fallback en API 26–28.
- Tests y dobles actualizados a los nuevos contratos (`PlaybackController.stop`,
  `CollectionDao`).

## Verificación

- `./gradlew test`: **931 tests** JVM verdes (core 245 · tts 48 · data 78 ·
  app 560; 1 skipped de corpus), 0 fallos.
- `:app:assembleDebug`: OK.
- `:app:compileDebugAndroidTestKotlin`: OK.
- `:app:lintDebug`: OK (0 errores; quedan warnings).
- Tests instrumentados y smoke manual: pendientes de dispositivo físico.

## Limitaciones

- El APK es **debug** porque el repo no tiene firma release.
- La aceptación manual en el S23 sigue pendiente: onboarding, descarga de voz,
  conversión completa, mini player, colecciones y borrado total.
- Los warnings de lint restantes son previos y no bloquean.

## Release

Publicada como [v1.5.0](https://github.com/artur282/aurea/releases/tag/v1.5.0).
APK debug arm64-v8a: **64.173.635 bytes**, sha256
`cc4621a75f25daff7c22242d73e3b5df919cd4d642d0fe3024501b72340d9af0`.

Para instalar: `adb install -r aurea-v1.5.0-debug-arm64-v8a.apk`.
