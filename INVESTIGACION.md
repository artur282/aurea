> **Actualizacion 2026-11-28:** el proyecto reemplazo Piper por **Kokoro 82M multi-lang v1.0 int8**. El contenido historico se conserva como evidencia de la fase anterior; el estado vigente esta en README.md e inicio.md.

# INVESTIGACIÓN — Áurea

> Todo lo que en este documento está marcado con ✅ se verificó contra una fuente real (URL, ruta de fichero o medición) el 2026-09-10, salvo donde la sección indique otra fecha. Lo marcado con ⚠️ es inferencia. Lo que no se pudo verificar se dice explícitamente en la sección **Límites de este informe**.

---

## 1. Método (y sus heridas)

La investigación se hizo con **subagentes en paralelo** (uno por tema) más **verificación propia** de cada dato que iba a entrar en la arquitectura.

| Subagente | Resultado |
|---|---|
| TTS offline en Android, español, licencias | ✅ **Completado.** Informe de 25 KB en `C:\Users\Luis\tts-offline-android-2026.md` |
| Extracción de texto EPUB/PDF | ✅ Completado |
| Estado del arte / apps existentes | ✅ Completado |
| Arquitectura Android/Kotlin + Media3 | ✅ **Completado al tercer intento** (48 KB en `C:\Users\Luis\audiolibros-offline-arquitectura-2026.md`). Los dos primeros intentos murieron con el informe vacío |

Lo que cubría el subagente caído lo verifiqué yo directamente: `MediaMuxer.OutputFormat`, `MediaCodecList`, el nivel de API de Opus, los tipos de servicio en primer plano, el release de sherpa-onnx y cada coordenada de Gradle. **Regla adoptada:** ninguna dependencia entra al Gradle sin comprobar que existe y en qué repositorio.

---

## 2. Dependencias: coordenadas verificadas

| Artefacto | Repositorio | Estado |
|---|---|---|
| `com.tom-roush:pdfbox-android:2.0.27.0` | Maven Central | ✅ existe (29 versiones) |
| `org.readium.kotlin-toolkit:readium-shared` / `readium-streamer` **3.3.0** | Maven Central | ✅ existe, BSD-3, minSdk 23, sin WebView |
| `androidx.media3:*` **1.11.0** | Google Maven | ✅ existe |
| `androidx.room:room-*` **2.8.5** | **Google Maven** | ✅ existe. ⚠️ **Corrección:** androidx **no** está en Maven Central (verificado: el directorio `androidx/media3/` no existe en `repo1.maven.org`) |
| `androidx.datastore:datastore-preferences` **1.2.1** | Google Maven | ✅ existe (1.3.x es alpha) |
| `androidx.work:work-runtime-ktx` **2.11.2** | Google Maven | ✅ existe |
| `com.google.mlkit:text-recognition` **16.0.1** | Google Maven | ✅ existe (para v2, no v1) |
| `com.github.techempower-org:VoxSherpa-TTS:v2.10.0` | JitPack | ✅ builds `ok`. **Coordenada corregida** (2026-09-10) leyendo el `core-playback/build.gradle.kts` de candela: este documento la tenía mal escrita como `.VoxSherpa-TTS:engine-lib`, que no es una coordenada Gradle válida |
| `org.mp4parser:muxer` **1.9.56** | Maven Central | ✅ Apache-2.0. Sirve para escribir los capítulos del M4B (`MediaMuxer` no los soporta). ⚠️ **No es la única vía**: candela los escribe **a mano** en JVM puro, sin mp4parser — ver `docs/estudio-candela.md` §5 |
| ~~`com.arthenica:ffmpeg-kit`~~ | — | ❌ **Retirado** (jul-2026). Su sucesor es *source-only* y no publica en Maven Central: en `com/arthenica/` solo quedan `smart-exception-*`. **No se usa** |

**Lección:** el intento anterior en Flutter murió, entre otras cosas, porque `pdfbox-android` vivía en `jcenter`, que desapareció. Hoy está en **Maven Central** y el problema no existe.

---

## 3. Motores TTS: la comparación

Fuente: informe del subagente (`C:\Users\Luis\tts-offline-android-2026.md`, 25 KB) con mediciones propias donde se indica.

| Motor | Licencia | Voces ES | Tamaño | Velocidad (RTF) | Integración Android |
|---|---|---|---|---|---|
| **Piper** (rhasspy) | Código MIT, **pero embebe `espeak-ng` (GPL-3)** → el binario es **GPL-3** ✅ | **9 voces** es_ES / es_MX / es_AR | 20–109 MB ✅ (medido vía la API de HuggingFace) | **0,357** en Pi 4 a 4 hilos ✅; 0,819 s / 0,213 s por frase en Android 15 ✅ | Sin artefacto oficial; ports GPL; **vía sherpa-onnx sí** |
| **sherpa-onnx** | Runtime **Apache-2.0**, pero compila `csukuangfj/espeak-ng` (GPL-3) en la `.so` al activar TTS ✅ (visto en `cmake/espeak-ng-for-piper.cmake`) | Todas las voces Piper ES | AAR 47,8 MB (4 ABIs) / 36,9 MB estático + modelo 20–311 MB ✅ | hereda Piper | **Oficial**: tarball del release → `jniLibs/<abi>` → `./gradlew :sherpa_onnx:assembleRelease`; API `OfflineTts.generateWithCallback` |
| Kokoro-82M | Pesos Apache-2.0 | **3 voces ES con G2P débil** | 311–330 MB | **3,191** (3× más lento que tiempo real) ✅ | **Descartado para español** |
| MeloTTS | MIT | Sí | 163 MB | 2,518–6,727 | **Sin runtime Android** |
| Supertonic-3 | OpenRAIL | `supertonic-3-es` | — | 2,5–3,4× más lento que Piper ✅ | Existe, pero lento |
| Matcha-TTS | — | **No hay modelo en español** | — | — | — |
| XTTS-v2 | **CPML = no comercial** | — | — | — | Descartado |
| Mimic3 / MMS | **AGPL-3.0 / CC-BY-NC-4.0** | — | — | — | Descartados |
| **TTS nativo de Android** | Sin licencia, 0 MB | Las del sistema | 0 | Depende del motor | `getVoices()` + `synthesizeToFile()`; **se corta con la pantalla apagada** |

### Conclusión

**Piper vía sherpa-onnx** es la única ruta que cumple: español de verdad, calidad alta, velocidad por encima del tiempo real, integración Android oficial y licencias compatibles.

### El asunto de las licencias, resuelto

Piper arrastra `espeak-ng` (GPL-3) y sherpa-onnx lo compila dentro de su `.so` cuando activas TTS. O sea: **el binario resultante es GPL-3**, y el MIT de `rhasspy/piper` no lo salva.

Para Luis esto **no tiene consecuencias**: no se distribuye la app (Q1: herramienta personal). No hay obligación de nada. Como el repo será público por portafolio, se licencia **GPL-3.0** y asunto cerrado (Q21). Si algún día hubiera que distribuirla, la salida limpia documentada es un **APK de motor TTS independiente** consumido por la app cerrada a través de la API `TextToSpeech` (patrón que usan HayaiTTS / VoxSherpa) — pero eso es un problema que **no existe** hoy.

---

## 4. El catálogo real de voces en español

✅ Verificado consultando el índice de voces (16 entradas) y las fichas de HuggingFace.

**Hallazgo importante: las fichas de las voces NO documentan el género.** Solo el número de hablantes. Cualquier tabla que afirme "mujer/hombre" sin escuchar es inventada.

| Voz | Acento | Nota verificada |
|---|---|---|
| `es_ES-davefx-medium` | castellano | 1 hablante, CC0. **Es la que ya está descargada** en tu PC |
| `es_ES-sharvard-medium` | castellano | **2 hablantes** (→ `speaker_id` seleccionable) |
| `es_ES-carlfm-x_low` | castellano | ~20 MB, dominio público |
| `es_ES-mls_9972-low` / `mls_10246-low` | castellano | ~20 MB, OpenSLR 94, 1 hablante cada una |
| `es_ES-miro-high` | castellano | Alternativa de calidad alta |
| `es_ES-glados-medium` | castellano | Voz de broma (robótica) |
| `es_AR-daniela-high` | argentino | Única con nombre claramente femenino |
| `es_MX-claude-high` / `es_MX-ald-medium` | mexicano | ~60 MB, 1 hablante cada una |

**Consecuencia sobre Q11** ("castellano y latino, voces de mujer y hombre"): se puede dar **castellano / latino** y **dos timbres** eligiendo voz, pero **no puedo garantizar una voz femenina castellana** — sencillamente no hay una verificada. En lugar de fingir, la app: expone el catálogo completo con tamaños, permite elegir `speaker_id` en modelos multi-hablante, y usa el **TTS del sistema** como red de seguridad.

---

## 5. Plataforma Android: lo que impone y lo que permite

| Dato | Hallazgo ✅ |
|---|---|
| **Encoder Opus** | Disponible desde **Android 10 (API 29)**. Decoder desde Android 5 |
| **`MediaMuxer.OutputFormat`** | Tiene `MUXER_OUTPUT_OGG` |
| **Formato de salida** | Ogg/Opus 32 kbps mono ≈ **14 MB/h**. WAV PCM = **158,8 MB/h** (2,4 GB para un libro de 15 h) |
| **Servicio en primer plano `mediaProcessing`** | *"Service for performing time-consuming operations on media assets, like converting media to different formats"*. Permiso `FOREGROUND_SERVICE_MEDIA_PROCESSING`, constante `FOREGROUND_SERVICE_TYPE_MEDIA_PROCESSING`, **sin prerrequisitos de runtime** |
| **Límite de `mediaProcessing`** | *"The system allows this service a limited time to run; under normal circumstances, this time limit would be 6 hours out of every 24"* — **compartido por todos los servicios de la app**. Si se agota, el sistema llama a `onTimeout(int,int)` |
| **`TextToSpeech` del sistema** | `getMaxSpeechInputLength()` está limitado (trocear en ~4000 caracteres); requiere `<queries>` con `TTS_SERVICE` en API 30+ para poder ver el motor instalado |
| **El corte con la pantalla apagada** | Causa raíz: el buffer de `AudioTrack` del framework `TextToSpeech` se vacía entre frases. Solución: enlazar el motor **en el proceso** con `AudioTrack` propio + prefetch |
| **Media3 y la posición** | ⚠️ Media3 **no persiste** la posición de reproducción: se restaura con `setMediaItems(items, index, startPositionMs)` |
| **Capítulos en Media3** | ✅ **1.11.0** es la primera versión que extrae metadatos de capítulos (formatos Nero y QuickTime) y los expone como `androidx.media3.extractor.metadata.Chapter` (`getStartTimeMs` / `getEndTimeMs` / `getTitle`, `@UnstableApi`) → *"native chapter navigation in MP4, M4A, and M4B files"*. Sus tiempos son relativos al *Period*: hay que restar el `windowOffset`. **No existe `seekToChapter()`** de alto nivel |
| **Jerarquía de Media3** | ✅ `MediaLibraryService extends MediaSessionService extends LifecycleService`; minSdk de Media3 1.11.0 = **23** |
| **Errores de servicio en primer plano** | ⚠️ Sin tipo declarado → `MissingForegroundServiceTypeException`; sin `stopSelf()` al acabar → `RemoteServiceException`; Android 12+ prohíbe arrancar un FGS desde segundo plano; `BOOT_COMPLETED` no puede lanzar `mediaProcessing`; `POST_NOTIFICATIONS` no exime de mostrar la notificación |
| **Imprescindible al importar** | `takePersistableUriPermission` — sin él, el permiso del fichero se pierde al cerrar la app |
| **Salida visible a otros reproductores** | `MediaStore.Audio` incluye la carpeta nativa **`Audiobooks/`**; se escribe con `IS_PENDING` |
| **Encoders reales** | AAC-LC ✅ · FLAC ✅ · **Opus ✅ (Android 10+)** · MP3 ❌ · Vorbis ❌ |
| **Tamaños reales** | Opus 32 kbps ≈ **13,7 MB/h** · AAC-LC 64 kbps ≈ 27,5 MB/h · PCM 22,05 kHz mono ≈ **151 MB/h** |

**Consecuencia de diseño #1:** la conversión de un libro **no puede ser un proceso monótono de 15 horas**; tiene que ser una cola de capítulos cortos y reanudables con `onTimeout` implementado. Eso no es elegancia: es la plataforma.

**Consecuencia de diseño #2:** usar el framework `TextToSpeech` como motor principal sería reproducir el bug del prototipo. Solo como reserva.

---

## 6. Estado del arte: no existe una app que haga esto

✅ El subagente de nicho revisó el ecosistema: **no hay ninguna app Android de código abierto con tracción que haga EPUB/PDF → audiolibro offline**. Lo que hay son lectores con TTS del sistema encima (Librera, @Voice, Smart Audiobook Player) o experimentos sin mantenimiento (`ooga-og/readaloud`, `kroryan/Audiobookreader`, `misaka02/ai-audiobook-android`…).

Traducción: el hueco es real y el proyecto tiene valor de portafolio por sí mismo.

### 6.1 La excepción importante: `techempower-org/candela` ("storyvox")

Existe **una** implementación seria y reciente de exactamente este problema: Android nativo, Kotlin, Compose, **GPL-3.0**, EPUB → audiolibro con motores TTS neuronales.

Lo verificado leyendo sus ficheros de build **y su código** (clon superficial en `%LOCALAPPDATA%\Temp\candela-git`, 2026-09-10):

| Dato | Valor ✅ |
|---|---|
| Estructura | **48 módulos** según su propia documentación; **49 `include(...)`** contados en su `settings.gradle.kts` |
| Stack **que declara candela** | Kotlin 2.4.10, AGP 9.4.0, KSP 2.3.11, Compose BOM 2026.08.00, Media3 1.11.0, Room 2.8.4, Hilt, JVM 17 → el stack **verificado para nosotros** es un poco más nuevo (§2 de `ARQUITECTURA.md`) |
| SDK | `minSdk = 26`, `targetSdk = 36` |
| Motor | `com.github.techempower-org:VoxSherpa-TTS:v2.10.0` **y** `com.github.k2-fsa:sherpa-onnx:1.13.4`, ambos por JitPack — coordenadas literales de su `core-playback/build.gradle.kts`. Dentro, las cuatro familias (`KokoroEngine`, `KittenEngine`, `SupertonicEngine`, Piper), **más** un motor de nube (`:source-azure`) y `SystemTtsEngine` |
| Comentario clave | *"We link the engines in-process to bypass Android's TextToSpeech framework path (its small AudioTrack buffer underruns between sentences on modest hardware)"* |

**Lo que cambia el encuadre: candela NO es un conversor de EPUB a audiolibro.** Es un lector con **~30 fuentes enchufables** (`:source-reddit`, `:source-arxiv`, `:source-wikipedia`, `:source-epub`, `:source-pdf`, `:source-ocr`, `:source-azure`…) montadas con un patrón *plugin* propio (`@SourcePlugin` + KSP → Hilt `@IntoSet`), más chat con LLM (`:core-llm`), sincronización (`:core-sync`), Wear OS (`:wear`) y *baseline profile*. **Sus 48 módulos son de la matriz de fuentes y de eso, no del audio.** Los que resuelven *nuestro* problema son seis: `:core-playback`, `:core-data`, `:core-ui`, `:source-epub`, `:source-pdf`, `:source-audiobook-writer`.

### Lo que su código nos ahorra aprender a golpes

Su reproductor (`EnginePlayer.kt`) es **un solo fichero de 340 KB**, subclase de `SimpleBasePlayer` de Media3, con un hilo productor sintetizando frases contra `AudioTrack` y un consumidor reproduciéndolas. Casi todo lo que hay ahí dentro existe porque algo sonó mal:

| Cicatriz | Número medido ✅ |
|---|---|
| Umbral de *underrun* antes de pausar y mostrar «cargando» | **7 000 ms** (empezó en 1 500, subió a 3 000, acabó en 7 000). Midieron **2,5 s de hueco** en un dispositivo real |
| Silencio entre frases que empalma la narración | **280 ms**, escalado por velocidad de reproducción y por un multiplicador de accesibilidad (TalkBack) |
| Instrumentación permanente del hueco real | `ChunkGapLogger`: `gap_ms = inicio[N+1] − fin[N]`, sólo con log verboso |
| Caché de audio (PCM crudo) por capítulo | Cuota por defecto **2 GB** (500 MB modo ligero), desalojo LRU por `mtime` |
| Tamaño real de un capítulo | **26 min de Piper-high ≈ 68 MB** → **≈157 MB/h**, que confirma el 158,8 MB/h con el que este plan prohibió WAV |
| Clave de la caché | **voz + velocidad + `CHUNKER_VERSION`**: si cambia el troceado de frases, la caché entera se invalida |
| Un capítulo «hecho» que sonaba a nada | Un render produjo silencio y se sirvió desde la caché: tuvieron que añadir detector de silencio (`PcmSilence`, issues #1128 y #1281) |

Y tres cosas que confirman decisiones de este plan, ahora con la factura al lado:

1. **El TTS del sistema se queda corto de verdad.** Su `SystemTtsEngine` documenta el fallo exacto que Q17 anticipó: si `synthesizeToFile` devuelve `null`, **la frase se salta en silencio** — hueco audible y texto perdido sin aviso.
2. **Ellos tampoco saben en qué carácter va la voz.** Su resaltador (`VoicePacedScroller`) **extrapola**: `carácter_proyectado = offset + ritmo_de_lectura × 350 ms`. Por eso este plan va **por frase con marcas de tiempo reales** (`startMs`/`endMs` en el *sidecar*): a granularidad de frase se puede saber, a la de carácter no.
3. **Su troceador es `java.text.BreakIterator`** con detección de escritura (issue #899: usaban el *locale* del dispositivo y partían mal el texto no latino). El nuestro es de reglas propias → **spike de la fase 1: comparar los dos contra el corpus real de 42 EPUB.**

Detalles que se copian sin coste (son ideas, no código):

- `docs/compose-gotchas.md`: su fichero de trampas de Compose, con formato **Trampa → Síntoma → Arreglo → Recibo (PR)**. Vale más que cualquier tutorial.
- Sus tests llevan **el número de issue y la hipótesis refutada** en el nombre (`isPlaying true is the whole gate — refutes the buffering-gap hypothesis`).
- Interruptor por fichero marcador (`pcm-cache-enabled` en `filesDir`) para activar funciones nuevas sin migración.
- Servicios en primer plano que usan: **`mediaPlayback`** (reproducción) y **`dataSync`** (su sincronización). **No usan `mediaProcessing` en ningún sitio**, y este plan sí lo eligió (`ARQUITECTURA.md` §13, riesgo 10). No es un error de ninguno: su exportación corre con la app abierta y así esquiva el tope de 6 h/24 h.

**Por qué no se copia:** es GPL-3, así que se puede *leer* (y se cita), no *copiar* sin liberar. Y su tamaño no es un objetivo: seis módulos resuelven este problema; los otros cuarenta y dos resuelven *su* producto.

✅ **Estudio cerrado el 2026-09-10. Hay dos fuentes y conviene no confundirlas:**

- El **informe del subagente** —632 líneas, **120 afirmaciones marcadas `[V]`** (leídas en el fichero citado) y 7 `[NV]` (no verificadas, con la ruta que se intentó)— está guardado en este repo: **[`docs/estudio-candela.md`](docs/estudio-candela.md)**. Es la referencia detallada: los 49 módulos uno a uno, el contrato de ficheros que necesita el motor, el esquema Room completo, la matemática de los capítulos M4B y siete subsecciones de trampas citadas literalmente.
- Mi **lectura propia del clon**, que produjo la tabla de arriba cuando creí que el informe se había perdido. Fue un error de lectura por mi parte, no del subagente.

**Correcciones que ese informe impone sobre lo que yo había escrito:**

| Yo había puesto | Lo verificado en su código |
|---|---|
| Coordenada `...VoxSherpa-TTS:engine-lib` | `com.github.techempower-org:VoxSherpa-TTS:v2.10.0` **+** `com.github.k2-fsa:sherpa-onnx:1.13.4` (JitPack). La mía no era una coordenada Gradle válida |
| Umbral de *underrun* de 7 000 ms | Es el umbral; el hueco **medido** fue **8 021 ms de mediana** y **19 601 ms** el peor caso, con RTF **0,285×** |
| «Sustituyen el pipeline por caché» | Además: *"No in-pipeline tuning closes the gap when synthesis \< playback rate"* → render a disco **y** `pause-buffer-resume` cuando el margen baja de 2 s, con cola de 8 trozos y `AudioTrack` al `minBufferSize` |
| «Su exportación esquiva `mediaProcessing`» | Exacto, y ahora sé cómo: `@HiltWorker CoroutineWorker` + `setForeground(..., FOREGROUND_SERVICE_TYPE_DATA_SYNC)`, con `requiresStorageNotLow` y `enqueueUniqueWork(..., KEEP)` |
| — | Su formato de export es **AAC-LC mono 64 kbps en MP4** (`MediaCodec` + `MediaMuxer`), no Opus: así los átomos de capítulos van en el mismo contenedor |
| — | Room: **15 entidades, 13 DAOs, `version = 19`, `exportSchema = true`**. El progreso se guarda **por `charOffset` + `paragraphIndex`**, no por milisegundos (su trampa #965: un offset obsoleto hace que la reproducción «salte hacia delante») |
| — | EPUB con `android.util.Xml` / `XmlPullParser` (**no Readium**); el PDF devuelve `null` si no hay capa de texto y **entonces** enruta a OCR (`PdfRenderer` → bitmap → ML Kit) |
| — | `EngineMutex @Singleton` porque el motor nativo es un *singleton* y WorkManager puede ser un segundo hilo entrando en JNI |
| — | En el export renderizan a **1.0×** aunque la velocidad del usuario sea otra (compromiso aceptado: si no, la caché se llena de velocidades) |
| — | Su `Mp4MetadataInjector` **anexa `udta` al final y crece el `size` de `moov`**: sólo es seguro si `moov` está al final, y si no **se salta en silencio** |

Queda sin leer (no hace falta todavía): el cuerpo completo de `EnginePlayer.kt`, las reglas exactas de `SentenceChunker`, `VoiceManager`, y 43 `.md` de su carpeta `docs/`.

**Acciones que salen de aquí:** (1) fase 1 — comparar `BreakIterator` con el segmentador propio contra los 42 EPUB; (2) fase 2 — comprobar en JitPack la coordenada corregida `com.github.techempower-org:VoxSherpa-TTS:v2.10.0` **antes** de pelear con el AAR oficial, y tenerla de plan B real; (3) fase 3 — **puerta de silencio**: un capítulo no se marca `DONE` si su audio es silencio; (4) fase 3 — clave de caché = voz + velocidad + versión del troceador; (5) fase 3 — decidir el M4B (v2): `mp4parser` o átomos a mano.

---

## 6.2 Otras implementaciones que existen (y qué vale de cada una)

✅ Verificado en el informe de arquitectura. **Ninguna** app de código abierto hace EPUB→M4B con capítulos **y** read-along por palabra. La más cercana (candela) llega hasta **la frase** — que es exactamente la granularidad que este plan eligió en Q14.

| Repo | Lenguaje | Licencia | TTS | Qué aporta |
|---|---|---|---|---|
| **candela** | Kotlin + Java | **GPL-3.0** | VoxSherpa-TTS sobre sherpa-onnx (4 familias) + TTS del sistema | La referencia más cercana: 48 módulos, caché de PCM, **exporta `.m4b` con marcadores por capítulo**, resalta **la frase** |
| **Voice** | Kotlin | **GPL-3.0** | No sintetiza | La referencia de **funciones**: capítulos, marcadores, temporizador de apagado, velocidad, Android Auto |
| **HayaiTTS** | Kotlin | **GPL-3.0** | *Es* un `TextToSpeechService` con sherpa-onnx | Prueba de que un motor neural se puede instalar como motor del sistema… **pero no llama nunca a `rangeStart()`**: sin rangos de texto |
| **OpenAudioBookify** | Kotlin | **BSD** ✅ | `synthesizeToFile()` a WAV (`utteranceId = "chunk_$i"`) | Pipeline por *chunks*: M4A 48 kbps, SAF de entrada **y** salida. **Licencia copiable** |
| **epub-tts-app** | Kotlin | **sin LICENSE** ⛔ | sherpa-onnx in-process | Caché LRU de 500 MB (idea reutilizable), pero ExoPlayer 1.2.0 (anticuado) y sin resaltado |
| **readium/kotlin-toolkit** | Kotlin | **BSD-3** ✅ | — | El motor de lectura: `Decoration API` para resaltar, **media overlays 📆 *planned*** (no implementados) |

**Lección para el portafolio:** no hay ninguna app que resuelva el read-along por palabra con TTS neural on-device sin un pase extra de alineación forzada. **No prometer palabra**: prometer frase, que es lo que el motor realmente da.

---

## 7. Fase 1 — corpus EPUB: extracción y segmentación

✅ Medido el **2026-09-11** contra el corpus real de **42 EPUB** de `C:/Users/Luis/Documents/ebooks`. El test de aceptación (`EpubCorpusTest`) está *gated* por `AUREA_EPUB_CORPUS`: sin la variable se salta y la suite sigue verde. Informe completo en `core/build/reports/corpus/epub-report.txt`.

| Dato | Valor medido ✅ |
|---|---|
| Libros | **42** (0 con fallo) |
| Cobertura por libro | **≥ 0.99** en todos; global **0.999940**; mínima **0.999742** (`19 - La Batalla de Calth.epub`, 181 capítulos) |
| Utterances (frases) | **416130** |
| Caracteres extraídos / fuente | **32343966 / 32345912** |
| BreakIterator (`Locale("es")`) | **398581** frases · **0** terminadas en abreviatura sospechosa |
| Segmentador propio | **404772** frases (+1,55 %) · **0** terminadas en abreviatura sospechosa |

**El hueco de cobertura no es texto perdido.** Por libro, `fuente − extraído` es exactamente `capítulos − 1`: los separadores entre documentos que el denominador añade al concatenar los `body().text()` del spine (`\n\n`, que la normalización reduce a un espacio) y que el numerador no cuenta al normalizar cada capítulo por separado. Es un artefacto de la métrica.

**Fallo real que destapó el corpus:** `XhtmlTextExtractor` ignoraba todo `<title>`, incluido el de un `<svg>` inline en el cuerpo (portadas con logo). Quitarlo de `SKIPPED_TAGS` recuperó 4 capítulos y 12 utterances y subió la cobertura de los libros 55–58 (p. ej. el 55: 0.999861 → 0.999942). El `<title>` del `<head>` no se recorre porque el walk empieza en `body()`.

La comparativa BI vs segmentador es informativa, sin aserción: el segmentador propio corta ~1,55 % más (diálogo con raya y comillas). Muestras para revisión humana en `epub-sample-1000.txt` y `epub-sample-per-book.txt` (~24 frases por libro).

### Spike EPUB — Readium vs jsoup (decidido el 2026-09-11)

| Candidato | Calidad / encaje | Líneas de código | Veredicto |
|---|---|---|---|
| `readium-shared` / `readium-streamer` 3.3.0 | Motor de lectura completo (BSD-3), pero su POM publica `packaging=aar` y depende de `kotlinx-coroutines-android`, `androidx.annotation` y `timber`: es una librería **Android** y no puede ser dependencia de `:core` (Kotlin/JVM puro). candela tampoco lo usa: parsea EPUB con `android.util.Xml` / `XmlPullParser` (`docs/estudio-candela.md` §6.1/§6.2) | — (descartado) | ❌ fuera de `:core` |
| **jsoup 1.23.2 + `java.util.zip`** (Maven Central, JAR puro) | Extracción propia: `EpubArchive` → `ContainerParser` → `OpfParser` → `TocParser`/`XhtmlTextExtractor` → `EpubReader`, con `DocumentBuilderFactory` endurecido (entidades externas y DTD desactivadas) para container, OPF y NCX | **536 LOC** de producción + **1387 LOC** de tests | ✅ **elegido** |

**Decisión:** pipeline propio. Calidad medida sobre el corpus: **42/42** libros, cobertura global **0.999940**, 0 frases vacías. Readium queda como opción **futura para la UI de lectura** (su Decoration API para el resaltado, fase 5), nunca para la extracción.

**Seam PDF (misma fecha).** `com.tom-roush:pdfbox-android:2.0.27.0` también es **AAR**, y Apache PDFBox usa `java.awt` en su ruta de extracción (**135 ficheros fuente** lo referencian): ninguno de los dos puede vivir en `:core`. Decisión: *seam* — contrato `PdfTextProvider` + armado `PdfBookBuilder` en `:core`; adaptador `PdfBoxTextProvider` con `pdfbox-android` en `:app`. Mismo patrón que candela (`docs/estudio-candela.md` §6.2). Verificado en emulador (`medium_phone`, API 36): **9/9 PDF**, 2006 páginas, 334 capítulos, 4510292 caracteres.

---

## 8. Fase 2 — voz en el dispositivo

✅ Integrada y medida el **2026-09-11/12**; **cerrada en el S23 el 2026-09-12/13** (§8.4). Las cifras de §8.2 son del emulador `medium_phone` (API 36, x86_64); las del dispositivo real están en §8.4.

### 8.1 Método

- **Motor:** AAR oficial de **sherpa-onnx v1.13.8** consumido por **JitPack** (`com.github.k2-fsa.sherpa-onnx:sherpa-onnx:v1.13.8`): **50.129.134 bytes**, idéntico byte a byte al asset `sherpa-onnx-1.13.8.aar` del release oficial (sha256 `633c2432…bd96`); contiene `classes.jar` con la API Kotlin (`com.k2fsa.sherpa.onnx.OfflineTts*`) y `jniLibs` de 4 ABIs (debug: arm64-v8a + x86_64; release: arm64-v8a). **No se vendoriza ningún binario en el repo**: se descartó la ruta «tarball → `jniLibs`» del plan original.
- **Voz:** la oficial `vits-piper-es_ES-davefx-medium.tar.bz2` (**67.184.952 B**): `es_ES-davefx-medium.onnx` (63.149.192 B) + `tokens.txt` + `espeak-ng-data/`. Provisión sin permisos: en el emulador, `adb push` al media dir propio (`/sdcard/Android/media/com.artur282.aurea/voices/`, se lee sin `EACCES`); en el S23, importación SAF desde la pantalla (offline; la app no añade `INTERNET`).
- **Reproducción:** `AudioTrack` propio (streaming, buffer de 4×`getMinBufferSize`) alimentado por un pipeline productor/consumidor con prefetch de la frase N+1; síntesis `OfflineTts` in-process, sin el `TextToSpeech` del sistema.

### 8.2 Medidas (emulador; S23 en §8.4)

| Medición | Valor | Matiz |
|---|---|---|
| RTF de síntesis, primer arranque | **1,026** | incluye el calentamiento (~21 s de construcción del motor) |
| RTF de síntesis en régimen | **0,179 / 0,145** (media sin calentamiento **0,162**) | 22050 Hz |
| Pipeline con 20 frases reales | `max_gap_ms = 0`, `underruns = 0` | pared 77.424 ms vs audio 74.887 ms (RTF extremo a extremo 1,034 por el arranque; **0,240 de síntesis** con calentamiento); prefetch **19/19**, la síntesis va 5,6–12,1 s por delante |
| Test de estrés (retraso artificial de síntesis) | `gap_ms = 1027–1136` con `underruns = 1` | con la fórmula antigua se habría reportado ≤ 50 ms (§8.3) |
| `stop()` con el escritor bloqueado en `AudioTrack.write` | responde en **5 ms** | no deja hilos vivos |
| Pantalla real (`PantallaVoz`, párrafo del Quijote con `:core`) | `frases=6 max_gap_ms=0 underruns=0` | construcción del motor ~21 s en emulador |
| APK debug | 149.011.402 B → **89.391.410 B** | solo arm64-v8a + x86_64; release arm64-v8a únicamente (no medido aún) |
| Tests | `:tts:test` **21** · `:app:testDebugUnitTest` **7** · `:tts:connectedDebugAndroidTest` **8** (0 skipped) · `:app:connectedDebugAndroidTest` **2** (0 skipped) | |

### 8.3 La lección de la métrica de huecos

La primera fórmula medía la espera de la **última** ventana de `poll` (≤ 50 ms) y descartaba las expiradas: una síntesis de 800 ms con el buffer ya seco se reportaba como ≤ 50 ms. El medidor nuevo (`GapMeter`, JVM puro) suma **todas** las ventanas de espera —ninguna se descarta— y les resta el audio que ya cubría el buffer al empezar a esperar; el exceso es silencio audible. La mutación que lo demuestra está en `GapMeterTest` (unit test): con la fórmula antigua el caso de 800 ms falla (`expected:<800> but was:<50>`) y con la nueva pasa. En el test de estrés instrumentado, la métrica corregida mide `gap_ms = 1027–1136` con `underruns = 1` (coincide con la señal autoritativa del `AudioTrack`), donde la antigua habría dicho ≤ 50 ms.

### 8.4 Medición en el S23 ✅ (cierra la fase 2)

SM-S911U (Samsung Galaxy S23), Android 16 (API 36), `arm64-v8a`; suite `:tts` **17/17**, 0 *skipped* (2026-09-12). Cifras de `logcat` y de los XML de la ola final:

| Medición (S23) | Valor |
|---|---|
| Pipeline de 20 frases reales | `max_gap_ms = 0`, `underruns = 0`, prefetch **19/19** (pared 75.232 ms vs audio 73.781 ms) |
| Arranque corto en frío (informativo) | RTF 1,144; hueco inicial 839 ms con **1** *underrun* |
| RTF de síntesis (3 frases) | **0,118** en frío (frase 1) · **0,111 / 0,117** (frases 2 y 3) |
| `VoiceReport` de la suite `:app` (final) | `TOTAL frases=10 audio_ms=87190 max_gap_ms=0 underruns=0` |

La escucha de Luis confirmó que la voz suena bien en el S23 (2026-09-12). El criterio de fase —**sin huecos > 250 ms**— queda cumplido con `max_gap_ms = 0` medido por log, no a oído.

---

## 9. Fases 3–6 — construcción y medidas (2026-09-12/13)

> Salvo donde se diga S23, las medidas son del emulador `medium_phone` (API 36). Los conteos JVM salen de `build/test-results` (2026-09-12) y los instrumentados, de los XML de `build/outputs/androidTest-results/connected/debug` en el S23.

### 9.1 Fase 3 — encoder, sidecar y conversión

| Medición | Valor ✅ |
|---|---|
| Opus 24 kbps, 3 min de voz real | **798.993 B en 180.149 ms = 15,97 MB/h** (~35,5 kbps efectivos; ~20 % de margen sobre 20 MB/h) |
| AAC-LC 40 kbps (fallback forzado) | **920.864 B en 180.149 ms = 18,40 MB/h** (~8 % de margen) |
| Validez del contenedor | `MediaExtractor`+`MediaCodec` decodifican, `MediaPlayer` reproduce; tono 440 Hz de ida y vuelta ±0,68 % (AAC ±2,33 %) |
| Remuestreo | 22050→48000 lineal en Kotlin puro (Opus no declara 22050); sin antialias, suficiente para voz |
| Sidecar vs audio real | 10 frases: `endMs` 89.276 ms vs duración decodificada 89.273 ms → **Δ = 3 ms** |
| Cancelación | sin audio, sin sidecar y sin `.part`; reconvertir sobre una pareja existente no la destruye |
| Suite `:tts` en el S23 | **17/17**, 0 *skipped* (incluye `AudioEncoderTest` y `ChapterConverterTest`) |

### 9.2 Fases 4–6 — suites y cobertura en el S23

| Suite (S23, 2026-09-12/13) | Tests | Fallos | Skipped |
|---|---|---|---|
| `:tts` | 17 | 0 | 0 |
| `:data` | 59 | 0 | 0 |
| `:app` | 69 | 0 | 0 |

`:data` cubre Room v2 y la migración v1→v2, DAOs (biblioteca, marcadores, voces, audios, desalojo LRU, sesiones) y DataStore. `:app` cubre importación y biblioteca, detalle/voces, conversión (worker + cola + cableado), reproductor y read-along, marcadores, PDF (`PdfBoxTextProvider`), efectos de audio, diccionario y cola global. JVM el mismo día: **479 tests** (`:core` 189 con 1 *skipped* de corpus, `:tts` 32, `:data` 48, `:app` 210), 0 fallos. La primera pasada de `:data` en el S23 registró 7 fallos (SQL `near "index"`, agrupación por fecha local y migración); la corrida final del mismo día quedó **59/59** — el informe de la primera pasada no se actualizó, el XML final es la evidencia.

### 9.3 Fase 6 — decisiones cerradas

- **M4B con capítulos: v2** (no implementado). `MediaMuxer` no tiene API de capítulos; la vía futura es mp4parser 1.9.56 o escribir los átomos `chpl` a mano (como candela). Media3 1.11.0 ya sabe leerlos.
- **Saltar silencios:** `ExoPlayer.setSkipSilenceEnabled` sobre el `SilenceSkippingAudioProcessor` que ya trae la cadena por defecto de Media3 1.11.0.
- **EQ/BassBoost:** `android.media.audiofx` sobre la sesión propia, todo bajo `runCatching`; dispositivo sin soporte → controles deshabilitados con aviso, reproducción intacta.
- **Caché:** LRU con límite por defecto **4 GB**, anclado/marcadores/en reproducción protegidos; `JobState.EVICTED` es aditivo (persistido por nombre, sin migración v2→v3).
- **Diccionario global:** se aplica en la **próxima conversión**, no retroactivamente.

### 9.4 Pendiente de medición ⚠️

- **`07 - Legion.epub` completo (36 capítulos)** desde la app en el S23: tiempo total, audio continuo, interrupción a mitad y reanudación.
- **30 minutos de escucha con la pantalla apagada** y verificación de que la frase resaltada coincide (±300 ms).

---

## 10. Lo aprendido del prototipo eliminado (Q13)

Luis **ya construyó esto una vez, en Flutter** (8-sep-2026, log de 654 mensajes, título "Flutter Audiobook Plan") y lo **eliminó**. No se reconstruye el código; sí se conservan las conclusiones, porque costaron tiempo real.

**Lo que funcionó y se mantiene en Kotlin:**

| Idea probada | Dónde entra |
|---|---|
| Estructura `sections → utterances` (frases), no párrafos | Es el modelo central del read-along (`Chapter → Utterance`) |
| Progreso **por frase** | `Progress` en Room + `progress` por índice de frase |
| Motor Piper, voz `es_ES-davefx-medium` | Voz por defecto del catálogo |
| Modelo como tres piezas (`model.onnx` + `tokens.txt` + `espeak-ng-data`) | §6.3 de `ARQUITECTURA.md` |
| Kokoro no sirve para español (solo chino e inglés) | Confirmado y descartado |

**Lo que falló y por qué aquí no reaparece:**

| Fallo en Flutter | Causa raíz | Situación en Kotlin |
|---|---|---|
| `pdf_text` no compila con AGP 8+ | plugin Dart abandonado, sin `namespace` | `pdfbox-android` es Java real en Maven Central ✅ |
| `jcenter` muerto | repositorio desaparecido | Maven Central ✅ |
| Infierno de dependencias (`epubx` vs `pdfrx_engine` vs `image ^4`) | ecosistema Dart fragmentado | Readium 3.3.0 ✅ o Jsoup |
| `sherpa_onnx` en Windows: choque de ONNX Runtime → **audio vacío** | binario de escritorio mal enlazado | En Android las `.so` vienen por ABI dentro del AAR: no hay ONNX Runtime global que choque |
| `"Failed to create offline tts"` | faltaba una de las tres piezas | **Sigue siendo el riesgo real** (§13.3 de `ARQUITECTURA.md`) |
| *"La reproducción se corta con la pantalla apagada"* (limitación reconocida del MVP con `audio_service`) | el plugin no sostiene la sesión de audio | `MediaSessionService` + `mediaPlayback` es el mecanismo que la plataforma tiene para eso |

---

## 11. Límites de este informe (honestidad)

Lo que **no** está verificado y por tanto no se usa como hecho:

- **Licencias de KittenTTS, Supertonic 3, readest y `piper1-gpl`**: sin confirmar.
- **Reseñas textuales de Play Store**: el extractor da 403 y el navegador headless no arrancó en la sesión del subagente. Las valoraciones que aparezcan en el informe de TTS vienen de *snippets*, no auditadas.
- **RTF en el S23**: ✅ medido (0,111–0,118 de síntesis; pipeline de 20 frases `max_gap_ms=0`, §8.4). Lo que sigue sin medir es el **tiempo total de conversión de un libro completo** (Legion, 36 capítulos): la aceptación está pendiente (§9.4).
- **Género de las voces**: no documentado en las fuentes. Se decide por catálogo y por red de seguridad del TTS del sistema (Q18 = elige tú).
- **`ncnn-android-piper`** (~1 GB de RAM medido en otro proyecto) no se ha evaluado: es una ruta distinta (ncnn) y no es la elegida.
- **El RTF citado de candela (0,285× realtime)**: el propio informe se contradice («14 h de cómputo para 4 h de audio» no cuadra con ese factor). **No se usa como hecho.**
- **Cifras de CPU, batería, throttling térmico y comportamiento en Doze del S23**: no medidas; las suites corrieron en el dispositivo, pero **la escucha de 30 min con la pantalla apagada sigue pendiente** (§9.4).
- **El límite de URIs con permiso persistente de SAF y las cuotas de *expedited jobs***: no verificados; en la práctica no se usa permiso persistible porque la copia es inmediata (§11 de `ARQUITECTURA.md`).
- **El muxer Ogg de Android**: ✅ resuelto: produce fichero válido y decodificable (emulador y S23, §9.1).
- **Priming/padding de AAC (API 26–28)**: documentado (±250 ms) pero no compensado; la ruta primaria Opus no lo sufre.
- **La app de referencia (candela)**: leídos sus ficheros de configuración y build; su **código interno** está en estudio (sección 6.1).

---

## 12. Fase 7 — fuentes online y almacenamiento público (2026-09-12/14)

✅ Verificado con peticiones reales (curl/HEAD) y con el código AOSP antes de implementar nada. Lo no verificado va marcado ⚠️.

> ⚠️ **2026-11-28 — buscador de libros online retirado.** A pedido del dueño se
> eliminaron del producto Gutenberg/Gutendex, `BookDownloader` y sus accesos de UI.
> La red queda solo para el catálogo manual de voces. Esta sección se conserva como
> evidencia histórica de la investigación; el hallazgo de MediaStore de §12.2 sigue
> vigente para el export de audio.

### 12.1 Gutenberg (Gutendex)

> **Histórico (retirado el 2026-11-28).** Sustituyó a Open Library/Internet Archive,
> retirados el 2026-09-13/14 al migrar la búsqueda online. La evidencia se conserva
> como histórico; el hallazgo de MediaStore de §12.2 sigue vigente.

| # | Hecho verificado | Evidencia |
|---|---|---|
| 1 | Catálogo `https://gutendex.com/books/`: JSON **sin API key** | `?languages=es` → 200, `count: 920` (re-verificado el 2026-09-14) |
| 2 | Filtros y orden | `search=`, `languages=` (ISO 639-1; chips es/en/fr/todos con **es por defecto**), `topic=`, `sort=popular\|ascending\|descending\|random`; `page=N` y `next` con la URL de la página siguiente (paginación «Cargar más») |
| 3 | URLs directas de formato en cada resultado | `formats`: `application/epub+zip` (lo único que se descarga e importa), `text/html`, `text/plain; charset=utf-8` |
| 4 | Fixture real del parser | Recorte de `?languages=es&search=quijote` (2026-09-13): «Don Quijote de la Mancha» id 2000 (3 temas, 45 678 descargas, EPUB/HTML/TXT), un Hamlet sin EPUB y el `next` de la página 2 (`GutendexJsonTest`) |
| 5 | Reanudación por `Range` (206) | GitHub release y HuggingFace CDN (voces): `Range: bytes=0-99` → 206/100 B; Archive.org también lo soportaba (histórico) |
| 6 | Migración | Cliente y parsers de Open Library **eliminados** (`OpenLibraryJson`, `ArchiveMetadataJson`, `OpenLibraryClient`, `PortadasOpenLibrary`) con sus tests; se conservan `DescargadorHttp`/`DescargadorHttpUrlConnection` (Range, `User-Agent`), `BookImporter`, `BibliotecaPublica`, `EspacioEnDisco`, `MensajeDeRed` y el ritmo de peticiones |

**Histórico (Open Library / Internet Archive, hasta el 2026-09-13).** Verificado entonces: `search.json` con `numFound 277`, ítems públicos descargables (EPUB/PDF/OCR) y de préstamo con 403; portadas en `covers.openlibrary.org`; límites de 1–3 req/s. Se dejó de usar porque Gutendex da la URL directa del EPUB sin resolver ediciones ni metadatos de terceros.

### 12.2 El hallazgo de MediaStore: `Audiobooks/` no admite EPUB/PDF

✅ **Código AOSP** (`MediaProvider.ensureFileColumns`, `android-10.0.0_r47` y master): para la colección `FILES`, los directorios primarios admitidos son **`[Download, Documents]`**; `Audiobooks` solo se permite en `AUDIO_MEDIA`. `RELATIVE_PATH` documenta que el contenido debe ir bajo un directorio primario relevante al tipo. `Environment.DIRECTORY_AUDIOBOOKS = "Audiobooks"` existe (SDK 37), pero **no** como carpeta de ficheros.

Consecuencia implementada: los EPUB/PDF descargados van a **`Download/Aurea/`** (`MediaStore.Downloads` + `IS_PENDING`), y «Guardar en…» (SAF `ACTION_CREATE_DOCUMENT`) permite elegir `Audiobooks/` a mano. El **audio** convertido sí se exporta a `Audiobooks/` con `MediaStore.Audio` + `IS_PENDING` (válido para audio).

### 12.3 Voces en línea (sherpa-onnx / Piper)

| # | Hecho verificado | Evidencia |
|---|---|---|
| 1 | Release `tts-models` de k2-fsa: 643 assets; **25 son `vits-piper-es*`** con tamaño exacto; el catálogo suma **27 voces ES** con los 2 `mls_*` que solo publica el mirror | API de GitHub; p. ej. `es_ES-davefx-medium` 67.184.952 B, `es_MX-claude-high` 67.207.890 B, `es_ES-mls_9972-low` 81.105.546 B (mirror) |
| 2 | Checksum publicado: asset trae `"digest": "sha256:…"`; descarga 302→200 con `Content-Length` | `carlfm-x_low` verificado byte a byte; `es-glados-medium` no publica digest → su sha256 se calculó del tarball |
| 3 | Estructura del `.tar.bz2`: raíz `vits-piper-<id>/` con `.onnx`, `tokens.txt`, `espeak-ng-data/` y `MODEL_CARD`; **sin `test_wavs/`** | `carlfm-x_low` (397 entradas, 26,5 MB) |
| 4 | Alternativa HuggingFace: `…/api/models/csukuangfj/vits-piper-<id>/tree/main?recursive=true` (399 entradas en una petición) y `resolve/main/<ruta>`; checksum `lfs.oid` | 200 |
| 5 | Muestras de audio en `rhasspy/piper-voices` (HuggingFace): `…/resolve/main/es/…/samples/speaker_<id>.mp3` | 200 `audio/mpeg` para davefx 191.084 B, sharvard 164.960 + 160.796 B, carlfm 126.081 B, mls_9972 140.085 B, mls_10246 120.357 B, daniela 139.548 B, ald 176.745 B, claude 189.537 B. **20 voces con muestra** (las variantes `fp16`/`int8` reutilizan la de su modelo base) y **7 sin** (`glados` ×4, `miro` ×3 → «sin vista previa»; ⚠️ `es_ES-miro-high` da 404 en el mirror) |
| 6 | commons-compress **1.28.0** en Maven Central (Apache-2.0) | `repo1.maven.org/maven2/org/apache/commons/commons-compress/1.28.0/` → 200; JAR 1.117.221 B. Suficiente para tar.bz2 (`xz` no se usa) |
| 7 | Metadatos curados | País/acento derivado del id (`es-AR`, `es-ES`, `es-MX`; `es-glados-medium` queda sin país) y género solo donde es evidente (daniela mujer; davefx/carlfm hombre; resto «sin dato»), probado en `VocesRemotasTest`/`MetadatosDeVozTest` |
| 8 | Filtro de la UI | Texto libre (nombre/idioma/id, sin acentos ni mayúsculas) + país + género, combinados con Y (`FiltroDeVocesTest`) |

### 12.4 Política de red y verificación

✅ **Auditoría de red (2026-09-13; migración a Gutendex incluida):** 0 llamadas en `:tts`, `:core`, `app/playback` y `app/conversion`; los únicos puntos con red en `:app` son `red/DescargadorHttpUrlConnection` (búsqueda/descarga de Gutenberg y voces) y el ExoPlayer de la muestra. Manifiesto: solo `INTERNET`, sin `ACCESS_NETWORK_STATE` ni telemetría. **La red solo existe en las descargas manuales; conversión y reproducción siguen 100 % offline.**

✅ **Últimas corridas documentadas (2026-09-13):** dispositivo S23 `:tts` **17/17** · `:data` **60/60** y, en la ola de captura de cierres, `:app` **104/104**, 0 *skipped*. JVM: `:data` **72** + `:app` **374** = **446** en la verificación del fix FGS, con `:core` **217** (1 *skipped* de corpus) y `:tts` **35** del mismo día (698 acumulados). El fix FGS se reprodujo y validó además con la clase aislada (RED→GREEN) y manual en el S23.

⚠️ **Posterior a ese cierre (Gutendex, 27 voces, captura externa de crashes):** sin re-ejecución en dispositivo (el dueño no tiene teléfono) y APK release sin reconstruir; los XML de JVM son anteriores a las fuentes de Gutendex, así que sus tests nuevos aún no tienen corrida registrada. Además, la corrida JVM diaria del rediseño UI (fase 8, 2026-09-14) arrastra **2 fallos preexistentes de `descargas/`/`gutendex/`** ⚠️ (documentados en `PLAN.md`, fase 8; ajenos al rediseño).

⚠️ **Pendiente de la fase 7:** aceptación manual de los cuatro flujos con el dueño (carpeta, Gutenberg, voces, lector), `07 - Legion.epub` completo y 30 min con la pantalla apagada. El `User-Agent` real del código es `Áurea/0.1 (Android; https://github.com/artur282)`.

## 12.4 Kokoro 82M reemplaza Piper (2026-11-28)

| Dato | Evidencia verificada |
| --- | --- |
| API disponible sin cambiar librería | `OfflineTtsKokoroModelConfig` presente en `classes.jar` del AAR `sherpa-onnx-v1.13.8.aar` (javap) |
| Licencia | `hexgrad/Kokoro-82M`: `license: apache-2.0` (API de Hugging Face); el LICENSE del tarball es Apache-2.0. `espeak-ng` sigue dentro del AAR, así que el repo permanece GPL-3.0 |
| Modelo elegido | `kokoro-int8-multi-lang-v1_0.tar.bz2` del release `tts-models`: 132.353.410 B, sha256 `72c347230107ef8a31098ec4d468a605244beef5f1ed00db97efa13518800653` (digest del asset, verificado por `sha256sum` local) |
| Contenido | `model.int8.onnx` (109 MB) + `voices.bin` (28 MB) + `tokens.txt` + `lexicon-*` + `espeak-ng-data/`; metadata `speaker_names` del ONNX: 54 hablantes, español `ef_dora`=28, `em_alex`=29, `em_santa`=53 |
| Descartado | `kokoro-int8-multi-lang-v1_1.tar.bz2`: 54 hablantes, **sin voces españolas** (solo 3 inglesas y chino); por eso se usa v1.0 |
| Configuración | Kokoro ≥ v1.0 exige `lang` o lexicon; el tarball no trae lexicon español, así que se pasa `lang="es"` con el `espeak-ng-data/` del paquete |
| Copia en disco | Las 3 voces comparten un solo paquete; los ids son `<paquete>:<sid>` y el catálogo por hablante es una vista del mismo directorio |

La tabla §3 y el §12.3 conservan la evidencia histórica de Piper: documentan por qué se eligió ese stack en las fases 2–7, no el estado actual.

## 12.5 Kokoro retirado y optimizaciones de conversión (2026-12-06)

| Dato | Evidencia |
| --- | --- |
| Decisión | Kokoro 82M fuera del catálogo, del motor y del soporte: 132 MB para 3 voces no compensaba. `TtsKind` y `KokoroSpanishVoices` eliminados; `TtsConfig` queda Piper-only |
| Catálogo | 7 paquetes Piper/VITS int8 (5 es-ES, 2 es-MX), 13,4–23,5 MB cada uno. Default de provisión: `vits-piper-es_ES-davefx-medium-int8` |
| Paquete Kokoro obsoleto | `voices.bin` marca el layout retirado: `VoiceFiles` lo rechaza (tratarlo como Piper crearía un motor VITS con pesos Kokoro) y la UI lo lista como incompleto |
| Paralelismo | `TtsEnginePool` con 2 motores (`numThreads = 1` cada uno); 1 motor en `isLowRamDevice`. VITS no escala con hilos intra-op |
| Medición | 8 capítulos, 413 s de audio, 52,3 s de pared: **RTF medio 0,143**, mejores 0,117–0,128, peores 0,192 (capítulos de 3–4 s, con costo fijo) |
| Desglose | Síntesis 202 s (suma de invocaciones; con 2 motores cada una es más lenta por contención de memoria), codificación **15,8 s**, construcción del motor 986 ms |
| Memoria | Pico nativo **1424 MB** con los dos motores vivos (antes 406 MB con uno). **Aceptado por decisión de producto (2026-12-06):** se prioriza el tiempo de conversión; el criterio viejo de ≤1,2 GB queda descartado y sólo se baja a N=1 en `isLowRamDevice` |
| Antes/después | Mismo libro y voz: RTF 0,181–0,192 (03:16) → 0,117–0,128 en capítulos largos (03:51); ≈1,5× |
| Pendiente | Prueba térmica de 20 min y decisión de la voz por defecto escuchando `carlfm-x_low` |
