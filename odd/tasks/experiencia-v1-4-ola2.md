# Ola 2 — preview, historial y lectura fluida

Cierre de los diferidos de `docs/experiencia-v1-4.md`. Rama
`experiencia-v1-4`, issue #10.

## Specs

- **S1 (Preview de voz)**: antes de convertir, el detalle ofrece «Escuchar
  muestra»: sintetiza las primeras 2–3 frases del primer capítulo con la voz y
  velocidad vigentes, sin crear capítulos ni escribir sidecar. Se puede
  detener; sin voz o sin texto queda deshabilitado. La selección de frases es
  pura y testeable.
- **S2 (Historial de saltos)**: el reproductor recuerda los últimos saltos
  manuales (seek, cambio de capítulo, marcador) con etiqueta y tiempo; ofrece
  «Volver al salto anterior» y una hoja con el historial. No registra los seeks
  automáticos ni el rewind de smart rewind.
- **S3 (Orden de sagas)**: verificar que editar serie/número persiste y que la
  biblioteca ordena por serie y número; corregir y testear si la pantalla de
  colecciones no respeta ese orden.
- **S4 (Lectura fluida)**: en el lector, el párrafo visible arriba de la lista
  ofrece un acceso fijo «Escuchar desde aquí» que reanuda el audio en ese
  párrafo; no duplica el botón por párrafo ni cambia el progreso al hacer scroll.
- **S5**: tests JVM verdes, `:app:assembleDebug` OK, docs y issue.

## Tasks

- [x] T1 Preview de voz — S1 (delegado A)
- [x] T2 Historial de saltos — S2 (delegado B)
- [x] T3 Verificación de sagas + lectura fluida — S3/S4 (delegado C)
- [x] T4 Integración, tests y docs — S5 (inline)

## Log

- **L1** (2026-12-06) Pedido del usuario: «Contigo con la ola 2». Se retoman
  los diferidos de la ola 1.4.
- **L2** (2026-12-06) Entregado: preview TTS en el detalle, historial de 20
  saltos con hoja y undo, barra de escucha sobre el párrafo visible y
  verificación (test) del orden serie + `seriesIndex`. 848 tests JVM verdes
  (core 238 · tts 37 · data 78 · app 495; 1 skipped); `:app:assembleDebug` OK.
  Docs y README actualizados. Issue #10.

- **L3** (2026-12-06) Merge `cc5a16c` a `main`, tag y release `v1.4.0` con APK
  debug arm64-v8a (64.009.687 B, sha256 `366e7366094ab2eb5d6bbf4c1cfbb2240af1a2e0d3597a7d95fea002bb710e6f`).
  Issues #9 y #10 cerradas.
