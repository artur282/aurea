# audilibros

App Android nativa (**Kotlin + Jetpack Compose**) que convierte **EPUB y PDF** en audiolibros **100% offline, en el propio dispositivo**, con biblioteca completa y **read-along por frase** (el texto se resalta exactamente mientras suena).

> Herramienta personal. No busca usuarios, no se publica en tiendas: busca leerme mis libros de principio a fin sin que yo abra la boca.

## Estado

**Fase 0 — entorno (casi cerrada).** Plan y arquitectura cerrados; SDK instalado (`platforms;android-37.0`, `build-tools;36.0.0`, `platform-tools` con `adb` 37.0.1); esqueleto Gradle de **4 módulos** (`:app`, `:core`, `:data`, `:tts`) escrito y **verificado compilando**: `:core:test` **11/11 en verde** y `:app:assembleDebug` → APK de **12 MB**. Falta el paso humano: conectar el S23 por USB con depuración activada.

## Documentación

| Documento | Contenido |
|---|---|
| [`PLAN.md`](PLAN.md) | Qué se construye, en qué orden, con qué criterios de aceptación medibles y todas las decisiones cerradas |
| [`ARQUITECTURA.md`](ARQUITECTURA.md) | Con qué y cómo: módulos, motor de voz, audio, conversión, datos, read-along y riesgos |
| [`INVESTIGACION.md`](INVESTIGACION.md) | Todo lo verificado contra fuentes reales: dependencias, motores TTS, licencias, catálogo de voces, plataforma Android y estado del arte |
| [`GLOSARIO.md`](GLOSARIO.md) | Cada término técnico explicado en castellano |

## Piezas principales

- **Motor de voz:** `sherpa-onnx` in-process con voces **Piper** en español (castellano y latino), más el TTS del sistema como reserva.
- **Audio:** Ogg/Opus 32 kbps mono (~14 MB/h) con reserva AAC en Android 8–9, **un fichero por capítulo** y un *sidecar* JSON con las marcas de tiempo de cada frase.
- **Biblioteca:** Room + DataStore; importación por SAF, metadatos, series, colecciones, filtros, marcadores y estadísticas.
- **Reproducción:** Media3 `ExoPlayer` + `MediaSessionService` (sigue sonando con la pantalla apagada).
- **Conversión:** `WorkManager` + servicio en primer plano `mediaProcessing`, capítulo a capítulo, **reanudable y cancelable**.

## Compilar

Requiere Android Studio y el SDK de Android: **`platforms;android-37.0`**, **`build-tools;36.0.0`**, **`platform-tools`**. El JDK viene incluido en Android Studio. `cmdline-tools` es opcional (sólo para `sdkmanager` desde consola). `compileSdk 37` / `targetSdk 36` / `minSdk 26`.

```bash
git clone <este repo>
# abrir la carpeta en Android Studio y ejecutar, o:
./gradlew assembleDebug
```

Desde consola hace falta `JAVA_HOME` apuntando al JDK que viene con el IDE:

```bash
export JAVA_HOME="C:/Program Files/Android/Android Studio/jbr"
```

Núcleo testeable sin teléfono ni emulador:

```bash
./gradlew :core:test
```

## Licencia

**GPL-3.0.** No es un capricho: el motor de voz (Piper vía sherpa-onnx) incorpora `espeak-ng`, que es GPL-3.0. Ver [`INVESTIGACION.md`](INVESTIGACION.md) §3.

## Créditos y referencias

- [sherpa-onnx](https://github.com/k2-fsa/sherpa-onnx) (Apache-2.0) — runtime de voz
- [Piper](https://github.com/rhasspy/piper) — modelos de voz VITS
- [Readium Kotlin Toolkit](https://github.com/readium/kotlin-toolkit) (BSD-3) — lectura de EPUB
- [Apache PDFBox Android](https://github.com/TomRoush/PdfBox-Android) — lectura de PDF
- [`techempower-org/candela`](https://github.com/techempower-org/candela) (GPL-3.0) — la única implementación seria de este problema; se estudia y se cita, no se copia
