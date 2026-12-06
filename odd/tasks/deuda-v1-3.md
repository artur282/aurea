# Deuda v1.3 — WorkManager, Bluetooth y M4B

Cierre de la deuda documentada en `docs/mejoras-v1-3.md`. Rama
`mejoras-v1-3`, issue #8. Runner: Gradle.

## Specs

- **S1 (WorkManager de voz)**: la provisión automática de la voz por defecto
  debe ejecutarse en un `CoroutineWorker` con trabajo único, restricción de red
  y progreso; debe sobrevivir a la muerte del proceso y mantener el mismo
  estado observable (`Comprobando/Descargando/Instalada/Error`). La descarga
  sigue siendo la existente: SHA-256, reanudación y `filesDir/voices`.
- **S2 (Bluetooth)**: el doble toque de los botones multimedia del auricular
  (que llega como `KEYCODE_MEDIA_NEXT/PREVIOUS`) debe retroceder 15 s
  (anterior) o avanzar 30 s (siguiente) sin romper el salto de capítulo de un
  toque. Preferencia en Ajustes, activa por defecto, con detector puro testeable.
- **S3 (M4B)**: exportar un libro convertido a un único `.m4b` con audio AAC,
  capítulos embebidos y portada del EPUB. Sin ffmpeg-kit. Si el muxer de
  capítulos no es viable, documentar el bloqueo y no publicar un archivo falso.
- **S4**: tests JVM verdes, `:app:assembleDebug` OK, docs y issue.

## Tasks

- [x] T1 WorkManager de voz — S1 (delegado D)
- [x] T2 Bluetooth con preferencia — S2 (delegado E)
- [x] T3 Exportación M4B — S3 (delegado F)
- [x] T4 Integración, tests, merge a main y release — S4 (inline)

## Log

- **L1** (2026-12-06) Pedido del usuario: «Haz el desarrollo de la deuda y en lo
  que este listo haz el merge a Main y publica el release». La deuda es la de
  `docs/mejoras-v1-3.md`: WorkManager, M4B y Bluetooth.
- **L2** (2026-12-06) WorkManager: `VozWorker` con trabajo único
  `descarga-voz-automatica`, KEEP, red obligatoria y progreso throttleado;
  `ProvisionamientoDeVoz` observa el trabajo. Validado en instalación limpia
  del AVD: arranque 21:35:50, `SUCCESS` 21:38:11, voz de 184 MB instalada.
- **L3** (2026-12-06) M4B: `M4bExporter` (Opus→PCM→AAC-LC 40 kbps, MediaMuxer)
  y `Mp4BoxEditor`/`ChplBox`/`IlstBox` para capítulos `chpl`, título/autor y
  `covr`. Validado con `La Odisea.m4b`: AAC LC 48 kHz mono, 3 capítulos con
  tiempos y títulos; `ffprobe`/`mediainfo` OK. Portada pendiente de un libro
  con `coverPath`; los EPUB de prueba no tenían.
- **L4** (2026-12-06) Bluetooth: preferencia `dobleToqueBluetooth` (default
  true), `DoubleTapDetector` 350 ms y callback de `MediaSession`; tests JVM.
  Falta la validación física con auricular.
- **L5** (2026-12-06) Integración: 779 tests JVM verdes, `:app:assembleDebug`
  OK. Se conservó la implementación `VozWorker` y se eliminó la duplicada
  `VoiceProvision*`; `AureaApp` quedó con una sola factoría. Merge `5439ec8`
  y release `v1.3.0` publicados.
- **L6** (2026-12-06) Release `v1.3.0`:
  https://github.com/artur282/aurea/releases/tag/v1.3.0 — APK debug arm64-v8a
  (63.911.383 bytes, sha256 `0c71b52d…4fa555`).
