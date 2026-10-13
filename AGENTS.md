# AGENTS.md — audilibros

> Contexto para agentes. El detalle completo vive en `README.md`, `PLAN.md`, `ARQUITECTURA.md` e `inicio.md` (este último, §5, es la fuente más estricta de reglas).

## Qué es

App Android personal que convierte EPUB y PDF en audiolibros **100% offline, on-device**, con biblioteca y lectura sincronizada (read-along). Herramienta personal + pieza de portafolio: repo público planificado, sin Play Store en v1.

## Stack

- Kotlin 2.4.20 · AGP 9.4.0 (Kotlin integrado: NO aplicar `kotlin-android`) · Gradle 9.7.1 · KSP · Compose BOM 2026.09.00.
- minSdk 26 / targetSdk 36 / compileSdk 37 · JVM 17 · app id `com.artur282.audilibros`.
- sherpa-onnx v1.13.8 (AAR por JitPack) · Media3 · Room 2.8.5 · DataStore · WorkManager · Navigation Compose · Coil · pdfbox-android · jsoup.
- Sin DI framework. Tests JUnit4 + kotlin-test; instrumentados en dispositivo real (S23).
- `gradle/libs.versions.toml` es la única fuente de versiones; **verificar cada versión contra el repositorio real antes de agregarla**.

## Estructura — cuatro módulos y ninguno más hasta que duela

- `:app` — Compose UI, navegación, biblioteca, conversión (WorkManager + FGS), player Media3, read-along.
- `:core` — Kotlin/JVM puro: extracción EPUB/PDF, segmentación de frases, normalización TTS, índice read-along. **Nunca importa `android.*`.**
- `:tts` — motor sherpa-onnx, SpeechPipeline, encoder Ogg/Opus-AAC, `ChapterConverter`.
- `:data` — Room v2 (export de `schemas/`) + DataStore.
- Extra: `pantallas/` (28 mockups HTML/PNG — fuente de diseño, **no modificar**), `tools/` (scripts Python que regeneran íconos y marca — **ejecutables**), `docs/` (planes por fase + runbook S23), `.agents/skills/` (13 skills del proyecto).

## Comandos

- Entorno: `export JAVA_HOME="C:/Program Files/Android/Android Studio/jbr"`.
- Build: `./gradlew assembleDebug` · por módulo: `:app:assembleDebug`, `:app:installDebug`.
- Tests JVM: `./gradlew :core:test` (corpus opcional con `AUDILIBROS_EPUB_CORPUS`). Instrumentados: `connectedDebugAndroidTest` (requiere dispositivo).
- Dispositivo: `adb devices` · `adb shell am start -n com.artur282.audilibros/.MainActivity` · `adb logcat Audilibros:V *:S`.
- CLI android (en `%USERPROFILE%\AppData\AndroidCLI`): `android emulator start medium_phone`, `android run --apks app/build/outputs/apk/debug/app-debug.apk`, `android screen capture`, `android layout --pretty`.
- Detalles y knobs de tests: `docs/runbook-s23.md` e `inicio.md`.

## Reglas no negociables

1. `:core` no toca `android.*` · sin ffmpeg-kit · sin OCR en v1 · sin `MANAGE_EXTERNAL_STORAGE` · cero red durante conversión y playback (inicio.md §5).
2. **Solo Luis commitea.** Nunca commit/push sin pedido explícito; un commit por hito, mensaje en castellano (Conventional Commits).
3. Docs en español; código e identificadores en inglés (salvo paquetes de dominio ya en español en `:app`/`:core`).
4. Los docs se actualizan en el mismo commit que el código que invalidan.
5. Antes de tocar una tecnología, cargar su skill de `.agents/skills/` (Gradle, Compose, Kotlin, datos, WorkManager — mapa por fase en `inicio.md` §6).

## Estado (2026-10-13)

- Fases 0–7 implementadas y verdes en S23; el árbol de las fases 3–7 está **aún sin commitear** (último commit: documentación de fase 0/1).
- Remoto público: `https://github.com/artur282/audilibros` (rama `main`).
- Deuda **en alcance**: 2 tests JVM rojos (`descargas/`, `gutendex/`). LICENSE GPL-3.0 ya presente en el repo (lo exige `espeak-ng` vía Piper/sherpa-onnx).
- Pendientes v2 (OCR, M4B con capítulos, voces por personaje, Play Store): **ideas abiertas** — se pueden explorar, no implementar sin pedido explícito.
