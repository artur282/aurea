# ARQUITECTURA — audilibros

> Documento técnico. Decide **con qué** y **cómo**, no **qué** (eso es `PLAN.md`).
> Todo lo marcado con ✅ está verificado contra una fuente real (ruta, URL o medición). Lo marcado con ⚠️ es inferencia mía y hay que comprobarlo al construir.

---

## 1. Principios rectores

1. **Pocos módulos, no 48.** La app de referencia (`techempower-org/candela`, GPL-3.0) resuelve este mismo problema con 48 módulos Gradle, incluyendo chat LLM, Wear OS y fuentes de ficción. Para un solo desarrollador y un solo dispositivo, eso es deuda disfrazada de ingeniería. **Cuatro módulos** y ninguno más hasta que duela.
2. **El núcleo es Kotlin/JVM puro.** Extracción, segmentación en frases, normalización de texto para TTS y el modelo de datos no deben tocar `android.*`. Así se testean en el PC con `./gradlew test` en segundos, sin emulador, sin teléfono — y eso es exactamente lo que necesitas mientras aprendes (Q6).
3. **Nada bloquea la reproducción.** La síntesis y la conversión viven detrás de una interfaz; el reproductor solo conoce *ficheros de audio ya listos* o *un flujo generado al vuelo*. Si mañana cambias Piper por otra cosa, no se toca la UI.
4. **Cada capítulo es una unidad atómica y reanudable.** No es una preferencia estética: la plataforma **obliga** (§7.3).
5. **Sin privilegios innecesarios.** Nada de `MANAGE_EXTERNAL_STORAGE`: se importa por SAF y el audio se guarda en el almacenamiento propio de la app.
6. **Lo que se pueda medir, se mide.** RTF (tiempo de CPU por segundo de audio), huecos entre frases en ms, MB/hora, latencia de arranque. Si no está en un número, no está terminado.

---

## 2. Stack con versiones verificadas

| Componente | Versión | Verificación |
|---|---|---|
| Kotlin | **2.4.20** | ✅ verificado (con KSP 2.3.12, AGP 9.4.0, Gradle 9.7.1) |
| AGP / Gradle | **9.4.0 / 9.7.1** | ✅ verificado |
| Compose BOM | **2026.09.00** (Material3 1.4.0) | ✅ verificado |
| JDK / JVM target | JBR 25 (IDE) → **target 17** | ✅ `jbr/bin/java.exe` = OpenJDK **25.0.2**; target 17 es el estándar Android actual |
| Kotlin: cómo se declara su versión | **en el `buildscript` de la raíz** | ⚠️ **AGP 9 trae Kotlin incorporado** (`android.builtInKotlin=true` por defecto): aplicar `org.jetbrains.kotlin.android` es ahora un **error de build**, no un requisito, y su KGP embebido es 2.2.10. Para el **2.4.20** verificado hay que añadir `classpath("org.jetbrains.kotlin:kotlin-gradle-plugin:2.4.20")` en el `build.gradle.kts` raíz. Comprobado compilando (2026-09-10) |
| `jvmTarget` en módulos Android | **17, sin declararlo** | Kotlin incorporado lo alinea con `compileOptions`; verificado en el bytecode (`major 61` = Java 17) |
| minSdk / targetSdk / compileSdk | **26 / 36 / 37** | ✅ candela usa `minSdk = 26` y `targetSdk = 36`; `compileSdk = 37` porque es la plataforma que quedó instalada (tabla de estado del `PLAN.md`) |
| Media3 (ExoPlayer + Session) | **1.11.0** | ✅ **Google Maven** (⚠️ androidx **no está en Maven Central**: verificado que el directorio `androidx/media3/` no existe en Central). minSdk 23. **Es la versión mínima útil**: la primera que navega capítulos de MP4/M4A/M4B nativamente |
| Room | **2.8.5** | ✅ **Google Maven** (no Central) |
| DataStore | 1.2.1 | ✅ Google Maven (1.3.x es alpha; no la queremos) |
| Paging · Navigation · Hilt | 3.5.1 · 2.10.1 · 2.60.1 (o Koin 4.2.2) | ✅ verificado |
| mp4parser (capítulos del M4B) | **org.mp4parser:muxer:1.9.56** | ✅ Apache-2.0. Hace falta porque `MediaMuxer` **no tiene API de capítulos**. Alternativa verificada en la app de referencia: escribir los átomos a mano en JVM puro, sin dependencia (`docs/estudio-candela.md` §5) |
| WorkManager | 2.11.2 | ✅ Google Maven |
| pdfbox-android (`com.tom-roush:pdfbox-android`) | 2.0.27.0 | ✅ **Maven Central**, 29 versiones. El infierno de jcenter que mató el intento Flutter ya no existe |
| Readium kotlin-toolkit (`readium-shared`, `readium-streamer`) | 3.3.0 | ✅ Maven Central, BSD-3 |
| sherpa-onnx | **v1.13.8** | ✅ asset `sherpa-onnx-v1.13.8-android.tar.bz2` (y `-android-static-link-onnxruntime.tar.bz2`) existe en el release |
| ML Kit text-recognition | 16.0.1 | ✅ existe — **v2, no v1** (Q8: sin OCR en v1) |

---

## 3. Mapa de módulos

```
:app        UI Compose, navegación, DI, wiring de todo. Delgado a propósito.
:core       Kotlin/JVM puro. Extracción EPUB/PDF, segmentación en frases,
            normalización para TTS, modelos de dominio. TESTEABLE EN PC.
:tts        Motor sherpa-onnx (AAR nativo), caché de voces, encoder
            Opus/AAC, pipeline de audio sin huecos.
:data       Room + DataStore. Esquema, DAOs, migraciones, repositorios.
```

**Por qué cuatro y no uno:** `:core` aísla lo que se testea sin Android (el 60% de la lógica y el 100% de los tests rápidos); `:tts` aísla el AAR nativo (así `abiFilters` y R8 solo se complican ahí); `:data` aísla el esquema; `:app` no sabe de JNI ni de SQL. Cuando algo se rompa, sabes en qué módulo mirar.

**Anti-objetivo:** no crear un módulo por concepto (un `:core-voice-testkit`, un `:source-epub-writer`…). Eso es lo que hace candela y es su mayor coste.

---

## 4. Flujo de datos de punta a punta

```
[1] IMPORTAR      SAF (ACTION_OPEN_DOCUMENT) → copia a filesDir/sources/
                  Extraer metadatos + portada → fila en Room (status = IMPORTED)

[2] EXTRAER       :core
                  EPUB → estructuras semánticas por capítulo
                  PDF  → pdfbox-android, página a página, con out-line
                  ¿sin capa de texto? → status = NEEDS_OCR y se avisa. FIN (Q8)

[3] SEGMENTAR     :core  → List<Utterance>  (LA unidad de trabajo)
                  Un utterance = una frase + su párrafo + offsets de carácter

[4] NORMALIZAR    :core  → texto listo para el motor
                  números/fechas/símbolos → palabras; abreviaturas; guiones

[5] SINTETIZAR    :tts   sherpa-onnx in-process, FRASE A FRASE
                  De cada frase sale su PCM Y su duración exacta

[6] CODIFICAR     :tts   PCM → Opus/Ogg 32 kbps mono (API 29+)
                          o AAC/M4A (API 26–28)
                  Un fichero por capítulo + sidecar .json de utterances

[7] REPRODUCIR    :app   Media3 ExoPlayer + MediaSessionService
                  Cola de capítulos, velocidad por PlaybackParameters
                  Read-along: sidecar → resalta la frase activa
```

El paso [5] es el que define la arquitectura entera: **como sintetizamos por frase, cada frase nace con su marca de tiempo**. El read-along no es un módulo aparte, es un subproducto gratis del motor. Por eso Q14 = "frase" es una buena decisión y no un capricho caro.

---

## 5. Audio: formato, y por qué

| | Decisión | Razón |
|---|---|---|
| Formato | **Ogg/Opus 32 kbps mono** (VBR) | ~14 MB/hora ✅. Licencia libre, sin regalías, encoder nativo |
| Fallback | **AAC/M4A 48 kbps mono** | El **encoder Opus entra en API 29** ✅ (Android 10). En 26–28 no hay Opus: se detecta en runtime y se usa AAC |
| Prohibido | WAV PCM | **158,8 MB/hora** ✅. Un libro de 15 h = 2,4 GB. Con 28 GB libres (Q15) te caben 11 libros y ya no es una biblioteca |
| Capítulos | **Un fichero por capítulo** + índices en Room | Borrar lo ya oído, cambiar de voz por capítulo, reanudar sin recomprimir. M4B llega en v2 como *export* |
| M4B con capítulos (v2, *export*) | Pista de capítulos **QuickTime** escrita con **mp4parser 1.9.56** (Apache-2.0) o **a mano** como candela (`docs/estudio-candela.md` §5) | ✅ Media3 **1.11.0** lee esos capítulos y los expone como `androidx.media3.extractor.metadata.Chapter` (`getStartTimeMs` / `getEndTimeMs` / `getTitle`, anotado `@UnstableApi`) → navegación nativa. Ojo: los tiempos vienen relativos al *Period*, hay que restar el `windowOffset` antes de `seekTo`. **No hay `seekToChapter()` de alto nivel** |
| Detección | `Build.VERSION.SDK_INT >= 29` en runtime | Un solo APK sirve en tu S23 y en cualquier móvil viejo. No subimos `minSdk` por un encoder |

⚠️ El muxer Ogg de Android (`MediaMuxer` con `MUXER_OUTPUT_OGG`) es el punto con más riesgo de la fase 3. **Plan B ya decidido:** si da problemas, AAC/M4A; y si el formato contenedor sigue estorbando, escribir las páginas Ogg a mano (Opus es un formato de páginas sencillo) o pasar a `.opus` crudo sin muxer. No se bloquea el proyecto por un contenedor.

---

## 6. Motor de voz

### 6.1 Rutas de integración

| Ruta | Cuándo | Nota |
|---|---|---|
| **A. AAR oficial de sherpa-onnx** ← elegida (Q17a) | Fase 2 | Descargar `sherpa-onnx-v1.13.8-android.tar.bz2` ✅, copiar las `.so` a `jniLibs/<abi>`, compilar con `./gradlew :sherpa_onnx:assembleRelease`. API Kotlin `OfflineTts` / `generateWithCallback` |
| B. `com.github.techempower-org:VoxSherpa-TTS:v2.10.0` (JitPack) | Plan B | Ya empaquetado, resuelto y **verificado en producción en candela** (su `core-playback/build.gradle.kts` usa esa coordenada + `com.github.k2-fsa:sherpa-onnx:1.13.4`) |
| **D. `TextToSpeech` del sistema** ← elegida (Q17d) | Siempre disponible | Voz de reserva y "léeme esta frase". Cero MB. **No** es el motor de conversión: se corta con la pantalla apagada. ⚠️ Y **no puede hacer read-along**: `onRangeStart()` solo funciona si el motor lo implementa, y los motores neuronales instalables (como HayaiTTS) **nunca llaman a `SynthesisCallback.rangeStart()`**. El resaltado fino es exclusivo de nuestro motor in-process |

`<queries>` con `TTS_SERVICE` en el manifiesto (obligatorio en API 30+ para poder ver el motor del sistema).

### 6.2 Por qué in-process y no el framework de Android

El framework `TextToSpeech` de Android usa un buffer de `AudioTrack` pequeño y **se producen cortes entre frases**. Está documentado por los autores de la app de referencia (*"its small AudioTrack buffer underruns between sentences on modest hardware"*) y hay un issue abierto en sherpa-onnx de **pausas largas entre frases en un Samsung S23** — tu móvil exacto. Por eso el motor va **enlazado en el proceso**, con `AudioTrack` propio (§8).

### 6.3 Ficheros del modelo en disco

Cada voz = **tres piezas inseparables**:

```
filesDir/voices/es_ES-davefx-medium/
    model.onnx          ← los pesos (20–109 MB según voz)
    tokens.txt          ← fonema → id
    espeak-ng-data/     ← G2P (grafema → fonema) para español
```

⚠️ Si falta cualquiera de las tres, el motor responde *"Failed to create offline tts"*. Fue exactamente el fallo que te bloqueó en Flutter. Esas tres piezas se descargan **una vez** (o se copian por cable) y se guardan fuera del APK.

### 6.4 Catálogo de voces — decisión tomada (Q18 = "elige tú")

Verificado: las fichas de las voces **no documentan el género**; solo el número de hablantes. Por eso no puedo prometerte "cuatro voces: castellano/latino × hombre/mujer". El catálogo real (16 entradas en HF, **9 voces ES útiles**) y mi decisión:

| Voz | Acento | Tamaño | Papel en v1 |
|---|---|---|---|
| `es_ES-davefx-medium` | castellano | ~63 MB | **VOZ POR DEFECTO.** CC0, castellano, 1 hablante. Es la que ya tienes descargada del prototipo |
| `es_MX-claude-high` | mexicano | ~60 MB | **Segunda por defecto** (latino) |
| `es_AR-daniela-high` | argentino | — | Opción femenina latina, descarga bajo demanda |
| `es_ES-sharvard-medium` | castellano | ~73 MB | **2 hablantes** → expone `speaker_id`: dos timbres en un solo modelo. Es la vía honesta al hueco femenino castellano |
| `es_ES-carlfm-x_low` | castellano | ~20 MB | Modo ahorro |
| `es_ES-mls_9972-low` / `mls_10246-low` | castellano | ~20 MB | Alternativas ligeras |
| `es_ES-miro-high` | castellano | — | Alternativa de calidad |
| `es_MX-ald-medium` | mexicano | ~60 MB | Alternativa latina |
| ~~`es_ES-glados-medium`~~ | — | — | Voz de broma (robótica). No para un libro |

**La verdad incómoda que queda escrita en el plan:** no existe una voz **femenina castellana** verificada en Piper. La app no va a fingir que sí. Lo que hace:
1. Deja elegir voz **por libro** (y en v2, por personaje).
2. Si el modelo es multi-hablante, deja elegir `speaker_id`.
3. Si ninguna convence, el TTS del sistema cubre el hueco con la voz que traiga instalada.

Todas las voces se listan con su tamaño antes de descargar, y se pueden borrar sin tocar la biblioteca.

---

## 7. Conversión larga: la parte que la plataforma te impone

### 7.1 Piezas

- **`WorkManager`** con un `CoroutineWorker` único por capítulo (`UniqueWorkName = book-<id>-ch-<n>`).
- **Servicio en primer plano** con `android:foregroundServiceType="mediaProcessing"` — ✅ verificado en la doc oficial: *"Service for performing time-consuming operations on media assets, like converting media to different formats"*.
  - Permiso en el manifiesto: `FOREGROUND_SERVICE_MEDIA_PROCESSING`
  - Constante: `FOREGROUND_SERVICE_TYPE_MEDIA_PROCESSING`
  - **Sin prerrequisitos de runtime** (no pide permisos al usuario) ✅
- ⚠️ Tres formas de romperlo: si falta el tipo en el manifiesto → `MissingForegroundServiceTypeException`; si no se llama a `stopSelf()` al terminar → `RemoteServiceException`; y **desde Android 12 no se puede arrancar un servicio en primer plano desde segundo plano** (y `BOOT_COMPLETED` no puede lanzar `mediaProcessing`). Traducción: **la conversión la lanza el usuario**, nunca un receptor de arranque.
- `POST_NOTIFICATIONS` no exime de mostrar la notificación: no se puede convertir "en silencio".
- **Notificación** de progreso con el capítulo actual y el % real (frases hechas / totales), botón de cancelar, y el libro como `setContentTitle`.

### 7.2 El límite que obliga a rediseñar

✅ Doc oficial: *"The system allows this service a limited time to run; under normal circumstances, this time limit would be 6 hours out of every 24"* — y ese límite es **compartido por todos los servicios `mediaProcessing` de la app**. Y si se agota, el sistema llama a `Service.onTimeout(int, int)`.

Traducción al plan:
- **La conversión de un libro NO es un proceso largo: es una cola de trabajos cortos y reanudables.** Cada capítulo termina, se persiste y libera el servicio. Si mañana se retoma, empieza donde quedó.
- Hay que implementar `onTimeout`: parar limpiamente, marcar el capítulo como `PENDING` y reprogramar (o esperar a que el usuario lo relance).
- Por eso el estado vive en **Room**, no en memoria. Un `ConversionJob` por capítulo con `state`, `progress`, `error`.

### 7.3 Reglas de oro de la cola

1. Por defecto, **un solo capítulo a la vez** (la síntesis satura la CPU; paralelizar empeora el RTF y calienta el teléfono para nada).
2. **Cancelable en cualquier momento** sin corromper nada: el fichero se escribe en `.part` y solo se renombra al terminar.
3. **Reanudable**: al volver, si `.part` existe, se recomienza ese capítulo (barato) pero nunca el libro entero.
4. Progreso honesto: porcentaje basado en frases completadas, no en una barra animada.
5. Prioridad: el capítulo que estás escuchando > el siguiente > el resto.

---

## 8. Reproducción sin huecos

**El reproductor:** Media3 `ExoPlayer` + `MediaSessionService` (servicio en primer plano tipo `mediaPlayback`). Esto es lo que arregla la limitación del prototipo Flutter (*"la reproducción se corta con la pantalla apagada"*): la sesión de medios y su servicio es exactamente el mecanismo que la plataforma tiene para eso.

**El pipeline (modo "al vuelo" y "leer frase"):**
- Productor/consumidor: un hilo sintetiza la frase *N+1* mientras suena la *N*.
- `AudioTrack` con buffer grande (varias veces `getMinBufferSize`), en modo streaming.
- Los PCM llegan por callback (`generateWithCallback`) y se escriben en el `AudioTrack` en bloque.
- Al ser **frase a frase**, cada frontera trae su `startMs`/`endMs` — el mismo dato que alimenta el read-along.
- Objetivo medible: **ningún hueco perceptible > 250 ms** entre frases en el S23. Se mide con un log de timestamps, no a oído.

**Modo normal (fichero ya convertido):** ExoPlayer reproduce la lista de capítulos. Velocidad 0,5×–3× con `PlaybackParameters` (no se regenera audio: es un cambio de ratio en el decodificador).

⚠️ **Media3 no persiste la posición.** Se restaura a mano: `setMediaItems(items, index, startPositionMs)` con el `(bookId, índice, posiciónMs)` leído de Room/DataStore. Si no se hace, la app siempre empieza por el principio.

**Jerarquía real (verificada en los *sources*):** `MediaLibraryService extends MediaSessionService extends LifecycleService`. En v1 usamos **`MediaSessionService`** (más simple); el día que quieras Android Auto se cambia por `MediaLibraryService` y se gana el árbol de navegación de la biblioteca.

---

## 9. Read-along (v1, por frase — Q14)

El truco: **el mapa texto ↔ tiempo se genera al convertir, no al reproducir.**

**Cómo se obtiene el tiempo exacto (verificado en el código de sherpa-onnx):** el motor **no da marcas de tiempo**: su `GeneratedAudio` es `{samples, sample_rate}` y el callback entrega PCM crudo por frase. La solución es llamar **una frase por vez** (`max_num_sentences = 1`) y medir `num_samples / sample_rate` para acumular `startMs`/`endMs`. Cada frase nace ya medida, sin necesidad de alineación forzada.

⚠️ **Y Readium no lo resuelve por nosotros:** sus *media overlays* de EPUB (SMIL) están en la hoja de ruta como *planned*, **no implementados**; no existe ninguna librería Android/Kotlin que genere o consuma SMIL. Por eso el mapa es nuestro, en un sidecar propio. (Lo que sí tiene Readium es la *Decoration API* para resaltar.)

**Sidecar por capítulo** (`filesDir/audio/<bookId>/<chapter>.json`):

```json
{
  "chapter": 3,
  "durationMs": 623145,
  "voice": "es_ES-davefx-medium",
  "utterances": [
    { "i": 0, "para": 0, "startMs": 0,      "endMs": 2140,
      "text": "La nave salió del warp en silencio.",
      "charStart": 0,   "charEnd": 39 },
    { "i": 1, "para": 0, "startMs": 2140,   "endMs": 5310,
      "text": "Nadie dijo una palabra.",
      "charStart": 40,  "charEnd": 66 }
  ]
}
```

- `startMs/endMs` → resaltado y *seek* (tocar una frase te lleva a su segundo).
- `charStart/charEnd` → reconstruir el párrafo y pintar la frase dentro, sin duplicar el texto.
- `para` → agrupar frases en párrafos para el resaltado a dos niveles (párrafo atenuado, frase encendida).

El fichero es pequeño: un capítulo de 400 frases ≈ 60 KB. Cien capítulos ≈ 6 MB. Cabe de sobra.

La UI: `LazyColumn` de párrafos, índice frase-activa desde el `Player` (`currentPosition` → búsqueda binaria en el sidecar), y un *auto-scroll* que solo actúa si el usuario no ha tocado la pantalla en los últimos segundos.

---

## 10. Datos

### Room (lo que se consulta y se ordena)

| Entidad | Contenido |
|---|---|
| `Book` | título, autor, serie, índice de serie, portada, ruta de origen, idioma, formato, estado, voz asignada, `addedAt`, `lastOpenedAt`, `pinned` |
| `Chapter` | FK libro, índice, título, longitud de texto, estado de conversión, ruta del audio, duración, ruta del sidecar |
| `Progress` | FK libro, índice de capítulo, índice de frase, posición ms, `updatedAt`, completado |
| `Bookmark` | FK libro, capítulo, frase, posición ms, nota de texto, fecha |
| `Collection` / `Tag` + tabla cruzada | estanterías y etiquetas |
| `Voice` | id, nombre, idioma, ruta del modelo/tokens/espeak, tamaño en bytes, `speakerId`, descargada sí/no |
| `ConversionJob` | FK libro+capítulo, estado, progreso, error, intentos |
| `ListeningSession` | libro, inicio, fin, ms escuchados → estadísticas e historial |

### DataStore (lo que solo se ajusta)

Caché máxima, "borrar lo escuchado automáticamente", velocidad por defecto, segundos de rebobinado al reanudar, saltar silencios on/off, tema, modo de resaltado, voz favorita. Y el **diccionario de pronunciación**: tabla de reemplazos (`regex → reemplazo`) en JSON, aplicada en el paso [4] del flujo, editable desde ajustes ("Fulgrim" → "Fúlgrim").

**Por qué Room y no ficheros JSON** (como el prototipo Flutter): búsqueda, filtros por estado, orden por autor/serie/reciente y cruzado de colecciones son consultas SQL de una línea, y en JSON son código a mano con bugs. Room además da migraciones: cuando añadas campos en v2, la biblioteca no se borra.

---

## 11. Almacenamiento y caché

- **Origen:** `filesDir/sources/<bookId>.epub|pdf` (copiado al importar, para que el libro no dependa de la SD del usuario ni del permiso de SAF).
- ⚠️ Al importar por SAF hay que llamar a **`takePersistableUriPermission`**: si no, el permiso se pierde al cerrar la app y el fichero deja de ser legible.
- **Audio:** `getExternalFilesDir("audio")/<bookId>/<capítulo>.<ogg|m4a>` + sidecar `.json` al lado. **Sin permisos**: es almacenamiento propio de la app.
- ⚠️ Al ser almacenamiento privado, **otros reproductores no ven el audio**. Si en v2 quieres que Audiobookshelf o Voice te lo lean, se exporta a `MediaStore.Audio` bajo la carpeta **`Audiobooks/`** (existe nativamente en MediaStore) usando `IS_PENDING` mientras se escribe.
- **Política:** límite configurable (por defecto **4 GB** — con 28 GB libres no tiene sentido ser tacaño), desalojo LRU del capítulo **ya escuchado** más antiguo, y botón **"anclar libro"** que lo protege del desalojo.
- **Nunca se desaloja:** el capítulo que se está reproduciendo, los capítulos con marcadores, y el primer capítulo de un libro anclado.
- **Borrar datos del libro** = borrar origen, audio, sidecars y filas. Un solo botón.
- Ojo al límite real: 42 libros × ~150 MB ≈ **6 GB**. Con 28 GB cabe la biblioteca entera, así que anclar la saga completa es viable, pero el límite configurable evita que eso crezca sin que te enteres.

---

## 12. Lo que NO vamos a hacer

| No | Por qué |
|---|---|
| OCR en v1 | Q8. Solo un aviso claro: *"escaneado, requiere OCR"* |
| M4B con capítulos en v1 | El átomo `chpl` a mano es trabajo real sin retorno inmediato. `export` en v2 |
| El motor TTS como app APK independiente de la app | Era la salida para las licencias **si publicaras**. Q1 = uso personal: no distribuyes, no hay obligación |
| Un módulo por concepto | 48 módulos es el camino a abandonar el proyecto en la fase 4 |
| Detección automática de personajes/diálogos | Modelo extra y falsos positivos. La raya `—` ya marca el diálogo: regla barata en v2 |
| Play Store | Q1: obliga a resolver tamaño de AAB, licencias y dispositivos ajenos antes de saber si el producto sirve |
| `MANAGE_EXTERNAL_STORAGE` | Se importa por SAF y se escribe en almacenamiento propio. Cero permisos de riesgo |

---

## 13. Riesgos técnicos con plan B

| # | Riesgo | Prob. | Plan B |
|---|---|---|---|
| 1 | Integrar el AAR de sherpa-onnx y las 3 piezas del modelo | Media | Copiar el modelo por cable en vez de descargarlo; en último término `com.github.techempower-org:VoxSherpa-TTS:v2.10.0` (JitPack) o el TTS del sistema |
| 2 | El muxer Ogg de Android no produce un fichero válido | Media | AAC/M4A (§5); si el contenedor sigue estorbando, escribir las páginas Ogg a mano |
| 3 | El motor no arranca: `"Failed to create offline tts"` | Media-alta | Es el fallo exacto del prototipo. Checklist: ¿están las 3 piezas?, ¿la ruta es correcta?, ¿el ABI es arm64? |
| 4 | RTF peor de lo esperado → convertir un libro tarda horas | Baja-media | Referencia: 0,357 en una Pi 4 ✅. Mitigación: convertir solo el capítulo que vas a oír; el resto bajo demanda |
| 5 | El segmentador parte frases por abreviaturas (`Sr.`, `etc.`) | **Alta** | Es el riesgo real de la fase 1. Corpus de 1000 frases revisadas a mano + reglas españolas + tests que no se borran |
| 6 | El texto de PDF sale con cabeceras, pies y guiones de línea | **Alta** | `PDFTextStripper` con orden por posición + heurísticas (líneas repetidas, palabras partidas) + revisión manual de los 9 PDF |
| 7 | El EPUB usa un `nav`/`ncx` raro y el TOC sale plano | Media | Readium + fallback Jsoup sobre el *spine*; si el TOC no existe, capítulos = ficheros del *spine* |
| 8 | Curva de aprendizaje de Kotlin/Android frena la fase 4+ | Media | Las fases 1–3 son lógica y fontanería; la UI compleja llega cuando ya sabes Kotlin |
| 9 | Desalojo de caché borra algo que querías | Baja | Nunca se desaloja lo que suena, lo marcado ni lo anclado (§11) |
| 10 | Se agota el límite de 6 h/24 h de `mediaProcessing` ✅ | Media | Diseño reanudable + `onTimeout` (§7.2). No es un accidente: está previsto |
| 11 | Hueco audible entre capítulos al encadenar ficheros (gapless) | Media | Unir en un M4B único (v2, §5) o asumir el hueco mínimo; se mide en la fase 5 |
| 12 | El RTF real en el S23 se parece al de candela (que cita 0,285× realtime) y convertir un libro son horas | Media | ⚠️ Dato ambiguo del informe: «0,285×» y «14 h de cómputo para 4 h de audio» no cuadran entre sí. **Se mide en la fase 2**; mitigación: convertir solo el capítulo que vas a oír |
| 13 | Alguien (o tú mismo) intenta usar **ffmpeg-kit** por un tutorial viejo | **Alta** | ffmpeg-kit **está retirado** (el sucesor es *source-only* y no publica binarios en Maven Central). Aquí no hace falta: `MediaCodec` + `MediaMuxer` + mp4parser |

---

## 14. Presupuesto de contexto del motor (para no repetir el muro de Flutter)

Los cuatro fallos reales del intento anterior, con su causa raíz, y por qué aquí no aparecen:

| Fallo de Flutter | Causa raíz | En Kotlin |
|---|---|---|
| `pdf_text` no compila con AGP 8+ | plugin Dart abandonado, sin `namespace` | `pdfbox-android` es Java real, en Maven Central ✅ |
| `jcenter` muerto para `pdfbox-android` | repositorio desaparecido | Maven Central ✅ |
| Infierno de dependencias Dart (`epubx` vs `pdfrx_engine` vs `image ^4`) | ecosistema Dart fragmentado | El EPUB lo lee Readium (BSD-3, Maven Central ✅) o `Jsoup` |
| `sherpa_onnx` en Windows: choque de versiones de ONNX Runtime → **audio vacío** | binario de escritorio mal enlazado | En Android el AAR trae las `.so` por ABI: no hay ONNX Runtime global que chocar |
| `"Failed to create offline tts"` | faltaba `model.onnx`, `tokens.txt` o `espeak-ng-data` | Sigue siendo el riesgo real: **las tres piezas o nada** (§6.3) |
| Se corta con la pantalla apagada | limitación conocida del MVP (`audio_service`) | `MediaSessionService` + `mediaPlayback` (§8) |

**Lección del prototipo que sí conservamos (Q13 = "lo eliminé"):** su estructura de datos era la correcta — `sections → utterances` (frases) y `progress` por frase. Esa idea (`Chapter → Utterance`, progreso por frase) entra en este diseño tal cual; el código Dart, no.
