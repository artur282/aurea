# Plan de implementación — Fase 3 (convertir y guardar)

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** un capítulo real convertido a fichero de audio + sidecar de frases, reanudable y cancelable; `07 - Legion.epub` completo, ≤ 20 MB/h y sidecar que cuadra ±1 s.

**Architecture:** `:tts` gana el codificador (`MediaCodec`+`MediaMuxer`, Opus/Ogg 32 kbps si API 29+, AAC/M4A si no) y un `ChapterConverter` que sintetiza frase a frase (los tiempos del sidecar salen gratis del motor). `:core` define el modelo y el escritor del sidecar (JVM puro, testeable). `:data` estrena Room con `ConversionJob` (un trabajo por capítulo). `:app` encola capítulos con `WorkManager` + servicio en primer plano `mediaProcessing`, con progreso real, cancelación y reanudación.

**Tech Stack:** MediaCodec + MediaMuxer (sin ffmpeg) · Room 2.8.5 (KSP) · WorkManager 2.11.2 · sidecar JSON propio (sin dependencias nuevas en `:core`).

## Global Constraints

- Prohibido `ffmpeg-kit`; el encoder es `MediaCodec` + `MediaMuxer` (o páginas Ogg a mano si el muxer falla: plan B AAC/M4A).
- Sin OCR, sin red, sin `MANAGE_EXTERNAL_STORAGE`; audio en almacenamiento propio de la app.
- `:core` no toca `android.*` (sidecar sí es puro).
- La conversión es una **cola de trabajos cortos y reanudables**, nunca un proceso de horas (límite 6 h/24 h de `mediaProcessing` + `onTimeout`).
- Un `ConversionJob` por capítulo en Room; fichero `.part` → renombrado atómico.
- Progreso honesto (frases hechas / totales), no barras animadas.
- ≤ 20 MB/h de audio; sidecar ±1 s respecto a la duración real.
- Documentos y commits: mismas reglas de siempre (sin commit sin autorización).
- Cualquier versión nueva de dependencia se verifica antes en Google Maven / Maven Central.

## Estructura de ficheros

```
core/.../model/ChapterSidecar.kt        (modelo + escritor JSON, JVM puro)
core/src/test/.../ChapterSidecarTest.kt
tts/.../audio/AudioEncoder.kt           (PCM → Ogg/Opus o M4A/AAC, .part)
tts/.../audio/EncoderFormat.kt          (detección API/Opus con fallback)
tts/.../ChapterConverter.kt             (utterances → audio + sidecar + progreso/cancel)
data/.../db/ConversionJobEntity.kt      (Room)
data/.../db/ConversionJobDao.kt
data/.../db/AudilibrosDatabase.kt
data/.../ConversionJobRepository.kt
data/.../db/ConversionJobDaoTest.kt     (instrumentado)
app/.../conversion/ChapterWorker.kt     (CoroutineWorker + FGS + notificación)
app/.../conversion/ConversionQueue.kt   (encolar/reanudar/cancelar)
app/.../conversion/PantallaConversion.kt (debug: elegir EPUB, progreso, cancelar)
```

---

### Tarea 1: Spike del encoder (riesgo nº 2 del proyecto)

**Files:** `tts/.../audio/EncoderFormat.kt`, `AudioEncoder.kt`; test instrumentado.
- [x] `EncoderFormat`: `SDK_INT >= 29` y `MediaCodecList` ofrece `audio/opus` → Ogg/Opus 32 kbps mono; si no, AAC-LC 48 kbps en M4A. Documentar el porqué. *(Cierre: bitrates finales tras revisión → Opus 24 kbps / AAC 40 kbps, con remuestreo explícito 22050→48000.)*
- [x] `AudioEncoder`: PCM float mono del motor → fichero (`.part`) con `MediaMuxer`; API de test para cerrar y obtener duración/bytes.
- [x] Test instrumentado: sintetizar 3–5 s con la voz real, codificar, y **decodificar con `MediaExtractor` + `MediaCodec`** para verificar que el fichero es válido; assert de duración ±100 ms y de ratio ≤ 20 MB/h. Si el muxer Ogg falla → probar AAC y anotar en el informe; el plan B es un resultado válido del spike, no un fracaso. *(Cierre: 3 min de voz real → Opus 15,97 MB/h, AAC 18,40 MB/h.)*
- [x] Verificar reproducción audible en el emulador (logcat) y anotar tamaño real.

### Tarea 2: Sidecar (modelo + escritor) en `:core`

- [x] `ChapterSidecar(chapter, durationMs, voice, utterances)` con los campos de `ARQUITECTURA.md` §9 (`i, para, startMs, endMs, text, charStart, charEnd`).
- [x] Escritor JSON a mano (escapado correcto de comillas/backslash/control) + test JVM que compara con el formato exacto del §9 (incluido redondeo y orden de campos).
- [x] Test de ida (writer → parse propio básico no necesario en fase 3; solo escritura y forma).

### Tarea 3: `ChapterConverter`

- [x] Entrada: capítulo con `List<Utterance>` (ya normalizadas), `TtsEngine`, rutas de salida. Salida: `ConversionResult(audioPath, sidecarPath, durationMs, sentences)`.
- [x] Sintetiza frase a frase acumulando `numSamples/sampleRate` para `startMs/endMs`; escribe .part; al terminar, renombrado atómico + sidecar. Progreso por callback (frases hechas / total) y `cancel()` que interrumpe sin dejar basura (borra .part). *(Cierre: cancelación por corrutina; el sidecar se publica con `.part` + `ATOMIC_MOVE` y una reconversión cancelada no toca una pareja existente.)*
- [x] Test instrumentado: 10 frases reales → fichero decodificable, sidecar con 10 entradas monótonas y `endMs` de la última ≈ duración ±1 s. *(Cierre: Δ = 3 ms.)*

### Tarea 4: Room (`:data`)

- [x] KSP + Room 2.8.5 (catalog): `ConversionJobEntity` (bookId, chapterIndex, state PENDING/RUNNING/DONE/FAILED, progress, error, attempts, audioPath, sidecarPath, updatedAt) + DAO (observar por libro, siguiente pendiente, marcar estados) + `AudilibrosDatabase` v1 + repositorio. *(Cierre: en fase 4 la base pasa a v2 con migración; las guardias de estado llegan en T5.)*
- [x] Test instrumentado del DAO (estados y transiciones; consultas por libro).

### Tarea 5: Cola de conversión (WorkManager + FGS)

- [x] `CoroutineWorker` único por capítulo (`book-<id>-ch-<n>`), `setForeground` con `FOREGROUND_SERVICE_TYPE_MEDIA_PROCESSING`, notificación con progreso real y acción de cancelar; `onTimeout` → capítulo a PENDING y sin corromper el `.part` (se reintenta entero: barato).
- [x] `ConversionQueue`: al arrancar, reencolar PENDING; saltar DONE; un capítulo a la vez (KEEP); cancelar todo lo del libro.
- [x] Manifiesto: permiso `FOREGROUND_SERVICE_MEDIA_PROCESSING` y tipo declarado en el servicio.
- [ ] Test: matar la app a mitad de un capítulo, reabrir → continúa donde quedó sin repetir capítulos hechos (emulador). *(⚠️ No ejecutado como test e2e: la reanudación está cubierta por `recoverInterruptedJobs` + `ConversionQueueTest`; la prueba de proceso muerto se integra en la aceptación de Legion, pendiente.)*

### Tarea 6: Pantalla mínima + aceptación

- [x] `PantallaConversion` (debug): elegir EPUB por SAF, ver capítulos y estados, botón convertir/cancelar, progreso real por capítulo. *(Cierre: la pantalla de fase 3 queda en Ajustes → Avanzado tras la fase 4.)*
- [ ] Aceptación: `07 - Legion.epub` completo (36 capítulos) con audio audible y continuo; interrupción a mitad y reanudación; peso ≤ 20 MB/h medido; sidecar ±1 s; audio escuchado por Luis. *(⚠️ Pendiente: no ejecutada en la ola final — requiere horas de conversión desde la app en el teléfono.)*

### Tarea 7: Documentación

- [x] `ARQUITECTURA.md` (§2: versiones usadas; §5: formato real elegido tras el spike; §7: estado de la cola), `PLAN.md` (fase 3 real), `INVESTIGACION.md` (spike del muxer: Ogg válido o fallback, tamaño medido), `GLOSARIO.md` si aparece término nuevo.

## Autorrrevisión del plan

- Cobertura: codificador (T1), sidecar (T2), conversión (T3), estado persistente (T4), cola/reanudación (T5), aceptación (T6), docs (T7).
- Riesgo principal localizado y primero: el muxer Ogg (T1) con plan B decidido.
- Sin dependencias nuevas en `:core`; Room/WorkManager ya estaban verificados en el catálogo.

## Cierre (2026-09-13)

✅ **Implementada y verificada en el S23** (SM-S911U, API 36): `:tts` **17/17** y `:data` **59/59**, 0 *skipped*. Medidas: Opus 24 kbps **15,97 MB/h** (AAC-LC 40 kbps **18,40 MB/h** de reserva), sidecar **Δ 3 ms**, tono 440 Hz ±0,68 %. JVM: `:core` 189 · `:tts` 32 · `:data` 48.

Desviaciones registradas: bitrates rebajados de 32/48 a 24/40 kbps tras la revisión; remuestreo lineal 22050→48000 (Opus no declara 22050); el progreso de `ChapterConverter` es un callback `suspend`; la cancelación es por corrutina (sin `cancel()`); la duración vive en el sidecar, no en Room (sin migración); la pausa por libro es en memoria (matar el proceso reanuda al abrir).

⚠️ **Pendiente:** aceptación de `07 - Legion.epub` completo (36 capítulos) desde la app: audio continuo, interrupción + reanudación, tiempo total y escucha de Luis. La prueba e2e de «matar la app a mitad de capítulo» se cubre en esa aceptación; la reanudación lógica ya tiene tests.
