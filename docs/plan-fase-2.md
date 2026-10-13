# Plan de implementación — Fase 2 (la voz suena en el teléfono)

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** una pantalla mínima que sintetiza y reproduce un párrafo real con la voz `es_ES-davefx-medium`, sin huecos > 250 ms en 60 s y con RTF medido.

**Architecture:** `:tts` consume el AAR oficial de sherpa-onnx vía JitPack (repo ya verificado: `com.github.k2-fsa.sherpa-onnx:sherpa-onnx:v1.13.8`, AAR de 50.129.134 bytes idéntico al del release de GitHub, con `classes.jar` — API Kotlin `OfflineTts` — y `jniLibs` de 4 ABIs, incluida `x86_64`). El motor se enlaza **in-process** y reproduce con `AudioTrack` propio; `:core` aporta frases ya segmentadas y normalizadas. La UI de la fase vive en `:app`.

**Tech Stack:** sherpa-onnx v1.13.8 (AAR) · voz `vits-piper-es_ES-davefx-medium` (tar.bz2, 67.184.952 bytes) · `AudioTrack` · `AudioFormat` PCM 16 bit.

## Global Constraints

- `:core` sigue sin `android.*`. La voz vive en `:tts`, la UI en `:app`.
- Prohibido `ffmpeg-kit`; nada de red durante síntesis/reproducción (la voz se importa una vez).
- Cero `android.*` en `:core`; `await` no aplica: la síntesis va en hilo propio, nunca en el hilo de UI.
- Objetivo medible: **0 huecos > 250 ms en 60 s** (log de timestamps, no a oído); **RTF medido** y anotado en `INVESTIGACION.md`.
- Solo arm64-v8a en release; x86_64 además en debug (emulador). El APK crece ~31 MB por ABI.
- Ninguna fase se cierra sin criterio; aquí hay un paso humano: **Luis escucha** y dice si suena bien (PLAN.md §6).
- Documentos en el mismo commit que el código que los invalidan. Sin commits sin autorización.
- La muestra/modelo del prototipo Flutter no se usa: todo se descarga de las fuentes oficiales.

## Estructura de ficheros

```
gradle/libs.versions.toml                      (sherpa-onnx = v1.13.8)
settings.gradle.kts                            (JitPack, justificado)
tts/build.gradle.kts                           (dependencia + abiFilters + packaging)
tts/src/main/kotlin/com/artur282/audilibros/tts/
    TtsConfig.kt         (rutas de las 3 piezas + validación con mensaje claro)
    TtsEngine.kt         (OfflineTts: create/synthesize; errores explícitos)
    AudioPlayer.kt       (AudioTrack en streaming, buffer grande)
    SpeechPipeline.kt    (productor/consumidor: frases de :core, prefetch N+1, gap log)
app/src/main/kotlin/com/artur282/audilibros/
    voz/PantallaVoz.kt   (Compose: párrafo, botón, estado, log de huecos)
    voz/VoiceImporter.kt (copia un árbol elegido por SAF a filesDir/voices/<nombre>/)
app/src/androidTest/kotlin/com/artur282/audilibros/tts/  (smoke instrumentado)
```

---

### Tarea 1: `:tts` consume sherpa-onnx v1.13.8 y compila

**Files:** `gradle/libs.versions.toml`, `settings.gradle.kts`, `tts/build.gradle.kts`
**Test:** `tts/src/androidTest/.../SherpaSmokeTest.kt` (compila; sin modelo hace `Assume`)

- [x] Steps: añadir `sherpa-onnx = "v1.13.8"` y `sherpa-onnx = { module = "com.github.k2-fsa.sherpa-onnx:sherpa-onnx", version.ref = "sherpaOnnx" }`; JitPack en `dependencyResolutionManagement` (sustituir el comentario de "plan B"); `implementation(libs.sherpa.onnx)`; `ndk.abiFilters` por buildType (debug: arm64-v8a+x86_64; release: arm64-v8a); `packaging { jniLibs { useLegacyPackaging = false } }`. Compilar `./gradlew :tts:assembleDebug` y un archivo Kotlin que instancie `OfflineTtsConfig` (solo compilación).

### Tarea 2: `TtsEngine` (crear motor + sintetizar)

**Files:** `tts/.../TtsConfig.kt`, `TtsEngine.kt`; test instrumentado con la voz real.
- [x] `TtsConfig(modelPath, tokensPath, espeakDataDir)` valida que las 3 piezas existen y lanza `IllegalStateException` con ruta y pieza que falta (el fallo clásico: "Failed to create offline tts"). Al implementarlo, borrar `SherpaApi.kt` (código muerto de T1).
- [x] `TtsEngine` envuelve `OfflineTts(OfflineTtsConfig)`; `synthesize(text): GeneratedAudio` con `maxNumSentences = 1`, `numThreads = 2`, `provider = "cpu"`.
- [x] Test instrumentado: frases reales del corpus (`:core`) → `samples.isNotEmpty()`, `sampleRate > 0`; mide RTF (ms de pared / ms de audio) y lo imprime.

### Tarea 3: `AudioPlayer` (AudioTrack sin huecos)

- [x] `AudioTrack` en modo streaming, `getMinBufferSize` × 4, PCM 16 bit mono, escritura en bloques; `pause/stop/release` idempotentes.
- [x] Test instrumentado: tono sintetizado de 2 s se escribe completo; no hay excepción de underrun en el log.

### Tarea 4: `SpeechPipeline` (frases + prefetch + log de huecos)

- [x] Entrada: `List<Utterance>`; salida: audio continuo. Hilo productor sintetiza N+1 mientras el consumidor suena N.
- [x] Log por frase: `frase=N synth_ms=… play_start_ms=… play_end_ms=… gap_ms=…` (diferencia entre fin real y arranque siguiente).
- [x] Instrumentado: 20 frases seguidas, `max(gap) < 250 ms` en emulador (medida; el criterio final es en el S23).

### Tarea 5: Pantalla mínima en `:app` + importación de voz

- [x] `:app` debe aplicar `ndk.abiFilters` (debug: arm64-v8a + x86_64; release: arm64-v8a): los filtros de `:tts` NO filtran las `.so` transitivas del APK consumidor (medido: APK debug de 148.972.663 B con 4 ABIs). `:tts` aplica el filtro a su propia librería; el consumidor lo aplica a su APK.
- [x] `PantallaVoz`: párrafo público precargado (don Quijote) segmentado y normalizado con `:core` (la importación real de EPUB llega en la fase 4: aquí la meta es la voz), botón «Leer», estado (creando motor ~21 s en emulador, frase N/M, resumen de huecos) y botón «Importar voz» (SAF `OPEN_DOCUMENT_TREE` → copia recursiva del árbol a `filesDir/voices/<nombre>/`). La voz se resuelve buscando en `voices/` (primero `filesDir`, luego `getExternalMediaDirs()`) el primer subdirectorio con las 3 piezas (`*.onnx` + `tokens.txt` + `espeak-ng-data/`). Hilos: motor y síntesis fuera del hilo principal (`viewModelScope` + `Dispatchers.Default`).
- [x] Dependencias nuevas verificadas en Google Maven: `androidx.documentfile:documentfile 1.1.0`, `androidx.lifecycle:lifecycle-viewmodel-compose 2.11.0`. El APK debug debe bajar de 149 MB: `:app` aplica `ndk.abiFilters` (arm64-v8a + x86_64) y se comprueba el tamaño.
- [x] Provisionar la voz de desarrollo en el emulador (build `user`, sin `adb root`): `adb push` del árbol extraído a `/sdcard/Android/media/com.artur282.audilibros/voices/` (el media dir propio se lee sin EACCES, verificado en T2). En el S23: push a `Download/` + importación SAF desde la pantalla (un toque, offline).
- [x] `android.permission.INTERNET` NO se añade: la app no descarga nada.

### Tarea 6: Medición en el S23 (paso humano)

- [ ] 60 s de lectura continua con la pantalla apagada: `max(gap_ms) < 250`, volcado del log; RTF medido con la voz real.
- [ ] Luis escucha y confirma que la voz suena bien; se anota en `INVESTIGACION.md` (RTF + huecos + nombre de la voz).
- [ ] Si el motor no arranca: checklist de §6.3 de `ARQUITECTURA.md` (3 piezas) antes de tocar nada más.

### Tarea 7: Documentación

- [ ] `ARQUITECTURA.md` §2: coordenada JitPack verificada (sin binarios en el repo), cambio de la ruta tarball→jniLibs por AAR; §6: RTF real.
- [ ] `PLAN.md`: fase 2 con estado real (emulador medido, S23 pendiente o medido).
- [ ] `INVESTIGACION.md`: mediciones (RTF emulador vs S23, huecos), voz instalada.

## Autorrrevisión del plan

- Cobertura: motor (T2), reproductor (T3), pipeline sin huecos (T4), UI mínima (T5), criterio medible y paso humano (T6), docs (T7).
- Riesgo principal: crear el motor con la voz mal colocada → mensaje de error explícito (T2) y checklist (T6).
- Consistencia: `Utterance` y `TextNormalizer` vienen de la fase 1 sin cambios; el pipeline consume `List<Utterance>` normalizados.

---

## Cierre provisional (2026-09-12)

T1–T5 están hechas y verificadas; T6 (S23 + escucha) sigue abierta.

**Criterio de fase: ⏳ pendiente del S23.** No hay 60 s continuos medidos en el teléfono (no está conectado) y la escucha de Luis tampoco ha ocurrido.

**Números medidos (⚠️ solo emulador `medium_phone`, API 36, x86_64, 22050 Hz):**

- RTF de síntesis: **1,026** el primer arranque (calentamiento) y **0,179 / 0,145** en régimen — media sin calentamiento **0,162**.
- Pipeline con 20 frases reales: **`max_gap_ms = 0`, `underruns = 0`**, prefetch **19/19** (la síntesis va 5,6–12,1 s por delante); pared 77.424 ms vs audio 74.887 ms (RTF extremo a extremo 1,034; de síntesis **0,240** incluyendo calentamiento).
- Estrés (retraso artificial de síntesis): la métrica nueva detecta **`gap_ms = 1027–1136` con `underruns = 1`**; la fórmula antigua habría reportado ≤ 50 ms (mutación probada en `GapMeterTest`).
- `stop()` con el escritor bloqueado en `AudioTrack.write`: **5 ms**, sin hilos vivos.
- Pantalla real (`PantallaVoz`, párrafo del Quijote normalizado y segmentado con `:core`): `frases=6 max_gap_ms=0 underruns=0`; construcción del motor ~21 s.
- APK debug: 149.011.402 → **89.391.410 B** (solo arm64-v8a + x86_64); release arm64-v8a únicamente (no medido aún).
- Tests: `:tts:test` 21, `:app:testDebugUnitTest` 7, `:tts:connectedDebugAndroidTest` 8/0 *skipped*, `:app:connectedDebugAndroidTest` 2/0 *skipped*.

**Desviaciones respecto al plan:**

1. **Integración del motor:** AAR oficial por **JitPack** en vez de «tarball → `jniLibs`»; no se vendoriza ningún binario (el plan original de T1 pedía copiar las `.so` al repo).
2. **T5:** el párrafo del Quijote está fijo en la pantalla (segmentado/normalizado con `:core`) en vez de importar un EPUB real; la importación real llega con la biblioteca (fase 4).
3. **Mediciones:** todas de emulador; la tabla de T6 (S23) queda por rellenar, incluida la importación SAF de la voz en el móvil.
