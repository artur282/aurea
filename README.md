# Áurea

App Android nativa (**Kotlin + Jetpack Compose**) que convierte **EPUB y PDF** en audiolibros **100% offline, en el propio dispositivo**, con biblioteca completa y **read-along por frase** (el texto se resalta exactamente mientras suena).

> Herramienta personal. No busca usuarios, no se publica en tiendas: busca leerme mis libros de principio a fin sin que yo abra la boca.

## Características

- **Importación** de EPUB y PDF vía SAF: ficheros sueltos o **carpeta entera**. También acepta el **ZIP de Aurea Studio** ya convertido (audio por capítulo, marcas y sidecars) y lo deja listo para escuchar sin reconvertir.
- **Estructura PDF**: cabeceras, pies y folios descartados por coordenadas Y (bandas del 8 %), palabras cortadas unidas y párrafos separados por hueco vertical.
- **Conversión** a Ogg/Opus 24 kbps mono 48 kHz (**15,97 MB/h** medidos), un fichero por capítulo y un *sidecar* JSON con las marcas de tiempo de cada frase. Reanudable y cancelable (`WorkManager` + servicio en primer plano `mediaProcessing`).
- **Motor de voz** `sherpa-onnx` in-process con modelos **VITS/Piper int8** en español: un paquete por voz, monohablante.
- **7 voces en línea** en español (5 es-ES, 2 es-MX): cada una es un paquete descargable con checksum sha256, búsqueda y filtros.
- **Diccionario de pronunciación** editable (regex → reemplazo) con **importación/exportación JSON**; se aplica antes del TTS para nombres propios y siglas.
- **Biblioteca** (Room + DataStore): metadatos, series, colecciones, filtros por estado y anclaje, portadas, marcadores y estadísticas. La rejilla muestra toda la colección —incluidos los libros empezados— con su avance por tarjeta y escucha directa, y el carrusel «Continuar escuchando» es un atajo.
- **Reproducción** Media3 `ExoPlayer` + `MediaSessionService`: sigue sonando con la pantalla apagada; cola multilibro.
- **Controles de escucha**: sueño por minutos, fin de capítulo o **fin de frase**, saltar silencios, velocidad 0,5×–3× sin distorsión y **exportación Markdown de citas** de marcadores.
- **Voz en segundo plano**: la voz por defecto se descarga sola con `WorkManager` (trabajo único, red obligatoria, progreso) y sobrevive a la muerte del proceso; la conversión queda bloqueada hasta que esté lista.
- **Auriculares**: doble toque configurable: un toque cambia de capítulo, dos retroceden 15 s o avanzan 30 s (`MediaSession`).
- **Exportación M4B**: un único archivo AAC con capítulos `chpl` y portada `covr` cuando el EPUB la trae, guardable con SAF.
- **Lectura**: `PantallaLector` con el texto original cacheado por capítulo, resaltado del párrafo que suena y «Escuchar desde aquí» al tocar un párrafo; en el reproductor, read-along por frase.
- **Reproductor**: pestaña Read-along que entra con los controles de abajo plegados y una píldora «Mostrar/Ocultar controles» para devolverlos.
- **Sin buscador de libros online**: la biblioteca se alimenta solo de archivos locales (EPUB/PDF) elegidos por el usuario. La red se usa únicamente para el catálogo manual de voces; conversión y reproducción siguen 100 % offline.
- **Diagnóstico**: captura global de cierres en `filesDir/crashes` y `getExternalFilesDir("crashes")` (extraíble por `adb` incluso en un APK release).
- **Rendimiento**: cada conversión registra RTF, duración de audio, tiempo de pared y pico de memoria en `filesDir/metrics/conversion.jsonl`; pantalla **Diagnóstico** con agregados y exportación Markdown.

## Estado

**v1.5.5** (rama `main`): fases **0–7**, importación de bundles de Aurea Studio, mejoras de ingeniería/UX, olas de voces/navegación, actualizaciones desde GitHub Releases y la auditoría UX completa. Suites JVM: **947 tests** (`:core` 248 · `:tts` 47 · `:data` 80 · `:app` 572; 1 *skipped* de corpus), 0 fallos. Conversión y reproducción siguen 100 % offline.

Incluye navegación inferior de 4 pestañas, 7 voces Piper con preview local,
gestor de cola con tarjetas por libro, actualizaciones firmadas por el sistema,
colecciones navegables, «Convertir todo», consentimiento explícito para la
descarga de la voz y las correcciones de accesibilidad y jerarquía de la
auditoría UX.

Verificado en AVD API 37: PDF por geometría, RTF/memoria, sueño al fin de
frase, citas Markdown, import/export del diccionario, WorkManager de la voz
(instalación limpia: descarga y extracción `SUCCESS`), doble toque Bluetooth
(detector puro) y exportación M4B real (AAC LC + capítulos `chpl` +
título/autor; portada `covr` cuando el EPUB la trae).

Pendiente de aceptación manual en S23: `07 - Legion.epub` completo, 30 min con
pantalla apagada, flujos de carpeta/voces/lector y validación del doble toque
con los KZ ZVX. La portada del M4B se validó por tests de caja; los EPUB de
prueba no tenían portada.

## Documentación

| Documento | Contenido |
|---|---|
| [`AGENTS.md`](AGENTS.md) | Contexto y reglas para agentes IA que trabajen en el repo |

Este README y `AGENTS.md` son la única documentación versionada. El plan,
la arquitectura, el glosario y la investigación viven fuera del repo, en disco.

## Compilar

Requiere Android Studio y el SDK de Android: **`platforms;android-37.0`**, **`build-tools;36.0.0`**, **`platform-tools`**. El JDK viene incluido en Android Studio. `compileSdk 37` / `targetSdk 36` / `minSdk 26`.

```bash
git clone https://github.com/artur282/aurea.git
# abrir la carpeta en Android Studio y ejecutar, o:
./gradlew assembleDebug
```

Desde consola hace falta `JAVA_HOME` apuntando al JDK del IDE:

```bash
export JAVA_HOME="C:/Program Files/Android/Android Studio/jbr"
```

Núcleo testeable sin teléfono ni emulador:

```bash
./gradlew :core:test
```

## Licencia

**GPL-3.0** — ver [`LICENSE`](LICENSE). © 2026 Luis Cruz. No es un capricho: el motor de voz (Piper vía sherpa-onnx) incorpora `espeak-ng`, que es GPL-3.0.

## Créditos y referencias

- [sherpa-onnx](https://github.com/k2-fsa/sherpa-onnx) (Apache-2.0) — runtime de voz
- [jsoup](https://jsoup.org/) (MIT) — parseo de XHTML/OPF/NCX en la extracción EPUB
- [Apache PDFBox Android](https://github.com/TomRoush/PdfBox-Android) — lectura de PDF
- [`techempower-org/candela`](https://github.com/techempower-org/candela) (GPL-3.0) — la única implementación seria de este problema; se estudia y se cita, no se copia

## English

**Áurea** is a native Android app (**Kotlin + Jetpack Compose**) that turns **EPUB and PDF files into audiobooks, 100% offline on-device**, with a full library and **per-sentence read-along** (the text highlights exactly as it plays).

- **Features**: SAF import (single files or a whole folder) plus Aurea Studio ZIP bundles (per-chapter audio, marks and sidecars imported as ready books); PDF structure cleanup by Y coordinates; editable pronunciation dictionary with JSON import/export; Ogg/Opus conversion (measured **15.97 MB/h**), one file per chapter plus a JSON sidecar with per-sentence timestamps; `sherpa-onnx` + Piper Spanish voices running in-process, with seven downloadable voice packages verified by checksum; Room library with covers, series, collections and stats; Media3 playback with the screen off; sleep timer to the end of the current sentence, silence skipping, 0.5×–3× speed and Markdown quote export; per-chapter RTF/memory metrics with a Diagnostics screen. There is **no online book search**: the library only ingests local files; the network is used solely for the manual voice catalog, while conversion and playback stay fully offline.
- **Status**: phases 0–7 implemented and verified on a Galaxy S23; manual on-device acceptance remains.
- **Build**: open in Android Studio or run `./gradlew assembleDebug`; phone-free test suite via `./gradlew :core:test`.
- **Docs**: `AGENTS.md` (in Spanish). Only the README and the agent rules are versioned; the plan and architecture notes stay out of the repo.
- **License**: GPL-3.0 — required by `espeak-ng` inside the sherpa-onnx stack. © 2026 Luis Cruz.
