# INVESTIGACIÓN — audilibros

> Todo lo que en este documento está marcado con ✅ se verificó contra una fuente real (URL, ruta de fichero o medición) el 2026-09-10. Lo marcado con ⚠️ es inferencia. Lo que no se pudo verificar se dice explícitamente en la sección **Límites de este informe**.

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

## 7. Lo aprendido del prototipo eliminado (Q13)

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

## 8. Límites de este informe (honestidad)

Lo que **no** está verificado y por tanto no se usa como hecho:

- **Licencias de KittenTTS, Supertonic 3, readest y `piper1-gpl`**: sin confirmar.
- **Reseñas textuales de Play Store**: el extractor da 403 y el navegador headless no arrancó en la sesión del subagente. Las valoraciones que aparezcan en el informe de TTS vienen de *snippets*, no auditadas.
- **RTF en el S23**: no medido. La referencia de 0,357 es una Raspberry Pi 4. Se medirá en la fase 2 y se anotará aquí.
- **Género de las voces**: no documentado en las fuentes. Se decide por catálogo y por red de seguridad del TTS del sistema (Q18 = elige tú).
- **`ncnn-android-piper`** (~1 GB de RAM medido en otro proyecto) no se ha evaluado: es una ruta distinta (ncnn) y no es la elegida.
- **El RTF citado de candela (0,285× realtime)**: el propio informe se contradice («14 h de cómputo para 4 h de audio» no cuadra con ese factor). **No se usa como hecho.**
- **Cifras de CPU, batería, throttling térmico y comportamiento en Doze del S23**: no medidas. Se miden en la fase 2.
- **El límite de URIs con permiso persistente de SAF y las cuotas de *expedited jobs***: no verificados.
- **El muxer Ogg de Android**: existe, pero **no se ha probado que produzca un fichero válido**. Es el riesgo nº 2 de la fase 3.
- **La app de referencia (candela)**: leídos sus ficheros de configuración y build; su **código interno** está en estudio (sección 6.1).
