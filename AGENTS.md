# AGENTS.md — Áurea

> Contexto para agentes. `README.md` y este archivo son la única documentación versionada. El plan, la arquitectura, el glosario, la investigación y `inicio.md` (§5 es la fuente más estricta de reglas) viven en disco, no en el repo: quien clone no los tiene.

## Qué es

App Android personal que convierte EPUB y PDF en audiolibros **100% offline, on-device**, con biblioteca y lectura sincronizada (read-along). Herramienta personal + pieza de portafolio: repo público planificado, sin Play Store en v1.

## Stack

- Kotlin 2.4.20 · AGP 9.4.0 (Kotlin integrado: NO aplicar `kotlin-android`) · Gradle 9.7.1 · KSP · Compose BOM 2026.09.00.
- minSdk 26 / targetSdk 36 / compileSdk 37 · JVM 17 · app id `com.artur282.aurea`.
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
- Tests JVM: `./gradlew :core:test` (corpus opcional con `AUREA_EPUB_CORPUS`). Instrumentados: `connectedDebugAndroidTest` (requiere dispositivo).
- Dispositivo: `adb devices` · `adb shell am start -n com.artur282.aurea/.MainActivity` · `adb logcat AureaApp:V *:S`.
- CLI android (Linux: `~/.local/bin/android`; Windows: `%USERPROFILE%\AppData\AndroidCLI`): `android emulator start --cold --headless lite_phone_37`, `android run --apks app/build/outputs/apk/debug/app-debug.apk`, `android screen capture`, `android layout --pretty`. Ver la sección «Banco de pruebas» abajo.
- Detalles y knobs de tests: `docs/runbook-s23.md` e `inicio.md`.

## Banco de pruebas: Android CLI + AVD liviano (2026-11-28)

**Roles separados a propósito.** La **CLI** es para **probar funcionalidades** (instalar, lanzar, pulsar, escribir, leer el árbol de UI). El **AVD liviano** es solo para **ver cómo va quedando el desarrollo de manera rápida** (capturas pantalla a pantalla); no se usa para medir audio/voz ni como aceptación final: eso sigue siendo del S23.

- **CLI instalada y verificada:** `curl -fsSL https://dl.google.com/android/cli/latest/linux_x86_64/install.sh | bash` → `~/.local/bin/android` (v1.1.16919734). `android init` instala el skill `android-cli`; `android skills add --all` trae los 42 skills oficiales de `https://github.com/android/skills`. Referencia: `https://developer.android.com/tools/agents/android-cli`.
- **APK para emulador:** el debug por defecto solo trae `arm64-v8a`; para el AVD hay que compilar `./gradlew :app:assembleDebug -Paurea.debugAbis=x86_64` (si no, la síntesis sherpa-onnx no carga). Para el S23 se usa el APK normal.
- **AVD liviano `lite_phone_37`:** imagen `system-images/android-37.0/google_apis/x86_64` (**Google APIs, sin Play Store**), `PlayStore.enabled=false`, `hw.gpu.mode=swiftshader`, `hw.ramSize=1536`, `showDeviceFrame=no`. El emulador eleva la RAM a **2560 MB** y gasta ~3,6 GB de RSS; con `google_apis_playstore` sube a 4096 MB + GPU `auto`, que en este host de 14 GB dio ANR de System UI.
  **`lite_phone_36` ya no arranca:** la imagen `system-images/android-36/google_apis/x86_64` **no está en el SDK** (solo quedó `android-37.0`), su `config.ini` apunta a un directorio inexistente y el emulador aborta con «Broken AVD system path». API 37 no coincide con el `targetSdk` 36, pero es la única imagen instalada y sirve igual para el repaso visual.
- **Arranque / parada (la CLI espera a que bootee):**
  ```bash
  android emulator list
  android emulator start --cold --headless lite_phone_37
  android emulator stop lite_phone_37
  ```
- **Flujo funcional con la CLI** (comandos usados de verdad en este repo):
  ```bash
  android install --apks=app/build/outputs/apk/debug/app-debug.apk   # install.normal: 60,97 MB
  android run --apks=app/build/outputs/apk/debug/app-debug.apk       # delta install: 1,02 MB (98,33 % menos)
  android input tap "txt=Continuar"
  android input tap "id=com.android.permissioncontroller:id/permission_allow_button"
  android input text "quijote" "clz=EditText"
  android input key back
  android layout --pretty                                            # árbol de UI / textos
  ```
  Los selectores son `clave=valor` sobre propiedades de accesibilidad (`txt`, `id`, `desc`, `clz`, `clickable`), no coordenadas. Para el diálogo del sistema hace falta su `resource-id`, no el texto de la app.
- **Flujo visual rápido con el AVD liviano:**
  ```bash
  android screen capture --output=/tmp/opencode/ui.png
  # opcional: --annotate para numerar elementos y android screen resolve para convertir #N en coordenadas
  ```
  Así se verificaron el onboarding (insets correctos), el estado vacío de la biblioteca, el menú ⋮ con 5 opciones y **sin Gutenberg**, y que el campo de búsqueda sigue visible en «Sin resultados».
- **Límites:** `android emulator create` solo elige perfil de hardware (por defecto `medium_phone`), no RAM ni imagen: para un AVD liviano hay que crear uno y ajustar su `config.ini`; esa configuración vive en `~/.android/avd/`, **fuera del repo** (no commitear). La CLI recopila métricas básicas de uso: añadir `--no-metrics` si se quiere desactivar. Para ver Compose sin ningún dispositivo existe `android preview list :app` / `android preview render :app --fqn=...`, que no sustituye al repaso visual en el AVD.

## Reglas no negociables

1. `:core` no toca `android.*` · sin ffmpeg-kit · sin OCR en v1 · sin `MANAGE_EXTERNAL_STORAGE` · cero red durante conversión y playback (inicio.md §5).
2. **Git:**
   - **Se trabaja sólo en `main`.** No se abren ramas por feature: cada cambio entra directo a `main`.
   - **Commits pequeños por feature.** Varios commits por feature, cada uno un paso coherente —un comportamiento con sus tests y docs, un fix, un ajuste de UI— para tener múltiples puntos de control en vez de un commit gigante al final.
   - Commits y pushes permitidos; cada commit y push debe basarse en una feature, sin mezclar cambios no relacionados.
   - Push permitido sin pedir autorización previa (no hace falta que el usuario lo indique en cada caso). En proyectos bajo `/home/arthur/Documentos/Desarrollo/trabajo` seguí pidiendo autorización antes de pushear.
   - **La issue se abre antes de empezar la feature** y se cierra cuando sus cambios ya están subidos a `main`; el commit la referencia. Este proyecto está en `/home/arthur/Documentos/Desarrollo/personal`, así que toda feature commiteada y pusheada va ligada a una issue: créala primero si no existe.
   - **El release se publica al cerrar las issues de una sesión.** Cuando la última issue de la sesión queda cerrada se corta la versión: bump de `versionCode`/`versionName`, tag `vX.Y.Z`, APK release firmado arm64-v8a y GitHub Release con notas. Una sesión no se considera terminada sin su release.
   - **Investigación y tracking local NUNCA se suben.** `odd/tasks/*.md` (documentos ODD), `.atl/`, `android-skills.zip` y cualquier borrador de investigación viven en disco y están en `.gitignore`. Si hace falta dejar constancia de una decisión para el repo, se escribe en `docs/` o en `INVESTIGACION.md`; el documento de trabajo no se commitea.
   - Mensaje en castellano (Conventional Commits).
3. Docs en español; código e identificadores en inglés (salvo paquetes de dominio ya en español en `:app`/`:core`).
4. Los docs se actualizan en el mismo commit que el código que invalidan.
5. Antes de tocar una tecnología, cargar su skill de `.agents/skills/` (Gradle, Compose, Kotlin, datos, WorkManager — mapa por fase en `inicio.md` §6).

## Estado (2026-12-12)

- Fases 0–7 implementadas y verificadas en S23; importación de bundles ZIP de Aurea Studio (audio por capítulo + sidecars) verificada en AVD. Suites JVM verdes: **947 tests** (`:core` 248 · `:tts` 47 · `:data` 80 · `:app` 572), 1 *skipped* de corpus.
- **Voz: VITS/Piper int8** (2026-12-06). El catálogo tiene **7 paquetes ES/ES-MX** monohablantes; la provisión automática instala `vits-piper-es_ES-davefx-medium-int8` (la voz con RTF medido). Kokoro 82M se retiró: 132 MB para 3 voces no compensaba.
- **Buscador de libros online retirado:** no hay Gutenberg/Gutendex ni descarga de EPUB remotos; la biblioteca solo ingiere archivos locales y la red queda para el catálogo manual de voces.
- Remoto público: `https://github.com/artur282/aurea` (rama `main`). LICENSE GPL-3.0 ya presente en el repo (lo exige `espeak-ng` dentro de sherpa-onnx).
- Aceptación manual pendiente en dispositivo: `07 - Legion.epub` completo, 30 min con la pantalla apagada y los flujos de carpeta/voces/lector.
- Pendientes v2 (OCR, M4B con capítulos, voces por personaje, Play Store): **ideas abiertas** — se pueden explorar, no implementar sin pedido explícito.
