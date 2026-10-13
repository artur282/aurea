# INICIO — audilibros

Punto de entrada para empezar a desarrollar. Si acabas de abrir el repo,
lee esto primero y después `PLAN.md` (el qué) y `ARQUITECTURA.md` (el cómo).

> App Android nativa (Kotlin + Jetpack Compose) que convierte **EPUB y PDF**
> en audiolibros **100 % offline, en el propio dispositivo**, con biblioteca
> completa y **read-along por frase**.

---

## 1. Estado actual (2026-09-13)

**Fases 0–7 implementadas y verdes en el S23; falta la aceptación manual y el commit.**

| Fase | Estado |
|---|---|
| 0 — Entorno | ✅ cerrada: 4 módulos Gradle y emulador `medium_phone` verificado (2026-09-11) |
| 1 — Núcleo | ✅ cerrada en automático: `:core` **217 tests** (1 *skipped* sin corpus), corpus **42/42** EPUB (cobertura global 0.999940) y **9/9** PDF (2006 pág., 334 cap., 4.510.292 car.). ⚠️ Revisión humana de la muestra de frases sigue pendiente (`core/build/reports/corpus/epub-sample-per-book.txt`) |
| 2 — Voz | ✅ **cerrada en el S23 (2026-09-12/13):** motor sherpa-onnx v1.13.8 in-process; pipeline de 20 frases `max_gap_ms=0`, `underruns=0`; RTF de síntesis 0,111–0,118; escucha de Luis OK |
| 3 — Conversión | ✅ implementada: Opus 24 kbps **15,97 MB/h** (AAC 40 kbps, 18,40 MB/h, de reserva), sidecar Δ 3 ms, `.part` atómico, WorkManager + FGS `mediaProcessing` reanudable con `onTimeout`. ⚠️ Aceptación Legion pendiente |
| 4 — Biblioteca | ✅ implementada: Room v2 + migración, importación SAF múltiple con portadas, biblioteca/orden/búsqueda en SQL, detalle/metadatos/etiquetas y voces |
| 5 — Reproductor + read-along | ✅ implementado: Media3 1.11.0 `MediaSessionService`, cola y restauración, 0,5×–3×, temporizador, resaltado con tap-to-seek y auto-scroll, marcadores, «Continuar escuchando» real y mini-player. ⚠️ 30 min con pantalla apagada pendiente |
| 6 — Pulido | ✅ implementado: estadísticas, diccionario (se aplica al reconvertir), saltar silencios + EQ/Bass con degradación, caché LRU 4 GB + anclar, cola multilibro. **M4B = v2** |
| 7 — Carpeta, Gutenberg, voces y lectura | ✅ implementada: importación por carpeta (SAF recursivo `.epub`/`.pdf`), **Gutenberg vía Gutendex** con descarga de dominio público (copia en `Download/Audilibros/`), **27 voces en línea** con búsqueda/filtros, checksum y muestra, **modo lectura** con salto al audio por párrafo, **captura de cierres** (interna y externa) y fix del FGS `mediaProcessing`. Red **solo manual** (0 llamadas en conversión/reproducción). ⚠️ Aceptación manual de los cuatro flujos pendiente; los cambios posteriores (Gutendex/voces/captura externa) no se han vuelto a probar en dispositivo |

**Verificación documentada (2026-09-13):** dispositivo S23 `:tts` **17/17** · `:data` **60/60** · `:app` **104/104** (ola de captura de cierres), 0 *skipped*; el fix FGS posterior se validó con la clase aislada (RED→GREEN) y manual. **JVM:** `:core` **217** (1 *skipped* de corpus) · `:tts` **35** · `:data` **72** · `:app` **374**, 0 fallos (698 acumulados; los XML son anteriores a las fuentes de Gutendex).

**Pendiente visible ⚠️:**

1. `07 - Legion.epub` completo (**36 capítulos**, horas de cómputo) convertido desde la app en el teléfono, con interrupción a mitad y reanudación.
2. **30 minutos de escucha con la pantalla apagada** y frase resaltada ±300 ms.
3. **Aceptación manual de la fase 7:** escanear una carpeta, buscar/descargar un libro de **Gutenberg (Gutendex)** y verlo en `Download/Audilibros/`, probar la búsqueda/filtros de voces y descargar una con checksum verde, y abrir un libro en modo lectura con salto por párrafo. **Re-ejecutar las suites de dispositivo y reconstruir el APK** tras Gutendex/voces/captura externa (hoy sin teléfono) ⚠️.
4. **Arreglar los 2 fallos JVM preexistentes de `descargas/`/`gutendex/`** que deja la corrida diaria del rediseño UI (2026-09-14, `:app`), ajenos al rediseño ⚠️.
5. **Revisión y commit del árbol de trabajo por Luis** (las fases 3–7 completas sin commitear; el último commit es documentación de la fase 1).

La fase 0 quedó cerrada con el emulador verificado; el S23 ya no está pendiente para la fase 2.

---

## 2. Entorno de pruebas: emulador + `android` CLI

El banco de pruebas diario es el **emulador**, gestionado con el `android` CLI
(instalado en `%USERPROFILE%\AppData\AndroidCLI`; en terminales nuevas ya está
en el PATH). El S23 se usa para oír y medir la voz real (fase 2) y para las
suites instrumentadas (fases 3–7).

```bash
export PATH="$PATH:$USERPROFILE/AppData/AndroidCLI"   # solo en esta sesión

android emulator list                    # AVDs disponibles: medium_phone
android emulator start medium_phone      # arranca y espera a que esté listo
android emulator stop medium_phone       # apagarlo

adb devices                              # debe listar emulator-5554 como "device"
```

Compilar, instalar y lanzar:

```bash
export JAVA_HOME="C:/Program Files/Android/Android Studio/jbr"

./gradlew :core:test          # lógica pura, 217 tests (1 skipped sin corpus), < 60 s, sin dispositivo
./gradlew :app:installDebug   # compila e instala en el emulador
adb shell am start -n com.artur282.audilibros/.MainActivity
```

Alternativa con el CLI (requiere el APK ya construido):

```bash
./gradlew :app:assembleDebug
android run --apks app/build/outputs/apk/debug/app-debug.apk
```

Verificación visual e inspección de UI (también para agentes):

```bash
android screen capture -o captura.png   # PNG de la pantalla actual
android layout --pretty                 # árbol de UI en JSON
```

**Criterio de cierre de fase 0:** la app abre y muestra la pantalla de prueba
de `MainActivity` con las frases del `SentenceSegmenter`. **Verificado en el
emulador el 2026-09-11.**

### Conectar el S23 (cuando toque la fase 2)

1. Ajustes → Acerca del teléfono → *Número de compilación* ×7 → Ajustes →
   Depuración USB.
2. Windows → *Depuración de dispositivos* → **Modo MTP**. Conectar por cable y
   aceptar la huella.
3. `adb devices` debe listar el S23 como `device` (no `unauthorized`).

Después ya se puede abrir la **fase 1** (núcleo puro en el PC, sin dispositivo).

---

## 3. Orden de desarrollo (resumen de `PLAN.md`)

| Fase | Entregable | Criterio de cierre |
|---|---|---|
| 0 | Entorno + app corriendo | La app abre en el emulador y `:core` responde (verificado 2026-09-11) |
| 1 | `:core` EPUB/PDF → `List<Utterance>` con tests | ≥ 99 % cobertura de texto, 0 frases vacías, `:core:test` verde en < 60 s — **verificado 2026-09-11**; solo queda la revisión humana de 1000 frases |
| 2 | Voz sonando en el teléfono | ✅ **cerrado en el S23 (2026-09-12)**: 20 frases con `max_gap_ms=0` y `underruns=0`; RTF 0,111–0,118 |
| 3 | Capítulo convertido a fichero + sidecar | Implementado y verde en S23 (`:tts` 17/17, 15,97 MB/h, sidecar Δ 3 ms); ⚠️ falta la aceptación de `07 - Legion.epub` completo desde la app |
| 4 | Biblioteca (Room + importación + ajustes) | Implementada y verde en S23 (`:data` 59/59, `:app` 69/69); ⚠️ falta la importación real de los 42 desde el teléfono |
| 5 | Reproductor + read-along | Implementado y verde en S23; ⚠️ faltan los 30 min con pantalla apagada y la comprobación ±300 ms |
| 6 | Pulido (silencios, EQ, estadísticas, diccionario) | Implementado y verde en S23; M4B con capítulos = v2 |
| 7 | Carpeta, Gutenberg, voces en línea y modo lectura | ✅ implementado y verde en S23 (importación por carpeta, descarga de dominio público a `Download/Audilibros/`, voces con búsqueda/checksum/muestra, lector con salto por párrafo); ⚠️ falta la aceptación manual de los cuatro flujos |

Regla: **ninguna fase se abre hasta que la anterior cumple su criterio.**

---

## 4. Estructura del repo

| Ruta | Qué es |
|---|---|
| `:app` | UI Compose, navegación y wiring. Delgado a propósito |
| `:core` | **Kotlin/JVM puro, sin `android.*`.** Extracción EPUB/PDF, segmentación, normalización. Aquí viven los tests rápidos |
| `:tts` | Motor sherpa-onnx (AAR nativo), caché de voces, encoder Opus/AAC, pipeline de audio |
| `:data` | Room + DataStore: esquema, DAOs, repositorios |
| `gradle/libs.versions.toml` | Única fuente de verdad de versiones |
| `docs/diseno-ui.md` | Spec de UI y checklist de correcciones para Figma |
| `pantallas/**` | Láminas generadas (PNG + HTML) y `DESIGN.md` de tokens |
| `.agents/skills/` | Skills de desarrollo instaladas a nivel de proyecto |

Stack: Kotlin **2.4.20**, AGP **9.4.0**, Gradle **9.7.1**, Compose BOM
**2026.09.00**, JVM target **17** (JBR 25), `minSdk 26` / `targetSdk 36` /
`compileSdk 37`, app id **`com.artur282.audilibros`** (no se cambia).

---

## 5. Reglas del proyecto (no negociables)

- **Banco de pruebas: el emulador** (`medium_phone`, API 36) gestionado con el
  `android` CLI. El S23 se reserva para las pruebas de audio/voz de la fase 2.
- **`:core` no toca Android.** Si algo necesita `android.*`, va en `:app`, `:data` o `:tts`.
- **Test primero en lo que se pueda medir.** El segmentador, los lectores y la
  normalización se prueban en el PC. Los tests no se borran.
- **Nada de versiones a ojo:** antes de añadir una dependencia, comprobar que
  existe en Google Maven o Maven Central y anotarlo en `ARQUITECTURA.md` §2.
- **Documentos en el mismo commit que el código que los invalida.**
- **Un commit por hito de fase, mensaje en castellano.** No se commitea sin
  autorización explícita del responsable.
- **Prohibido `ffmpeg-kit`** (retirado): se usan `MediaCodec` + `MediaMuxer` + `mp4parser`.
- **Sin OCR en v1** (Q8): un PDF sin capa de texto se avisa, no se convierte.
- **Sin `MANAGE_EXTERNAL_STORAGE`:** importación por SAF y audio en almacenamiento propio.
- **Cero red** durante conversión y reproducción; la red solo existe en las
  descargas manuales en primer plano (Gutenberg, voces y muestras). Los
  EPUB/PDF descargados van a `Download/Audilibros/` (restricción de MediaStore);
  el audio convertido se exporta a `Audiobooks/`.
- Al empezar sesión: leer `PLAN.md`. Al terminar: anotar qué quedó hecho y qué a medias.

---

## 6. Skills instaladas (`.agents/skills/`)

Se cargan al inicio de cada sesión. Las más relevantes por fase:

| Fase | Skills |
|---|---|
| 1 | `kotlin-api-design`, `kotlin-control-flow`, `testing-setup` |
| 2–3 | `kotlin-concurrency-and-flow`, `android-workmanager-notifications`, `gradle-run` |
| 4 | `android-data-layer`, `android-viewmodel` |
| 5 | `compose-state-and-effects`, `compose-performance` |

Herramientas de apoyo: `android-cli` (SDK, emulador, instalar/ejecutar la app, inspección de UI y docs oficiales).

---

## 7. Diseño de UI

- Decisiones cerradas: navegación **Biblioteca + mini-player sin pestañas**,
  **M3 oscuro con ámbar `#F5BE58`**, biblioteca híbrida (continuar + rejilla 3
  columnas), reproductor que se transforma en read-along.
- La checklist de correcciones por lámina está en `docs/diseno-ui.md` §5;
  los estados que hay que dibujar primero, en §6.

---

## 8. Comandos útiles

```bash
export JAVA_HOME="C:/Program Files/Android/Android Studio/jbr"
export PATH="$PATH:$USERPROFILE/AppData/AndroidCLI"

# Build y tests
./gradlew :core:test                 # tests de lógica pura (sin dispositivo)
./gradlew :app:assembleDebug         # APK en app/build/outputs/apk/debug/
./gradlew :app:installDebug          # instalar en el emulador/dispositivo conectado
./gradlew connectedDebugAndroidTest  # tests instrumentados (cuando existan)

# Emulador y verificación (android CLI)
android emulator list | start medium_phone | stop medium_phone
android run --apks app/build/outputs/apk/debug/app-debug.apk
android screen capture -o captura.png
android layout --pretty

# Dispositivo
adb devices
adb shell am start -n com.artur282.audilibros/.MainActivity
adb logcat Audilibros:V *:S          # logs de la app (ajustar tag)
```

**Corrida rápida (política del proyecto, `.agents/skills/testing-setup/SKILL.md`):** JVM de los cuatro módulos + **solo las clases instrumentadas afectadas** (`-Pandroid.testInstrumentationRunnerArguments.class=…`) conservando la instalación (`-Pandroid.injected.androidTest.leaveApksInstalledAfterRun=true`); el debug compila **solo arm64** por defecto (para el emulador, `-Paudilibros.debugAbis=x86_64,arm64-v8a`). La ola completa de las tres suites solo en hitos.

En Android Studio: abrir la carpeta del repo y ejecutar con el **emulador
`medium_phone`** (o el S23 cuando esté conectado) como destino. Los tests de
`:core` funcionan sin dispositivo.
