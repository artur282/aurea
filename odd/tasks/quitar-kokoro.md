# Quitar Kokoro 82M

> **Objetivo:** eliminar Kokoro del catálogo, del motor y de todo el soporte.
> Motivo (Luis, 2026-12-06): pesa 132 MB y no hay diferencia suficiente.
> **Alcance:** catálogo, provisión automática, `TtsKind`, `KokoroSpanishVoices`,
> UI, tests y docs. No se migra nada: un libro convertido con Kokoro conserva su
> audio y no se puede reconvertir con esa voz.
> **Runner:** `./gradlew :tts:testDebugUnitTest :core:test :app:testDebugUnitTest`.

## Specs

- **S1.** `TtsKind` desaparece. `TtsConfig` queda Piper-only: `modelPath`,
  `tokensPath`, `espeakDataDir`, `speakerId` (siempre 0), `numThreads`,
  `lengthScale`, `noiseScale`, `noiseScaleW`. Se van `voicesPath`, `lang`,
  `lexicon` y `kind`.
- **S2.** `KokoroSpanishVoices` se borra. Ningún archivo lo importa.
- **S3.** `VoiceFiles` acepta solo el layout VITS/Piper. Un paquete con
  `voices.bin` (layout Kokoro) se rechaza aunque tenga modelo, tokens y
  espeak-ng-data: tratarlo como Piper haría fallar el motor con un error ajeno.
- **S4.** `VocesRemotas` publica solo los 7 paquetes Piper. La provisión
  automática instala el primero de la lista.
- **S5.** `VoiceCatalog` devuelve una fila por paquete Piper instalado; no hay
  filas por hablante ni familia Kokoro.
- **S6.** La métrica de conversión persiste el id de la voz resuelta, no un id
  derivado de `KokoroSpanishVoices`.
- **S7.** `FAMILIA_KOKORO` desaparece; `FAMILIA_PIPER` queda como única familia.
- **S8.** Textos de UI sin menciones a Kokoro, «paquete compartido», 126/132 MB
  ni «descargando Kokoro».
- **S9.** Docs actualizados: `AGENTS.md`, `ARQUITECTURA.md` §6,
  `INVESTIGACION.md` §3–§4 y `docs/plan-velocidad-conversion.md`.

## Tasks

- [x] T1 — `:tts` main (TtsConfig, TtsEngine, VoiceFiles, VoiceId, comentarios) · S1–S3
- [x] T2 — `:tts` tests (TtsConfigTest, VoiceFilesTest, VoiceIdTest) · S1–S3
- [x] T3 — `:app` catálogo y provisión (VocesRemotas, VoiceCatalog, VocesViewModel, VoiceImporter) · S4–S7
- [x] T4 — `:app` UI y worker (PantallaVoces, AvisoDeVoz, AureaApp, ChapterWorker, preview) · S6–S8
- [x] T5 — `:app` tests · S4–S7
- [x] T6 — Docs · S9

## Log

L1 (verbatim): «elimna Kokoro 82M int8 pesa much y no hay tanta diferencia»
L2: alcance confirmado por Luis: «Todo: catálogo, motor y soporte».
L3: la voz Piper por defecto de la provisión pasa a ser `es_ES-davefx-medium`
(la del baseline medido), no `carlfm-x_low`: no se pone como default una voz sin
RTF medido. Reordenar es una línea en `VocesRemotas.PIPER_ASSETS`.
