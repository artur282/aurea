<!--
  Documento de referencia. NO es codigo del proyecto ni de candela: es el analisis
  del repo GPL-3.0 techempower-org/candela hecho para aprender de sus decisiones.
  Cada afirmacion lleva su etiqueta: [V] = leida en el fichero citado,
  [NV] = no verificado (con la ruta que se intento). Las rutas entre corchetes son
  del repo de candela, no de este repo.
  Fuente: clon superficial de github.com/techempower-org/candela (rama main).
  Producido: 2026-09-10. Como es analisis y no copia, no contamina la licencia GPL
  de este repo (que ya es GPL-3.0 de todos modos).
-->

# Informe técnico — Arquitectura de "candela" / "storyvox" (techempower-org/candela, GPL-3.0)

**Fecha:** 2026-09-10 · **Fuente:** clon superficial (`git clone --depth 1`) en `%LOCALAPPDATA%/Temp/candela-git` + descargas crudas de `raw.githubusercontent.com/techempower-org/candela/main/...`
**Método:** lectura directa de ficheros; cada afirmación lleva la ruta entre corchetes. Etiquetas: **[V]** = verificado leyendo el texto · **[I]** = inferencia mía · **[NV]** = no verificado / no encontrado (y ruta probada).

---

## 0. Alcance, límites y avisos de honestidad

1. **[V]** El repo tiene **49 líneas `include(...)`** en `settings.gradle.kts` (líneas 35–161), no 48: `grep -c '^include(' settings.gradle.kts` → 49. La cifra "48" del encargo no la he podido reproducir; puede que excluya `:app` (línea 35) o que se contara antes de añadir un módulo. No lo doy por resuelto.
2. **[V]** El nombre de proyecto es `rootProject.name = "storyvox"` [settings.gradle.kts:33], mientras el org/repo es `techempower-org/candela`. Marca y repo no coinciden.
3. **[V]** La documentación interna es extensa (hay **58 ficheros `.md`** bajo `docs/`, conteo de `search_files`, y 15 specs en `docs/superpowers/specs/`), lo que hace este repo inusualmente bien documentado para lo que suele verse. No he leído los 58; he leído los que cito.
4. **[V]** Varias afirmaciones del encargo **no las he podido verificar** y por tanto no las reproduzco como hechos: `espeak-ng-data` no aparece en el repo (0 coincidencias); `libs.versions.toml` no contiene `voxsherpa|sherpa|piper|kokoro|jitpack` — la dependencia del motor **no** se declara ahí, sino en `core-playback/build.gradle.kts` como coordenada literal.
5. **[I]** No he ejecutado build ni tests: no hay verificación de compilación en este informe.

---

## 1. MAPA DE MÓDULOS

**Fuente primaria [V]:** `settings.gradle.kts` líneas 35–161 (lista completa de `include`), contrastada con la tabla de módulos escrita por los autores en `docs/architecture.md` líneas 105–139.

### 1.1 Los 49 módulos (lista literal de `settings.gradle.kts`)

| Módulo | Línea | Propósito |
|---|---|---|
| `:app` | 35 | Raíz Hilt, `NavHost`, cableado de nivel superior. `StoryvoxApp`, `MainActivity`, `AppBindings` [docs/architecture.md:109] |
| `:wear` | 36 | Compañero Wear OS (**experimental**) [docs/architecture.md:139] |
| `:core-data` | 37 | Esquema Room, repositorios, contrato de fuentes. `FictionSource`, `ChapterRepository`, `SettingsRepositoryUi` [docs/architecture.md:111] |
| `:core-plugin-ksp` | 41 | Procesador de símbolos KSP que emite una factoría Hilt `@IntoSet` por cada `@SourcePlugin` → descubrimiento en arranque. Módulo Kotlin/JVM puro [docs/architecture.md:115] |
| `:core-llm` | 42 | Matriz de proveedores de chat IA: Claude directo, Anthropic Teams (OAuth), OpenAI, Vertex, Bedrock, Foundry, Ollama [docs/architecture.md:113] |
| `:core-playback` | 43 | **Motor de audio, gestión de voces, tracking de frases, productor multi-motor.** `EnginePlayer`, `EngineStreamingSource`, `PcmCache`, `VoiceManager`, `VoiceCatalog`, `SentenceTracker` [docs/architecture.md:112] |
| `:core-source-testkit` | 45 | **No aparece en la tabla de `docs/architecture.md`** [I] testkit para implementaciones de `FictionSource` |
| `:core-ui` | 46 | Tema "Library Nocturne", componentes compartidos. `LibraryNocturneTheme`, `BrassButton`, `BrassProgressTrack` [docs/architecture.md:114] |
| `:core-voice-testkit` | 49 | **No aparece en la tabla** [I] testkit de motores de voz |
| `:source-royalroad` | 50 | Fuente Royal Road (`FictionSource`) [docs/architecture.md:117] |
| `:source-github` | 51 | Repos de GitHub como ficción; `BookTomlParser`, `CommonmarkRenderer`, `DeviceFlowAuth` [docs/architecture.md:118] |
| `:source-mempalace` | 52 | Fuente LAN de solo lectura MemPalace (wings→colecciones, rooms→ficciones, drawers→capítulos) [docs/architecture.md:123] |
| `:source-azure` | 53 | **TTS remoto opcional** — Azure Cognitive Services HD vía SSML, BYOK, con fallback a voz local [docs/architecture.md:137, 199–201] |
| `:source-rss` | 54 | RSS/Atom; lista de feeds sugeridos desde `candela-feeds` [docs/architecture.md:119] |
| `:source-epub` | 55 | **EPUB local** vía Storage Access Framework + parser OPF. `EpubSource`, `EpubParser`, `EpubModels` [docs/architecture.md:120] |
| `:source-epub-writer` | 56 | **Exportación EPUB** (ficción descargada → `.epub` portátil). `EpubWriter`, `OpfBuilder` [docs/architecture.md:121] |
| `:source-audiobook-writer` | 59 | **Math pura de capítulos + cajas M4B** para el export "Make your own audiobook" (#1003). Ver §5 [core-playback/build.gradle.kts:59-63] |
| `:source-ocr` | 65 | **No aparece en la tabla de architecture.md** [I] reconocimiento óptico de caracteres (fallback de PDF escaneado) |
| `:source-pdf` | 69 | **No aparece en la tabla de architecture.md** [I] extracción de texto PDF + contrato de OCR de respaldo |
| `:source-outline` | 70 | Wiki autoalojada Outline (colecciones→ficciones, artículos→capítulos) [docs/architecture.md:122] |
| `:source-gutenberg` | 71 | Project Gutenberg (70.000+ libros de dominio público) [docs/architecture.md:124] |
| `:source-ao3` | 72 | Archive of Our Own (feeds por tag + EPUBs oficiales) [docs/architecture.md:125] |
| `:source-standard-ebooks` | 73 | Clásicos de dominio público curados [docs/architecture.md:126] |
| `:source-wikipedia` | 74 | Artículos de Wikipedia (capítulos por encabezado) [docs/architecture.md:127] |
| `:source-wikisource` | 75 | Wikisource con subpáginas `/Subpage` como capítulos [docs/architecture.md:127] |
| `:source-radio` | 79 | Radio Browser API + 5 emisoras curadas [docs/architecture.md:128] |
| `:source-librivox` | 85 | **No en la tabla** [I] audiolibros LibriVox (la tabla menciona "future LibriVox MP3s" en core-playback/build.gradle.kts:124) |
| `:source-notion` | 86 | Página o base de datos Notion [docs/architecture.md:129] |
| `:source-hackernews` | 87 | Hacker News top + Ask/Show con comentarios [docs/architecture.md:130] |
| `:source-google-drive` | 89 | **No en la tabla** [I] Drive como carpeta-biblioteca (`drive.file`), verificado como funcionalidad en `docs/faq.md:16-23` (#1496) |
| `:source-google-news` | 91 | **No en la tabla** [I] Google News |
| `:source-arxiv` | 92 | Abstracts de arXiv [docs/architecture.md:130] |
| `:source-plos` | 93 | Papers open-access de PLOS [docs/architecture.md:130] |
| `:source-primegaming` | 94 | **No en la tabla** [I] Prime Gaming (contenido/loot, presumiblemente texto) |
| `:source-discord` | 95 | Canales de Discord como ficción (mensajes→capítulos, bot token) [docs/architecture.md:131] |
| `:source-epic-free-games` | 99 | **No en la tabla** [I] Epic free games |
| `:source-telegram` | 104 | Telegram Bot API (v0.5.51, #462) [docs/architecture.md:132] |
| `:source-slack` | 110 | Slack Web API, bot token `xoxb-…`, **default OFF** en instalaciones nuevas [docs/architecture.md:134] |
| `:source-matrix` | 118 | Matrix Client-Server API (room→ficción, mensaje→capítulo) [docs/architecture.md:135] |
| `:source-readability` | 123 | **Catch-all Readability4J**, siempre activo, confianza 0.1: cualquier URL HTTP(S) no reclamada produce una ficción de un capítulo [docs/architecture.md:136] |
| `:source-reddit` | 126 | **No en la tabla** [I] Reddit |
| `:source-palace` | 132 | Palace Project (OPDS), primera fuente de préstamo bibliotecario; DRM LCP diferido [docs/architecture.md:133] |
| `:source-endless` | 138 | **No en la tabla** [I] presumible "Endless" (contenido largo) |
| `:source-bookshare` | 142 | **No en la tabla** [I] Bookshare (accesibilidad) |
| `:source-calendar` | 145 | **No en la tabla** [I] calendario como fuente de texto |
| `:source-handbook` | 149 | **No en la tabla** [I] "handbook"/manual interno o de empresa |
| `:core-sync` | 150 | Sincronización cross-device con InstantDB (biblioteca, follows, posiciones, bookmarks, overrides de pronunciación, secretos cifrados) [docs/architecture.md:116] |
| `:feature` | 151 | **UI Compose de todas las pantallas** (`LibraryScreen`, `BrowseScreen`, `ReaderScreen`, `SettingsScreen`, `VoiceLibraryScreen`, `ChatScreen`) [docs/architecture.md:110] |
| `:baselineprofile` | 161 | APK de test puro (`com.android.test`) que emite `baseline-prof.txt`. "Cold launch 6.7 s → 0.8 s on Tab A7 Lite" (#409 v0.5.46) [docs/architecture.md:138] |

**Observación [V/I]:** 15 de los 49 módulos **no figuran** en la tabla oficial de `docs/architecture.md:105-139`; incluidos los tres que más importan a este estudio (`:source-pdf`, `:source-ocr`, `:source-audiobook-writer`) y los dos testkits. **[I]** Es deriva de documentación, no una decisión de diseño: el `settings.gradle.kts` manda.

### 1.2 Mínimo indispensable para EPUB→audiolibro

**[V]** Lo que un clon de funcionalidad EPUB→audiolibro necesita de esa lista es: `:app`, `:feature` (o UI propia), `:core-data`, `:core-playback`, `:core-ui`, `:source-epub`, y opcionalmente `:source-pdf` + `:source-ocr` + `:source-audiobook-writer`. Es decir **6–9 de 49 (~15 %)**.

**Extras de producto (nada de esto es necesario para el objetivo):** `:core-llm` (chat IA), `:core-sync` (InstantDB), `:core-plugin-ksp` (KSP para autodescubrir 20+ fuentes), `:source-azure` (TTS en la nube), `:wear`, `:baselineprofile`, y **las ~28 fuentes `:source-*`** restantes (Reddit, Discord, Slack, Matrix, Telegram, Wikipedia, Gutenberg, Notion, radio, Hacker News, arXiv, PLOS, Prime Gaming, Epic, Calendar, Bookshare…). **[I]** Es un catálogo de fuentes de *ficción web serializada*, no un lector de libros: la mitad del repo existe porque el producto original agregaba contenido de internet.

### 1.3 Cómo se declaran los módulos y repositorios

- **[V]** `dependencyResolutionManagement { repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS) }` [settings.gradle.kts:15-16] — ningún módulo puede declarar sus propios repositorios.
- **[V]** Repos, en orden: `mavenLocal()` → `google()` → `mavenCentral()` → JitPack. Comentario literal [settings.gradle.kts:18-28], ver §2.
- **[V]** `pluginManagement` con `google` restringido por `includeGroupByRegex` a `com.android.*`, `com.google.*`, `androidx.*` [settings.gradle.kts:1-12].

---

## 2. MOTOR DE VOZ (sherpa-onnx / VoxSherpa-TTS in-process)

### 2.1 Por qué existe esta decisión — la cita central del repo

**[V] `settings.gradle.kts:25-28`:**

> "JitPack hosts the techempower-org/VoxSherpa-TTS :engine-lib AAR. We link the engines **in-process to bypass Android's TextToSpeech framework path (its small AudioTrack buffer underruns between sentences on modest hardware, which is the gappy-playback problem v0.4.0 fixes)**."

**[V] `settings.gradle.kts:18-21`:**

> "mavenLocal hosts the engine-lib AAR during local development (`./gradlew :engine-lib:publishToMavenLocal` in the VoxSherpa fork). Resolved before JitPack so we can iterate without waiting for JitPack's GitHub→build sync each tag bump."

**[V] `docs/architecture.md:195`:**

> "We bypass Android's `TextToSpeech` framework entirely, manage our own `AudioTrack` with a fat buffer, and pipeline next-sentence generation against current playback. **No second APK, no install gate, no engine-binding handshake** — synthesis runs in Candela's own process."

### 2.2 Coordenadas exactas (dónde están declaradas)

**[V] `core-playback/build.gradle.kts`:**
```
117: implementation("com.github.techempower-org:VoxSherpa-TTS:v2.10.0")
118: implementation("com.github.k2-fsa:sherpa-onnx:1.13.4")
121: implementation(libs.androidx.media3.session)
122: implementation(libs.androidx.media3.common)
```
- **[V]** El comentario dice que el AAR `:engine-lib` "brings KokoroEngine/VoiceEngine/Sonic into our process and **pulls sherpa-onnx (the actual ML inference) as a transitive dep**" [:76-78], y que JitPack "publishes our fork's `engine-lib` Gradle module as the single-module path `com.github.realm-watch:VoxSherpa-TTS:vX.Y.Z`" [:81-84] — con traspaso de propiedad del coordinate `jphein` → `realm-watch` el 2026-05-13: *"JitPack treats the username as part of the coordinate, so the new path is canonical"* [:85-88].
- **Trampa verificada:** la fila real usa el org `techempower-org`, mientras los comentarios de arriba siguen nombrando `realm-watch`/`jphein` [:82 vs :117]. **[I]** El comentario quedó desactualizado tras el traslado al org; el coordinate efectivo es el de la línea 117.
- **[I]** No hay AAR en `libs.versions.toml` (0 coincidencias de `voxsherpa|sherpa|piper|kokoro|jitpack`): la versión del motor se fija **en el módulo que lo usa**, no en el catálogo central.

### 2.3 Seam de motores enchufables (Piper / Kokoro / KittenTTS / Supertonic / Azure)

- **[V] `docs/architecture.md:151-153`:** *"Same shape, applied to voice engines. The four in-process neural families (Piper, Kokoro, KittenTTS, Supertonic) and the optional Azure HD cloud backend each implement a `VoiceEnginePlugin` in `:core-playback`, annotated `@VoicePlugin(engineId)` — KSP generates the Hilt bindings, mirroring the `@SourcePlugin` pattern (**the device's built-in System TTS is wired the same way as a zero-download fallback**). `EnginePlayer` routes synthesis to whichever engine the currently-selected voice belongs to, with **offline fallback to a local voice if Azure errors or the network drops mid-chapter**."*
- **[V] `core-playback/.../playback/voice/VoiceEnginePlugin.kt`** existe (6,8 KB) y expone al menos `modelSpec`, `loadModel`, `generateAudioPCM` — citados literalmente desde `ModelSpec.kt:8` (*"Built by [VoiceEnginePlugin.modelSpec], consumed by [VoiceEnginePlugin.loadModel]"*) y `ModelSpec.kt:17`.
- **[V] `core-playback/build.gradle.kts:91-108`** documenta los *static knobs* que la app escribe en las clases del motor antes de instanciarlo: `VoiceEngine.sonicQuality` / `KokoroEngine.sonicQuality` (v2.7.13, #193), `VoiceEngine.voiceLexicon` / `KokoroEngine.voiceLexicon` (rutas `.lexicon` separadas por comas → `OfflineTts{Vits,Kokoro}ModelConfig.setLexicon()` para overrides IPA, #197) y `KokoroEngine.phonemizerLang` (forzar idioma del fonemizador, #198; *"Ignored by VoiceEngine (Piper auto-derives language from voice metadata)"*). *"Both are read at engine construction time, so a flip from Settings requires the next voice load — Storyvox forces this by calling `VoiceEngineQualityBridge.applyLexicon/applyLang` BEFORE the engine instantiates for the new voice on switch"* [:105-108].
- **[V]** Clases del AAR importadas en código: `com.CodeBySonu.VoxSherpa.KittenEngine`, `KokoroEngine`, `SupertonicEngine`, `VoiceEngine` [EnginePlayer.kt:18-19; ChapterRenderJob.kt:14-17].
- **[V] `core-playback/build.gradle.kts:109-115`:** KittenTTS es *"third in-process voice family wrapping sherpa-onnx's `OfflineTtsKittenModelConfig` path. Smallest tier: ~25 MB fp16 nano model, 8 voices, 24 kHz, Apache-2.0. Structural twin of KokoroEngine (multi-speaker shared model + speaker index, public no-arg ctor for Tier 3 parallelism, XNNPACK→CPU fallback)."*

### 2.4 Qué necesita el motor en disco (contrato de ficheros)

**[V] `core-playback/.../playback/voice/ModelSpec.kt` (fichero completo, 43 líneas):**
```kotlin
sealed interface ModelSpec {
    data class OnnxWithTokens(val onnx: File, val tokens: File) : ModelSpec            // Piper
    data class OnnxTokensVoices(val onnx: File, val tokens: File,
                                val voices: File, val speakerId: Int? = null) : ModelSpec  // Kokoro/Kitten
    data class SharedDir(val dir: File, val speakerId: Int? = null) : ModelSpec        // Supertonic
    data object None : ModelSpec                                                       // nube/framework
    companion object {
        internal const val MODEL_FILE = "model.onnx"
        internal const val TOKENS_FILE = "tokens.txt"
        internal const val VOICES_BIN_FILE = "voices.bin"
        internal const val ERR_LOAD_NULL = "Error: load returned null"
    }
}
```
- **[V]** El `speakerId` se aplica **antes** del `loadModel` nativo: `ModelSpec.kt:13-17` explica que *"the old `when` arms called `setActiveSpeakerId` ahead of `loadModel`, so the spec carries it to keep that load-time assert byte-equivalent (synth-time re-assertion per #1263 lives in `VoiceEnginePlugin.generateAudioPCM` regardless)"*. → **Doble afirmación del speaker: en load y en cada síntesis** (bug #1263).
- **[V] Dónde viven los modelos:** `context.filesDir/voices/{id}/` — *"OkHttp + okio power VoiceManager's voice-model downloads, with redirect-following + streaming writes into `context.filesDir/voices/{id}/`"* [core-playback/build.gradle.kts:69-70]. Origen: *"Voice model weights are downloaded on demand by `VoiceManager` from the `voices-v2` GitHub release"* [docs/architecture.md:197].
- **[V] `ERR_LOAD_NULL`** documenta la rareza de la API nativa: *"Legacy vendor-engine contract: a null return from the native `loadModel` is reported as this error string"* [ModelSpec.kt:39-41].
- **[NV]** No he verificado en el repo la presencia de `espeak-ng-data` (0 coincidencias) ni la llamada directa a `OfflineTts`/`OfflineTtsConfig` desde Kotlin: los únicos textos con `OfflineTts*` que he visto son comentarios (`OfflineTts{Vits,Kokoro}ModelConfig.setLexicon()`, `OfflineTtsKittenModelConfig`). **[I]** El fonemizador espeak-ng y la API `OfflineTts` quedan **dentro del AAR/JNI**, no en el código de la app. Rutas probadas: grep repo-wide `espeak` (12 coincidencias, ninguna con datos de modelo), `espeak-ng-data` (0), `OfflineTts` (solo comentarios).

---

## 3. PIPELINE DE AUDIO SIN HUECOS ENTRE FRASES

### 3.1 El diagnóstico del problema (cita literal, con números medidos)

**[V] `core-playback/.../tts/EnginePlayer.kt:101-127`** (docstring de la clase):

> "In-process Media3 `Player` that bypasses Android's `TextToSpeech` framework. Talks directly to VoxSherpa's `VoiceEngine` (via the engine-lib AAR pulled from JitPack) and manages its own `AudioTrack` with a **fat ~2-second buffer**.
> **Why this exists:** the framework path's `audioAvailable()` chunks land in an AudioTrack whose buffer is sized by the framework — typically small enough that on modest hardware (Galaxy Tab A7 Lite) Piper inference for the next sentence can't finish before the current sentence's buffer drains, producing **an audible silence between every sentence**. With our own AudioTrack we set a buffer big enough that audio of N keeps playing while we generate N+1 on a worker thread. Seek/pause/skip become AudioTrack operations.
> **Producer/consumer model:**
>  - **Producer** (`generationJob`): walks the sentence list from `currentSentenceIndex`, calls `VoiceEngine.generateAudioPCM` for each, pushes the resulting PCM `byte[]` onto `pcmQueue` together with the sentence range. **Blocks on `LinkedBlockingQueue.put` if the queue is full (back-pressure).**
>  - **Consumer** (`consumerThread`): pulls from `pcmQueue`, writes PCM to the AudioTrack via `AudioTrack.write` (blocking write — returns when the AudioTrack accepts the bytes). **Before writing, fires a `scope.launch` to Main that surfaces the new sentence range to the UI.**
> **Pause/seek tear down the AudioTrack and re-create on resume; cheaper than trying to keep state coherent across a `pause()` call.**"

**[V] `docs/architecture.md:157-181`** — diagrama del pipeline del autor:
```
sentences ──► VoiceEngine (Piper / Kokoro / KittenTTS / Supertonic inference)
              └► Producer (tts.synthesize) — prefetch queue — 8 PCM chunks
                 └► PcmCache appender (opcional: disco; PCM bytes + sentence index)
                    └► URGENT_AUDIO (consumer thread) → AudioTrack → SentenceTrack
```
y la afirmación clave [:157]: *"`EnginePlayer` is a Media3 `SimpleBasePlayer` subclass that exposes a standard player surface to MediaSession (lock-screen art, BT transport, headphone media buttons) while internally pipelining sentence synthesis against AudioTrack writes."* **[V]** confirmado en código: `import androidx.media3.common.SimpleBasePlayer` [EnginePlayer.kt:16].

### 3.2 La admisión de que el pipeline *no basta* (el hallazgo más valioso)

**[V] `docs/superpowers/specs/2026-05-07-pcm-cache-design.md:8-27`** — mediciones reales en Galaxy Tab A7 Lite (Helio P22T, 3 GB) con Piper-high "cori":

| métrica | valor |
|---|---|
| chunks capturados | 20 (Sky Pride Ch.1, frases 8-28) |
| audio sintetizado | 45520 ms |
| tiempo real invertido | 159820 ms |
| realtime factor | **0.285×** |
| hueco audible inter-chunk (mediana) | **8021 ms** |
| hueco audible inter-chunk (máx) | **19601 ms** |

> "The current streaming pipeline (producer/consumer with **8-slot prefetch queue**, dedicated `URGENT_AUDIO` consumer thread, **AudioTrack at minBufferSize**) has a one-time grace at chapter start (queue + AudioTrack hardware buffer ≈ **10-30 s of cushion**), then **steady-state underrun is unavoidable**. **No in-pipeline tuning closes the gap when synthesis < playback rate.**"

**Tensión documental que hay que conocer [V/I]:** el docstring de `EnginePlayer.kt:104` dice "fat ~2-second buffer", mientras esta spec describe la vía de streaming con "AudioTrack at minBufferSize" y un colchón inicial de 10-30 s. **[I]** No son contradictorios si "minBufferSize" se refiere al *hardware buffer* del track (que Android no permite inflar) y los "~2 s" al buffer de aplicación alimentado por la cola de 8 chunks; pero el repo **no lo aclara** y yo no he podido leer `createAudioTrack()` completo en esta sesión. Rutas probadas: `EnginePlayer.kt` (offsets 4240-4305; grep `AudioTrack` → 40 coincidencias con números de línea).

### 3.3 La solución que adoptaron: render-to-disk + fallback con "pause-buffer-resume"

**[V] spec:31-41:**
> "**Solution: render to disk, stream from disk.** Move synthesis off the playback hot path. Render each chapter's PCM to a cache file with a **sentence-offset sidecar index**. Playback streams from the cache file rather than from live engine output. **When the cache exists and is complete, playback is gapless on any device because no inference runs in the playback thread.**
> Streaming synthesis remains as fallback for first-ever chapter plays (cache miss); the streaming path adds a **"buffering" UI state instead of emitting silence on underrun**."

**[V] spec:47** — primera reproducción: *"Streams via current pipeline, with **pause-buffer-resume** when head-room < 2 s. Cache renders in background as a side-effect of playback (each generated PCM byte appended to cache file)."* y **spec:401**: *"Pipeline **pauses `audioTrack.play()` instead of emitting silence on underrun**. PlaybackState gains `buffering: Boolean`."*

**[V] spec:384** — el ritmo lo marca el hardware, no un timer: *"Cache consumer paces via `track.write()` exactly like streaming consumer. **AudioTrack hardware buffer (~2-3 s) regulates the rate.** UI updates fire at sentence transitions, same code path."*

### 3.4 Detalles verificados del diseño anti-hueco

- **[V] Gap aceptado entre frases al renderizar a fichero:** `SENTENCE_GAP_MS = 280` con el comentario *"Inter-sentence gap so narration doesn't run together"* [core-playback/.../audiobook/AudiobookSynthesizer.kt:157-158].
- **[V]** Existe utilidad de pausa final por frase: `trailingPauseMs` en `.../playback/tts/source/EngineStreamingSource.kt` (13 coincidencias; importada por `ChapterRenderJob.kt:26`).
- **[V]** Existe un logger de huecos: `.../playback/tts/ChunkGapLogger.kt` (6,0 KB).
- **[V]** Prioridad de hilo: el productor se fija a `URGENT_AUDIO` — *"The producer thread itself is pinned to `URGENT_AUDIO` priority so it doesn't get descheduled by background work mid-chapter"* [docs/architecture.md:189]; y la spec lista "*dedicated URGENT_AUDIO consumer thread*" [spec:24]. En código: 192 coincidencias de `URGENT_AUDIO|setThreadPriority` en `EnginePlayer.kt`.
- **[V] Tier 3 multi-motor (v0.4.78+, `docs/architecture.md:187-189`):** *"the producer can run **1–8 VoxSherpa engine instances side-by-side**, each with its own thread pool. The sentence chunker hands work to a **round-robin engine queue** so the next sentence's chunks are already rendering before the current one finishes streaming to AudioTrack. Twin sliders in **Settings → Performance** let you tune Engines × Threads/engine for your CPU."*
- **[V] Audio para "recap" tiene su propio AudioTrack independiente** [EnginePlayer.kt:1579-1583].
- **[V] CONTENT_TYPE_MUSIC, no _SPEECH:** comentario en `EnginePlayer.kt:1648-1652` — *"CONTENT_TYPE_MUSIC, not _SPEECH — see `createAudioTrack()`. Mirrors the AudioTrack-level fix; otherwise the [framework] can apply speech-DSP independently of the AudioTrack."* → **la DSP de voz del dispositivo degrada el audio neuronal; la evitan declarando música.**
- **[V] Reproducción vs pausa:** *"AudioTrack (track.pause()) and sleeps until the flag clears. The pattern: **rebuilding the AudioTrack on every pause→resume cost ~1-3 s**"* [EnginePlayer.kt:1431-1435] → pausan el track en vez de recrearlo, salvo en seek (que sí lo tira y recrea, [:125-126]).
- **[V]** Media3 se usa para **session + player base classes** y para ExoPlayer en streams HTTP: *"Audio-stream backend category. ExoPlayer handles HTTP audio URLs (KVMR's AAC stream, future LibriVox MP3s, etc.)"* [core-playback/build.gradle.kts:120-124].

---

## 4. CONVERSIÓN LARGA EN BACKGROUND

### 4.1 Dos trabajos largos distintos (no confundirlos)

**[V]** El repo tiene **dos** pipelines de trabajo largo, con el mismo patrón:

1. **`ChapterRenderJob`** (`:core-playback`) — pre-render de PCM de **un capítulo** al caché de reproducción. [core-playback/.../playback/cache/ChapterRenderJob.kt]
2. **`AudiobookExportJob`** (`:core-playback`) — render + encode de una **ficción completa a fichero `.m4b` compartible**. [core-playback/.../playback/audiobook/AudiobookExportJob.kt, AudiobookExportScheduler.kt]

### 4.2 `ChapterRenderJob` — verificado, con la lista de trampas del propio autor

**[V] `ChapterRenderJob.kt:34-81`** (docstring, cito lo esencial):

> "Background WorkManager job that renders one chapter's PCM into the cache. Triggered by `PcmRenderScheduler.scheduleRender` from `PrerenderTriggers`' lifecycle hooks (library-add, chapter natural-end +2, fullPrerender flow flips).
> **Lifecycle:** 1. Re-read chapter text + active voice at run-time. Voice may have changed between schedule-time and run-time — recompute the cache key with the CURRENT voice. 2. If the cache is already complete for the recomputed key, skip. 3. **Skip Azure voices entirely — BYOK rate limits + cloud round-trips make unsupervised background renders risky.** 4. **`setForeground` for the duration — render can take 30+ minutes on Piper-high + Tab A7 Lite.** 5. Acquire `EngineMutex.mutex` around `loadModel` + every `generateAudioPCM` call. EnginePlayer.loadAndPlay also takes this mutex; **serialization is at sentence granularity so foreground playback can interleave between worker sentences.** 6. Loop sentences: generate PCM → `PcmAppender.appendSentence`. 7. On completion finalize the appender + run `evictToQuota`. 8. **On worker cancellation** (user removed fiction, voice changed…) **abandon the appender so partial files don't lie around.**
> **Speed/pitch quantization:** PR-F's first cut renders at **1.0× / 1.0× regardless of the user's persisted default**. A user who plays at 1.5× will hit a cache miss and the streaming path will tee a **SECOND cache file at 1.5×**. Disk usage grows linearly in distinct speed knobs the user explores; **spec accepts this trade-off** (open question 1 in the plan).
> **Pronunciation dict snapshot: empty dict at worker time** so the key is stable across schedule→run windows.
> **Retry semantics:** chapter-body-not-yet-downloaded triggers `Result.retry` (ChapterDownloadWorker may still be running); **model-load-failure and OOM trigger retry with the scheduler's exponential backoff (5-minute base)**. Worker cancellation (`isStopped == true`) returns `Result.failure` without retry — the cancel was deliberate."

**[V]** Implementación: `@HiltWorker` + `CoroutineWorker` [ChapterRenderJob.kt:82-94]; `doWork()` devuelve `Result.retry()` si el texto no está [106-110]; **salta capítulos que son stream de audio** (`chapter.audioUrl != null` → `Result.success()`, #373) [112-117]; salta texto vacío [118-121]; usa `VoiceEngineRegistry` en vez de un `when` por motor (#1372) [91-93].

### 4.3 `AudiobookExportJob` — WorkManager con foreground service y progreso

**[V] `AudiobookExportJob.kt:18-40`:**
> "Background WorkManager job that renders + encodes a fiction into a chaptered `.m4b` (issue #1003). **Mirrors `ChapterRenderJob`'s foreground-service shape but produces a *shareable file* rather than a playback cache entry.**
> **Progress:** publishes a 0..1 fraction via `setProgress` so the launching UI can render a determinate bar, and updates the foreground notification text. On success, the output `Data` carries the **absolute path + FileProvider-able filename + chapter count**.
> **Resumability: a render that's interrupted (process death, user cancel) simply re-runs from the start on retry — synthesis is deterministic and the partial cache-dir file is overwritten. We don't checkpoint mid-encode; the common case (a pasted article, a handful of chapters) completes in seconds to a couple of minutes.**"

**Tipo de foreground service [V] `AudiobookExportJob.kt:111-119`:**
```kotlin
return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
    ForegroundInfo(NOTIFICATION_ID, notif, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)
} else { ForegroundInfo(NOTIFICATION_ID, notif) }
```
→ **`dataSync`, no `mediaProcessing`**, con rama por versión para API < 34. Canal de notificación `audiobook-export-channel`, `IMPORTANCE_LOW`, `setOngoing(true)`, `setProgress(100, pct, progress <= 0f)` (indeterminada mientras no hay progreso) [92-110]. Notificación ID `5043` [138].

**Cancelación/reintento y la trampa del JNI [V] `AudiobookExportJob.kt:75-86`:**
```kotlin
} catch (uns: AudiobookSynthesizer.UnsupportedVoiceException) {
    // Not retryable — the voice choice is wrong, retrying won't fix it.
    Result.failure(errorData(uns.message ?: "Unsupported voice"))
} catch (@Suppress("TooGenericExceptionCaught") t: Throwable) {
    // Top of the worker's execution tree: any escape marks the work crashed.
    // The native VoxSherpa layer can raise Error subtypes
    // (UnsatisfiedLinkError, OOM) a narrow catch would miss, so we
    // convert *everything* into a Failed status the UI can show.
```
→ **El código nativo lanza `Error`, no `Exception`; hay que capturar `Throwable`.**

**Programación y estado [V] `AudiobookExportScheduler.kt` (113 líneas):**
- `Constraints.Builder().setRequiresStorageNotLow(true)` [:52-54] — **no** pide batería ni red.
- `enqueueUniqueWork(name, ExistingWorkPolicy.KEEP, request)` con `uniqueName = "audiobook-export-$fictionId"` [:66, 111] — *"one export per fiction in flight (KEEP), so a double-tap doesn't kick off two encodes"* [:38-39].
- `AudiobookExportStatus` sellado: `Idle | Running(progress) | Succeeded(filePath, fileName, chapterCount, warnings) | Failed(message)` [:21-31]; `CANCELLED → Idle` [:100]. Se expone con `workManager.getWorkInfosForUniqueWorkFlow(...)` [:72] para que `:feature` no importe `androidx.work` [:35-36].
- **Nota [V]:** la salida lleva `warnings: List<String>` [:28, 90-91] — **el encoder puede terminar con éxito y avisos** (ver §5.3 y §9).

---

## 5. CAPÍTULOS Y M4B

### 5.1 Dónde vive ("pure JVM" separado de Android)

**[V] `core-playback/build.gradle.kts:59-63`:**
> "Issue #1003 — **pure chapterizer + M4B chapter/metadata box math** for the 'Make your own audiobook' export. **The Android encode + mux + the `ExportFictionToAudiobookUseCase` live here** (we already carry the VoxSherpa engines + WorkManager); **this leaf module supplies the testable pieces.**"

→ Módulo `:source-audiobook-writer` con 11 ficheros `.kt` (conteo). El encode/mux NO está en el módulo puro: está en `:core-playback/playback/audiobook/` (6 `.kt`).

### 5.2 `Chapterizer` — heurística de capitulación (fichero completo leído)

**[V] `source-audiobook-writer/.../writer/Chapterizer.kt:3-22`:**
> "Splits a blob of pasted / imported plain text into chapters for the **"Make your own audiobook"** flow (issue #1003).
> The split heuristic, in priority order:
>  1. **Explicit chapter headings** — lines like `Chapter 1`, `CHAPTER IV`, `Chapter One:`, `Part 2`, or a bare `# Markdown heading`. When at least two such headings are found, each heading opens a new chapter and the heading line becomes that chapter's title.
>  2. **Form-feed / horizontal-rule breaks** — a line that's only `---`, `***`, `===`, or a **literal form-feed (`\f`, common in `.txt` exports from PDFs)** splits chapters. Titles fall back to "Chapter N".
>  3. **Fallback: one chapter.** Short pastes (a single article, a poem) become a single chapter titled after the book.
> This is deliberately a **pure function over a `String` so it unit-tests without Android**. The UI lets the user edit the result before rendering (manual-edit affordance per the issue), so **the heuristic only needs to be a sensible *default*, not perfect**."

Detalles verificados [V]: `HEADING` = regex `^\s*#{0,6}\s*(chapter|part|section|book)\s+(...números árabes, romanos o en palabra...)\b.*$` case-insensitive [:28-34]; `MD_HEADING` `^\s*#{1,6}\s+\S.*$` [:38]; `RULE` `^\s*([-*_=]\s*){3,}\s*$` [:42]; el form-feed se **reescribe** a una línea `---` antes de partir [:45-48, 59-62]. Umbral `minHeadings = 2` para markdown [:69, 90]. El preámbulo antes del primer encabezado se conserva como capítulo **"Introduction"** para no perder contenido [:98-105]. **Encabezados consecutivos sin cuerpo se emiten igualmente**, con este razonamiento: *"players tolerate a near-zero-length chapter, and dropping it would misalign the user's manual edits. We still emit so the count matches what the user sees"* [:113-119]. Títulos saneados y truncados a 80 chars: *"so a runaway 'heading' (a wrapped paragraph mis-detected as a heading) doesn't produce an absurd chapter title"* [:152-158].

**[I]** Ojo para el proyecto del usuario: este chapterizer es para **texto pegado**, no para EPUB. La capitulación de un EPUB la da el propio EPUB (spine/TOC) — ver §6.

### 5.3 `Mp4ChapterMarkers` — la matemática de offsets (fichero completo leído)

**[V] `Mp4ChapterMarkers.kt:12-21`:**
> "Pure timecode math + payload building for M4B chapter markers (issue #1003). **Kept Android-free so the offset arithmetic and the QuickTime text-sample encoding are unit-testable without a `MediaMuxer`.** The Android encoder (`AacM4bEncoder` in :core-playback) feeds in each chapter's rendered duration and uses the returned `ChapterMarker`s + text samples to write a **QuickTime `text`/chapter track** that audiobook players read."

**[V]** Estructuras y algoritmo exactos:
```kotlin
data class ChapterMarker(val title: String, val startMs: Long)
fun markers(titles: List<String>, durationsMs: List<Long>): List<ChapterMarker>  // startMs acumulado; cap.0 = 0
fun textSample(title: String): ByteArray   // uint16 BE length prefix + UTF-8, cap 0xFFFF
```
`markers()` valida `titles.size == durationsMs.size` y lanza si no coinciden [:33-35]; acumula `acc += durationsMs[i].coerceAtLeast(0L)` [:36-41]. `textSample()` construye `ByteArray(2 + len)` con la longitud big-endian en bytes 0-1 [:53-62].

### 5.4 `AacM4bEncoder` — encode + mux (fichero completo leído)

**[V] `AacM4bEncoder.kt:15-34`:**
> "Encodes a sequence of per-chapter PCM buffers into a single chaptered `.m4b` audiobook (issue #1003).
> Pipeline: 1. **AAC encode + mux** — one `MediaCodec` AAC-LC encoder feeds one `MediaMuxer` (MPEG-4 container). **All chapters share one continuous audio track; we record each chapter's byte length so we can compute its duration for the chapter markers.** PCM is 16-bit mono at `sampleRate`. 2. **Chapter + metadata injection** — once the muxer has written the file (with its `moov` atom trailing `mdat`), `Mp4MetadataInjector` appends a `udta` box carrying the **Nero `chpl` chapter list** and **iTunes title / author / cover tags**, then **grows the `moov` size in place**.
> The encode loop is a textbook MediaCodec sync-mode drain: queue input buffers from the PCM, dequeue output buffers, write encoded samples to the muxer, signal end-of-stream, drain the tail. **No threads — synthesis already happened**; this is CPU-bound transcode the WorkManager job runs off the main thread."

Constantes y decisiones [V, `:197-205`]: `MIME_AAC = MediaFormat.MIMETYPE_AUDIO_AAC`, `CHANNELS = 1 // mono — engines synthesize mono PCM`, `BYTES_PER_SAMPLE = 2 // 16-bit`, **`BIT_RATE = 64_000 // 64 kbps mono AAC — speech-grade`**, `MAX_INPUT_SIZE = 16 * 1024`, `TIMEOUT_US = 10_000L`. Formato: `AACObjectLC` (AAC-LC) [:66], `MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4` [:75].
Detalles del drain [V]: el `INFO_OUTPUT_FORMAT_CHANGED` (−2) es cuando hace `addTrack(codec.outputFormat)` + `muxer.start()` [:141-146]; el buffer con `BUFFER_FLAG_CODEC_CONFIG` (ESDS) **no se escribe como sample** [:124-128]; `presentationUs` avanza por duración real de cada chunk [:110]; duraciones por capítulo calculadas **del byte length del PCM** (*"so chapter boundaries are exact regardless of encoder framing"* [:79-81]) con `pcmDurationMs = byteLen * 1000 / (sampleRate * 2)` [:191-192]; limpieza en `finally` con `runCatching` de `codec.stop/release` y `muxer.stop/release` [:148-153].

### 5.5 `Mp4MetadataInjector` — por qué el truco es barato (y cuándo deja de serlo)

**[V] `Mp4MetadataInjector.kt:5-23`:**
> "Injects a `udta` metadata box (chapters + iTunes tags) into the `moov` atom of an MP4/M4A produced by Android's `MediaMuxer` (issue #1003).
> **Why this is safe and cheap:** `MediaMuxer` writes the `moov` atom **last** (after `mdat`). Because `moov` is the final top-level box and `udta` becomes its final child, we can: 1. append the `udta` bytes at the current end-of-file, and 2. grow `moov`'s 4-byte size field by the `udta` length.
> **Nothing in `mdat` moves, so the `stco`/`co64` sample-chunk offsets inside `moov` stay valid — no offset rewriting needed. This is the one ordering that makes in-place metadata injection trivial; if a future Android release starts writing faststart (`moov` before `mdat`) files we'd need the full offset-patching path instead, so `findTopLevelMoov` verifies the layout and the caller treats a non-trailing `moov` as "skip metadata" rather than corrupting the file.**"

Guardas verificadas [V]: devuelve `false` si `udta.size <= 8` [:43-44], si no hay `moov` [:46], si `moov.offset + moov.size != fileLen` [:49-50], si `moov.size > 0xFFFFFFFFL` [:52-53]; `require(newMoovSize <= 0xFFFFFFFFL)` [:61]. `findTopLevelMoov` recorre cajas top-level y **solo devuelve moov si cierra el fichero** (`takeIf { it.offset + it.size == fileLen }`) [:96-97]; soporta `largesize` 64-bit y el centinela `size == 0` [:82-91].
**[V]** El fallo es **silencioso pero logueado**: si la inyección no se puede hacer, `AacM4bEncoder` hace `Log.w(LOG_TAG, "chapter/metadata injection skipped (moov layout)")` y **devuelve el `.m4b` sin capítulos ni metadatos** [AacM4bEncoder.kt:157-164]. **[I]** Ese `warnings` de `AudiobookExportStatus` (§4.3) es el canal para avisar al usuario de que el fichero salió sin capítulos.

### 5.6 Síntesis por capítulo para el export

**[V]** `AudiobookSynthesizer.kt` (6 `.kt` en `playback/audiobook/`) con `UnsupportedVoiceException` [AudiobookExportJob.kt:75] y `SENTENCE_GAP_MS = 280` [:157-158]. Los artefactos en disco del motor ya no los conoce este fichero: *"the on-disk artifact-name constants (model.onnx / tokens.txt / voices.bin) moved to ModelSpec's companion; the engine plugins build their own specs now"* [:160-162].

---

## 6. EXTRACCIÓN DE TEXTO (EPUB / PDF) Y SEGMENTACIÓN EN FRASES

### 6.1 EPUB — parseo propio con el XML del sistema (no Readium)

**[V] Imports leídos en `source-epub/.../parse/EpubParser.kt`:**
```kotlin
import android.util.Xml
import org.xmlpull.v1.XmlPullParser
import java.io.ByteArrayInputStream
import java.io.InputStream
```
**[V]** El módulo `:source-epub` se describe como *"Local-EPUB-folder implementation via the **Storage Access Framework + OPF parser**"* [docs/architecture.md:120], con tipos `EpubSource`, `EpubParser`, `EpubModels`.
**[NV] parcial:** hay 12 coincidencias de `jsoup|readium|zip|xml` en `source-epub/src/main` (conteo agregado), pero **no he verificado el cuerpo de `EpubParser.kt`** en esta sesión; por tanto **no puedo afirmar que no se use Jsoup en otro fichero del módulo**. Lo que sí es verificable: el parser principal usa `XmlPullParser` del sistema y **no** aparece ninguna dependencia Readium en la tabla de módulos ni en `core-playback/build.gradle.kts`.
**[I]** Sin Readium: leen OPF/container a mano y renderizan el XHTML por capítulo con el XML pull parser de Android. Es menos código del que parece y evita una dependencia grande — pero también pierde la normalización/DRM/CSS de Readium.

### 6.2 PDF — tres piezas separadas (contrato puro + impl. PdfBox + OCR)

**[V] `source-pdf/.../parse/PdfTextProvider.kt:25-49` (docstring, cito literal):**
> "[uriString]. Returns the **text-layer content when the page is born-digital**. Returns **null / blank for a scanned-image page** that carries no text layer — **the impl is responsible for invoking the `PdfOcrTextProvider` fallback (#995) before giving up, so callers of this interface never have to know whether the text came from the text layer or OCR.**
> … Android's `PdfRenderer`) and routes it here for optical character recognition.
> **Phase 1 (#996) ships `NoOpPdfOcrTextProvider` as the default Hilt binding: it returns null**, so scanned PDFs surface their born-digital[…]"

**[V] `app/src/main/kotlin/in/jphe/storyvox/di/AppBindings.kt:358-363`:**
> "Bridges the `source-pdf` `PdfTextProvider` seam (#996) to the **app-side PdfBox-Android-backed impl**. The impl injects the `PdfOcrTextProvider` (#995 seam, default no-op) for scanned-page fallback."
```kotlin
fun providePdfTextProvider(impl: `in`.jphe.storyvox.data.PdfBoxTextProvider): ...PdfTextProvider = impl
```
→ **[V]** La implementación real vive en `:app` (`in.jphe.storyvox.data.PdfBoxTextProvider`), **no** en el módulo `:source-pdf`; el módulo publica solo el **contrato** (interfaz + NoOp). Es el patrón "seam" que repiten.

### 6.3 OCR — ML Kit en `:app`, invocado desde el render de PDF

**[V] `app/src/main/kotlin/in/jphe/storyvox/data/ocr/MlKitOcrTextRecognizer.kt`:**
```kotlin
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
@Singleton class MlKitOcrTextRecognizer @Inject constructor() : OcrTextRecognizer
```
con el comentario [:28] *"reuses (it renders each PDF page to a bitmap → bytes → here)"*.
**[V]** Existe además el módulo `:source-ocr` [settings.gradle.kts:65].
**[I]** El flujo es: `Android PdfRenderer` rasteriza la página → bitmap → bytes → ML Kit (`TextRecognizerOptions` **latino**) → texto → mismo pipeline de frases. La decisión de "¿tiene capa de texto?" es por página: **`null`/blank ⇒ escaneada**.

### 6.4 Segmentación en frases (`SentenceChunker`) — lo verificado

**[V] `core-playback/.../tts/SentenceChunker.kt`:** existe, 7,5 KB, y usa `BreakIterator.getSentenceInstance` con detección de script — comentario literal: *"Maps a dominant Unicode script to the most appropriate `Locale` for `BreakIterator.getSentenceInstance`. Only scripts where ICU's break…"* [:43-44]; constante **`SCRIPT_SAMPLE_LIMIT: Int = 200`** con *"Max non-whitespace characters to sample for script detection"* [:40-41].
**[V]** Hay una constante **`CHUNKER_VERSION`** exportada por el módulo y consumida por el job de render [ChapterRenderJob.kt:23 `import ...tts.CHUNKER_VERSION`], y la spec explica por qué: **"Sentence index drift.** If `SentenceChunker` boundaries change between app versions, the index is wrong. → `chunkerVersion: Int` constant in `SentenceChunker`, bumped when boundaries change; **included in cache key so old caches invalidate**" [spec:383].
**[V]** El `SentenceChunker` también detecta el locale del texto (`detectLocale`, importado en ChapterRenderJob.kt:25), lo que encaja con `KokoroEngine.phonemizerLang` (#198).
**[NV]** No he verificado en esta sesión las reglas internas de división (abreviaturas, límites de longitud, tratamiento de diálogos). Rutas probadas: lectura completa de `SentenceChunker.kt` (37-44 bytes visibles) y grep de `MAX_|abbrev|MIN_|private const val` → 7 coincidencias, ninguna con un valor de límite de longitud.

---

## 7. BIBLIOTECA Y DATOS (Room, DataStore, ficheros)

### 7.1 Esquema Room — verificado al completo

**[V] `core-data/.../db/StoryvoxDatabase.kt`:**
- **`version = 19`**, `exportSchema = true`, `@TypeConverters(Converters::class)`, nombre de BD **`"storyvox.db"`** [:112-113, 141].
- **15 entidades** [:36-70]: `Fiction`, `Chapter`, `PlaybackPosition`, `AuthCookie`, `LlmSession`, `LlmStoredMessage`, `FictionShelf`, `ChapterHistory`, `InboxEvent`, `FictionMemoryEntry`, `Annotation`, `CharacterVoice`, `TeleprompterScript`… (más las del bloque v3-v19).
- **13 DAOs** abstractos [:117-138]: `fictionDao`, `chapterDao`, `chapterHistoryDao`, `playbackDao`, `authDao`, `llmSessionDao`, `llmMessageDao`, `fictionShelfDao`, `inboxEventDao`, `fictionMemoryDao`, `annotationDao`, `characterVoiceDao`, `teleprompterScriptDao`, y **`listeningStatsDao`** — este último con nota explícita: *"Issue #1235 — **read-only aggregate queries for the listening-stats dashboard. No entity of its own; aggregates chapter_history + playback_position + fiction + chapter, so no schema-version bump.**"* [:135-138] → **las estadísticas de escucha se calculan por consulta agregada, sin tabla propia.**

Historia de migraciones (comentarios del autor, [V] [:71-111]), que es un mapa de errores reales del producto:
| versión | cambio | cita |
|---|---|---|
| v3 (#81) | tablas de chat multi-sesión | "multi-session chat tables" |
| v5 (#116) | estanterías | "many-to-many junction" (`FictionShelf`) |
| v6 (#158) | historial de lectura | "one row per (fiction, chapter) pair, **upserted on every open. Forever retention.**" |
| v8 (#383) | inbox cross-source | "append-only event feed… **No FK to fiction/chapter so events survive removal of the underlying rows**" |
| v9 (#217) | memoria cross-fiction de la IA | "**No FK to fiction so removal of a book doesn't cascade-wipe its memory**" |
| v11 (#965) | posición por capítulo | "PlaybackPosition PK changes from `fictionId` to composite `(fictionId, chapterId)`… **Table-rebuild migration, zero data loss**" |
| v12 (#981) | back-fill de metadatos | "so synced placeholder rows that a source can't hydrate surface a distinct **'Couldn't load'** state instead of an eternal **'Loading…'**" |
| v13 (#989) | URL reconstruible | "adds `fiction.sourceUrl`… so a synced placeholder can be rebuilt on a second device" |
| v14 (#999) | resaltados + notas | "new `annotation` table for text-range annotations beyond the single per-chapter bookmark. FK CASCADE… **Char-offset range into the chapter body (same coordinate as the bookmark + sentence-highlight)**" |
| v15 (#1083) | no-leídos del inbox | "adds `inbox_event.newChapterCount` so coalesced polls **accumulate chapter deltas instead of overwriting**" |
| v16 (#1231) | velocidad por libro | "adds `fiction.playbackSpeed` so a book can pin its own speed (auto-restored on load) independent of the global default" |
| v17 (#1283) | voz por personaje | "`character_voice` table (per-(fiction, character) → voiceId)… additive junction table; FK CASCADE" |
| v18 (#1369) | gestor de guiones | "user-authored teleprompter scripts… **no FK** (scripts are independent)" |
| v19 (#1621) | versión del plan de capítulos | "adds `fiction.chapterPlanVersion`, stamping which chapter-LIST planning version a row was cached under so a source's list-logic improvement… **force-revalidates pre-improvement caches on next open instead of serving a structurally-stale list**" |

### 7.2 La entidad de progreso (verificada al completo)

**[V] `core-data/.../db/entity/PlaybackPosition.kt`:**
```kotlin
@Entity(tableName = "playback_position",
    primaryKeys = ["fictionId", "chapterId"],
    foreignKeys = [FOREIGN KEY fictionId→Fiction CASCADE, chapterId→Chapter CASCADE],
    indices = [Index("chapterId"), Index("updatedAt")])
data class PlaybackPosition(
    val fictionId: String, val chapterId: String,
    val charOffset: Int = 0, val paragraphIndex: Int = 0,
    val playbackSpeed: Float = 1.0f,
    val durationEstimateMs: Long = 0L,   // "Player's last-known estimated total duration of this chapter, in millis"
    val updatedAt: Long,
)
```
Docstring [:7-18] — **la trampa que les costó la migración v11:**
> "'Where I was' — one row per (fiction, chapter)… **Issue #965: the PK was `fictionId` alone (one row per fiction), which let a stale future-chapter offset linger in the row when the user backed up to an earlier chapter — any reader of the row in that window (Library Resume tile, Auto/Wear browse, Recap) could resume at the stale offset ("skips forward"). With the composite `(fictionId, chapterId)` PK each chapter remembers its own offset, and "resume the fiction" means "resume its most-recently-played chapter" (`ORDER BY updatedAt DESC`), which is never stale.**"

→ **[V]** El progreso se guarda **por carácter (`charOffset`) dentro del capítulo**, no por frase ni por timestamp, más `paragraphIndex` y una `durationEstimateMs` estimada. Índice por `updatedAt` para "resume the fiction".

**[V]** Otras entidades confirmadas como ficheros: `entity/Fiction.kt` (8,7 KB), `entity/Chapter.kt` (3,4 KB), `entity/Annotation.kt` (4,5 KB — rangos de texto con nota; ["Char-offset range into the chapter body (same coordinate as the bookmark + sentence-highlight)", StoryvoxDatabase.kt:61-62]), `entity/Shelf.kt` (1,9 KB — colecciones), `entity/CharacterVoice.kt`, `entity/TeleprompterScript.kt`, `entity/ChapterHistory.kt`, `entity/FictionShelf.kt`.
**[NV]** No he leído en esta sesión los campos internos de `Fiction.kt`/`Chapter.kt`/`Annotation.kt`/`Shelf.kt` (sus lecturas se degradaron del contexto por compactación). Lo que cito de ellos es solo la parte que aparece en `StoryvoxDatabase.kt`. **No invento sus columnas.**

### 7.3 Ajustes (DataStore) y otros almacenes

**[V] `docs/architecture.md:203-209`** — secciones "Storage", cito literal:
> "- **Room** — fictions, chapters, follows, library state, voice download status.
> - **DataStore Preferences** — settings (speed, pitch, theme, buffer headroom, mode toggles, multi-engine sliders, etc.).
> - **EncryptedSharedPreferences** — Royal Road session cookies, GitHub OAuth tokens, Azure key + region.
> - **Filesystem** — PCM cache files (**`{cacheDir}/pcm/{chapterId}.{voiceId}.{speed}x.{pitch}.pcm`**) plus sentence-index sidecars.
> - **OkHttp disk cache** — chapter HTML and image responses."

**[V]** `core-playback/build.gradle.kts:73-74`: *"Persistent voice settings (active voice id, installed voice ids) → `implementation(libs.androidx.datastore.preferences)`"*. **[V]** La app usa `preferencesDataStore` (151 coincidencias en `app/src/main`) y existe `data/SettingsRepositoryUiImpl.kt`.
**[V] Caché PCM:** `PcmCacheManifest`, `PcmCache`, `PcmAppender`, `PcmCacheKey`, `PcmSource`, `CacheFileSource`, `EngineStreamingSource`, `RenderScheduler`, `PcmSilence`, `ChapterRenderJob` — todos en `:core-playback/.../playback/cache/` (12 `.kt`). **Clave de caché**: incluye chapterId, voiceId, speed y pitch (la ruta plantilla lo muestra) + `chunkerVersion` [spec:383]; política de almacenamiento y `evictToQuota` [ChapterRenderJob.kt:57, spec:343-367].
**[V]** Riesgo de almacenamiento medido por los autores: *"**Storage runaway.** A 26-min Piper-high chapter is **~68 MB**. A binger of long progression fantasy could hit **2 GB in a week**."* → *"LRU + quota with sensible default; user-visible Settings UI"* [spec:378].

---

## 8. READ-ALONG SINCRONIZADO (resaltado de la frase que se está leyendo)

### 8.1 El dato viaja del motor a la UI (verificado)

**[V] `EnginePlayer.kt:120-123`:** *"**Consumer** (`consumerThread`): pulls from `pcmQueue`, writes PCM to the AudioTrack via `AudioTrack.write`… **Before writing, fires a `scope.launch` to Main that surfaces the new sentence range to the UI.**"* → **la sincronización no es un timer de UI: se emite el rango de frase justo antes de escribir su PCM en el AudioTrack**, y como `write()` es bloqueante y el buffer hardware regula el ritmo [spec:384], la UI va con el audio.

**[V] `core-playback/.../playback/PlaybackState.kt`:** el estado que observa la UI contiene
```kotlin
val charOffset: Int = 0,                       // :9
val currentSentenceRange: SentenceRange? = null,  // :17
data class SentenceRange(...)                  // :64
```
y el progreso es **derivado**: *"`* speed`); progress = charOffset / totalChars. The result is the[…]"* [:185-192] y *"`[charOffset]` locally: text is consumed at `[SPEED_BASELINE_CHARS_PER_SECOND]` `*` …"* [:202-222].
**[I]** Es decir: la barra de progreso es una **estimación por caracteres consumidos**, no duración de audio real (complementada por `durationEstimateMs` en Room). **[V]** `currentSentenceRange` aparece **191 veces** en el repo y `SentenceHighlight|sentenceHighlight|highlightSentenceRange` **60 veces**: el mapeo frase↔UI es una preocupación transversal, no un detalle local.

### 8.2 La UI del resaltado (fichero verificado)

**[V] `core-ui/.../ui/component/SentenceHighlight.kt:32-67`** (docstring completo):
> "Renders chapter text with a **brass underline that animates over the currently-spoken sentence**.
>  - `highlightStart` **UTF-16 char index** where the current sentence begins
>  - `highlightEnd` UTF-16 char index where the current sentence ends (exclusive)
>  - `onTapWord` — invoked with char index of the word the user tapped (**for "start TTS from here"**)
>  - `onLongPressWord` — long-pressed word (extracted via `TextLayoutResult.getWordBoundary`). Used by the reader for the "Ask AI: who is X?" character-lookup affordance (#188); **the long-press does NOT fire `onTapWord`, so a deliberate long-press never accidentally seeks playback**
>  - `onLayout` — emits the text layout each time it changes; **reader uses it to auto-scroll the highlighted sentence into view**
>  - `searchMatches` (#998) — UTF-16 char ranges of in-text search hits, painted with a translucent brass background fill. **Independent of the spoken-sentence underline: the underline tracks what's being *read*; these tint what was *found*.**
>  - `wordStart` / `wordEnd` (#994) — **per-word "karaoke" fill**… Drawn as a translucent draw-layer rect *behind* the spoken-sentence underline, so the underline stays visible over the wash
>  - `savedHighlights` (#999 phase 2) — persisted user highlights… **End offset of each range is end-inclusive** (matching #998), so a saved `[startOffset, endOffset)` annotation is passed as `startOffset..(endOffset - 1)`"

→ **[V]** Cuatro capas de pintado **independientes** sobre el mismo texto: subrayado de frase hablada (#94x), karaoke por palabra (#994), resultados de búsqueda (#998) y resaltados persistidos del usuario (#999). **[V]** Además existe `core-ui/.../ui/component/WordHighlightMapper.kt` (4,7 KB) que traduce índice de carácter → límites de palabra.

**[V]** La spec anticipa el riesgo de que el resaltado se "deslice" cuando el audio viene de caché: *"**Cache replay vs sentence-highlight motion glide (Lumen's PR #63).** The glide depends on real-time sentence transitions. Cache file streams audio fast — does the consumer pace via `track.write()` blocking, or freerun and out-pace UI? → **Cache consumer paces via `track.write()` exactly like streaming consumer. AudioTrack hardware buffer (~2-3 s) regulates the rate. UI updates fire at sentence transitions, same code path.**"* [spec:384]

### 8.3 Integración declarada con otras features

**[V] spec:291-341** — secciones "SentenceTracker / sentence highlighting", "Sleep timer", "Voice swap mid-chapter", "Speed/pitch change", "Seek", "MediaSession / Wear / Auto": los autores documentan expresamente cómo cada feature interactúa con el pipeline. **Seek atrás dentro de lo renderizado: instantáneo por offset de fichero** [spec:53].
**[NV]** `docs/architecture.md:112` nombra un tipo `SentenceTracker` en `:core-playback`, pero **no existe ningún fichero con ese nombre** en `core-playback/src/main` (búsqueda de ficheros `*Sentence*.kt` → solo `SentenceChunker.kt`). **[I]** Doc desactualizado o renombrado a `PlaybackState`/`SentenceRange`.
**[NV]** Para EPUB los resaltados usan caracteres sobre texto plano; en el modelo del usuario podrían ser sobre el texto extraído del PDF/EPUB, pero **cómo mapean EPUB (XHTML) → texto plano en candela no lo he verificado**.

---

## 9. LIMITACIONES Y TRAMPAS DOCUMENTADAS POR LOS AUTORES

Esta es la sección de mayor valor. Todo lo de abajo está **citado literal** con su ruta.

### 9.1 El hueco entre frases (la razón de ser de todo)

- **[V] `settings.gradle.kts:26-28`:** *"…bypass Android's TextToSpeech framework path (**its small AudioTrack buffer underruns between sentences on modest hardware, which is the gappy-playback problem v0.4.0 fixes**)."*
- **[V] `EnginePlayer.kt:106-110`:** *"the framework path's `audioAvailable()` chunks land in an AudioTrack whose buffer is sized by the framework — typically small enough that **on modest hardware (Galaxy Tab A7 Lite) Piper inference for the next sentence can't finish before the current sentence's buffer drains, producing an audible silence between every sentence**."*
- **[V] spec:23-27:** *"**No in-pipeline tuning closes the gap when synthesis < playback rate.**"* (con 0.285× rtf medido, §3.2).

### 9.2 Trampas del motor nativo y del AAR

- **[V] `core-playback/build.gradle.kts:116-117`:** *"**v2.10.0 (storyvox #1236) fixes Supertonic XNNPACK SIGSEGV — CPU only.**"* → un crash de la librería nativa arreglado **subiendo la versión del AAR**; el proyecto depende de que su fork esté al día.
- **[V] `AudiobookExportJob.kt:80-83`:** *"**The native VoxSherpa layer can raise Error subtypes (UnsatisfiedLinkError, OOM) a narrow catch would miss**, so we convert *everything* into a Failed status the UI can show."*
- **[V] `ModelSpec.kt:39-41`:** *"**Legacy vendor-engine contract: a null return from the native `loadModel` is reported as this error string**"* (`"Error: load returned null"`) — la API nativa señaliza error devolviendo `null` con un string, en vez de lanzar.
- **[V] `ModelSpec.kt:13-17`:** el `speakerId` hay que fijarlo **antes** de `loadModel` y **reafirmarlo** en cada síntesis (*"synth-time re-assertion per #1263"*).
- **[V] `core-playback/build.gradle.kts:105-108`:** los knobs (`sonicQuality`, `voiceLexicon`, `phonemizerLang`) *"are read at engine construction time, so a flip from Settings requires the next voice load"* — de ahí el `VoiceEngineQualityBridge.applyLexicon/applyLang` obligatorio **antes** de instanciar.
- **[V] JitPack como dependencia de build:** *"JitPack treats the username as part of the coordinate"* [build.gradle.kts:85-88] y *"without waiting for JitPack's GitHub→build sync each tag bump"* [settings.gradle.kts:20-21] → **el build depende de un servicio de terceros que compila del repo; su latencia/fallos entran en tu ciclo de desarrollo.** Por eso usan `mavenLocal` primero.
- **[V]** `gradle/libs.versions.toml` **no contiene** la versión del motor (0 coincidencias de `voxsherpa|sherpa|piper|kokoro|jitpack`): está hardcodeada en `core-playback/build.gradle.kts:117-118`.

### 9.3 Trampas de la capa de audio / caché

- **[V] `cache/PcmSilence.kt:5-28` — "silent skip" (issue #1281), cita literal:**
> "Issue #1281 — 'is this PCM all silence?' helpers backing the read-side content gate in `CacheFileSource.open`. **The structural belt added in #1128 (sentence count / byte length / offsets) never inspects the samples, so a render that emitted non-empty but zero-amplitude PCM (transient engine glitch, model decline that still emits a silent buffer, low-memory partial synth) finalizes as a structurally-valid "complete" entry and plays back as a silent, never-re-rendered chapter — a silent skip.** The read gate rejects such an entry (→ delete + re-render), making it self-healing.
> **A symmetric write-side discard in `PcmAppender.complete` was considered but deliberately not added: the read gate already heals a silent entry on next play, and an all-zero buffer is a common content-agnostic fixture across the cache test suite, so a finalize-time content guard carried outsized blast radius for marginal benefit (see #1281 / the PR).**
> Signed PCM16 / float32 silence is all-zero bytes, so "silence" is defined conservatively as *at most `PCM_SILENCE_TOLERANCE_BYTES` non-zero bytes* — **0 by default, i.e. strictly all-zero**."
> Constante: `internal const val PCM_SILENCE_TOLERANCE_BYTES: Int = 0` [:37], con la nota *"Kept as a named, tunable knob: raise it only if field data shows 'near-silent garbage' glitch buffers… Deliberately conservative at 0 so a genuine (even very short) render is never discarded."* [:30-36]
→ **Lección: "el fichero existe y tiene el tamaño correcto" no prueba que tenga audio.** Su primer chequeo estructural (#1128) no bastó.

- **[V] `EnginePlayer.kt:1431-1435`:** *"rebuilding the AudioTrack on every pause→resume **cost ~1-3 s**"* → de ahí el patrón de `track.pause()` en vez de recrear.
- **[V] `EnginePlayer.kt:1648-1652`:** el tipo de contenido debe ser `CONTENT_TYPE_MUSIC`: *"otherwise the [framework] **can apply speech-DSP independently of the AudioTrack**"*.
- **[V] `EnginePlayer.kt:1513-1514`:** *"Defense against subtle backward jumps where a paused AudioTrack briefly reports a **stale** `getPlaybackHeadPosition`"* — el contador de frames del sistema no es fiable al pausar; tienen lógica de defensa explícita.
- **[V] spec:379-380 — dos amenazas de concurrencia:**
> "**Render falls behind in WorkManager.** OS may pause/throttle background work; a chapter render at 0.285× rtf takes **90+ minutes wall** — not run-once-and-done. → `setForeground` for the worker so it survives doze. Battery-not-low constraint avoids drain at low charge. Single-in-flight + retry on transient failure.
> **Engine singleton + WorkManager render = two threads in JNI.** EnginePlayer already serializes via `engineMutex`; **promoting the mutex to a process-wide singleton (provided by Hilt) lets the worker share it.** Race is the same shape as the existing voice-reload race. → **Hoist `engineMutex` to `@Singleton` `EngineMutex` provider**; both `EnginePlayer` and `ChapterRenderJob` use the same instance."
→ **[V]** Implementado: `ChapterRenderJob` recibe `EngineMutex` inyectado [ChapterRenderJob.kt:52-55, 89] y documenta que la serialización es *"at sentence granularity so foreground playback can interleave between worker sentences"*.
- **[V] spec:381-382:** *"**Cache key explosion with speed knob.** Users tweak speed often. Each speed creates a different cache file."* → cuantización a 0.05× y *"**First-play UX still bad on slow voice.** First chapter ever played still streams with buffering pauses while cache renders alongside."*
- **[V] spec:383:** *"**Sentence index drift.** If `SentenceChunker` boundaries change between app versions, the index is wrong."* → `chunkerVersion` en la clave de caché.
- **[V] `ChapterRenderJob.kt:62-67`:** doble caché por velocidad asumido: *"A user who plays at 1.5× will hit a cache miss and the streaming path will tee a SECOND cache file at 1.5×. Disk usage grows linearly in distinct speed knobs the user explores; **spec accepts this trade-off**."*
- **[V] `ChapterRenderJob.kt:47-49`:** *"**Skip Azure voices entirely — BYOK rate limits + cloud round-trips make unsupervised background renders risky.**"*
- **[V] `ChapterRenderJob.kt:69-71`:** *"Pronunciation dict snapshot: **empty dict at worker time** so the key is stable across schedule→run windows. A foreground play with a custom dict will tee a separate cache key."*

### 9.4 Trampas del M4B / contenedor

- **[V] `Mp4MetadataInjector.kt:18-22`:** *"if a future Android release starts writing faststart (`moov` before `mdat`) files we'd need the full offset-patching path instead, so `findTopLevelMoov` verifies the layout and **the caller treats a non-trailing `moov` as "skip metadata" rather than corrupting the file**."*
- **[V] `AacM4bEncoder.kt:160-162`:** el fallo de inyección es **silencioso salvo log**: `Log.w(LOG_TAG, "chapter/metadata injection skipped (moov layout)")`; el export devuelve **éxito** y `warnings`.
- **[V] `AudiobookExportJob.kt:29-33`:** *"**We don't checkpoint mid-encode**; the common case (a pasted article, a handful of chapters) completes in seconds to a couple of minutes."* → el export **no es resumible**; un kill lo reinicia desde cero.
- **[V] `AacM4bEncoder.kt:32-34`:** *"**No threads** — synthesis already happened"* → para capítulos de un audiolibro largo, **todo el PCM de la ficción está en memoria antes de codificar** (`ChapterAudio(val title, val pcm: ByteArray)`, `ConcatPcm` concatena). **[I]** Con 26 min/capítulo a ~68 MB (§9.5) esto **no escala** a libros completos: es un encoder para "un artículo, unos capítulos".

### 9.5 Decisiones polémicas y descartes explícitos (la mejor sección para no repetir errores)

**[V] spec:386-393 — "Out of scope", cita literal:**
> "- **Re-encoding to compressed format (Ogg/Opus).** Considered: would cut storage 10×, but **adds decode CPU on playback (small but non-zero on the same slow devices we're trying to help) and risks reintroducing the Samsung speech-DSP fuzz path.** Defer until storage proves to be a real-world problem.
> - Sharing cache across devices (cloud-sync of pre-rendered audio). **Privacy and bandwidth nightmare.**
> - Sharing cache across users (if multiple users use the app). Out of scope: **app is single-user**.
> - Per-fiction cache pin ("always keep this fiction cached"). Nice-to-have; defer.
> - **Pre-render whole library at install. UX cost (bad first-run) outweighs benefit.**
> - Showing per-chapter cache status icons in the chapter list. Polish for v0.5.x; not required for this PR."

→ **Relevante para Luis:** ellos **aplazaron Ogg/Opus por CPU de decodificación y por un camino de DSP de Samsung**, y se quedaron con **PCM crudo en disco** (`{cacheDir}/pcm/...pcm`, ~68 MB/capítulo). El usuario ya decidió Ogg/Opus + un fichero por capítulo: es la dirección contraria a la suya para el *caché de reproducción* (pero su decisión es para el **artefacto final** del audiolibro, donde ellos usan AAC-LC 64 kbps mono). **[I]** Ambas cosas pueden coexistir: PCM para el caché de trabajo, Opus/AAC para el fichero exportado.

**[V] spec:382:** *"Pre-render trigger on add-to-library (chapters 1-3 in background). For most users, 'add fiction → walk away → come back' lands on a populated cache."* → **la UX que aceptan es "añade y espera".** Con TTS más lento que tiempo real, no hay magia.

**[V] `docs/faq.md:25-32` — límite de producto asumido (`wontfix`):**
> "**Not supported (`wontfix`).** Keep's official API is Workspace-enterprise only (service account + domain-wide delegation); there is no consumer OAuth scope, and the **unofficial reverse-engineered routes are fragile and risk account-security flags**."

### 9.6 Trampas de UI/Compose (catálogo formal del repo)

**[V] `docs/compose-gotchas.md`** existe con un formato fijo declarado:
> "Each entry follows the same shape: **Trap** — one-line description of the situation that triggers it. **Symptom** — the compile error, runtime behavior, or **quiet performance failure** you'll observe." [:7-11]

Entradas verificadas por título/encabezado: *"`ColumnScope.AnimatedVisibility` overload picks itself silently"* [:23] (el receptor de `BoxScope` hereda `ColumnScope` del layout envolvente), *"`AnimatedContent` — same shadowing, different lambda contract"* [:85], y la regla general [:121-125]: *"the scoped overload will silently pick the scope one if *any* enclosing scope makes it visible… **The fix is always fully-qualified import. The trap repeats for any future Compose animation primitive**"*; *"`animateFloat` and friends need their own import"* [:134-138]. **[V]** Comentario de arquitectura sobre el coste de UI: `:baselineprofile` existe porque *"Cold launch 6.7 s → 0.8 s on Tab A7 Lite"* [docs/architecture.md:138] → **6,7 s de arranque en frío antes de optimizar**.

### 9.7 Deriva y desorden que el propio repo exhibe

- **[V/I]** `docs/architecture.md:105-139` omite 15 de los 49 módulos reales (§1.1); nombra `SentenceTracker` sin que exista ese fichero (§8.3); y afirma "fat buffer" mientras la spec describe "minBufferSize" (§3.2).
- **[V]** El coordinate del motor aparece como `realm-watch` en comentarios y `techempower-org` en el código real (build.gradle.kts:82 vs :117).
- **[V]** Dos ficheros con el mismo nombre `EngineStreamingSource.kt`: `.../playback/tts/EngineStreamingSource.kt` (1,0 KB, probablemente re-export/alias) y `.../playback/tts/source/EngineStreamingSource.kt` (51,5 KB, el real). **[I]** Refactor a medias.
- **[V]** 13 versiones de esquema Room en un producto que, por lo demás, funciona: la migración v11 ("table-rebuild, zero data loss", #965) nació de un bug de UX real ("**skips forward**").

---

## 10. VEREDICTO PARA "audilibros" (1 usuario, 3-4 módulos)

### 10.1 Qué merece la pena imitar (con su justificación verificada)

1. **AudioTrack propio + productor/consumidor con back-pressure.** Es la decisión fundacional y está justificada con mediciones: el framework `TextToSpeech` mete el audio en un buffer que subdesborda entre frases [EnginePlayer.kt:106-110]. Patrón concreto: cola bloqueante de PCM + hilo productor en `URGENT_AUDIO` + hilo consumidor que hace `AudioTrack.write` bloqueante y **emite el rango de frase a Main justo antes de escribir** [EnginePlayer.kt:114-123]. **Imitar los tres elementos, no solo el buffer grande.**
2. **Render-to-disk (caché PCM por capítulo) como mecanismo anti-hueco definitivo.** Su propia conclusión: *"No in-pipeline tuning closes the gap when synthesis < playback rate"* [spec:27]. Un fichero de audio por capítulo (que es justo lo que Luis ya decidió) resuelve esto por construcción — y su "pause-buffer-resume" (pausar el track en vez de emitir silencio) es el fallback correcto para el primer render [spec:47, 401].
3. **`SentenceRange` en el estado de reproducción + resaltado por índices UTF-16 con auto-scroll.** Es exactamente el read-along pedido, ya resuelto: `charOffset` + `currentSentenceRange` [PlaybackState.kt:9,17,64] → `SentenceHighlight(highlightStart, highlightEnd, onLayout=autoScroll)` [SentenceHighlight.kt:32-43]. **La clave: los índices son sobre el texto del capítulo, y el resaltado vive en la UI por encima del player** — no al revés.
4. **Persistir la posición como `(fictionId, chapterId)` + `charOffset`** [PlaybackPosition.kt:19-53]. Su bug #965 ("skips forward" por una PK por ficción) es un aviso gratis: **una fila por capítulo, nunca una por libro.**
5. **WorkManager + `CoroutineWorker` + `setForeground(FOREGROUND_SERVICE_TYPE_DATA_SYNC)` + `setProgressAsync(0..1)` + `enqueueUniqueWork(KEEP)`** [AudiobookExportJob.kt:49-74, 111-119; AudiobookExportScheduler.kt:52-67]. Copiar también: **capturar `Throwable`** porque el nativo lanza `Error` [:75-86], y devolver `Result.failure` (sin retry) cuando la cancelación fue deliberada [ChapterRenderJob.kt:77-78].
6. **Mutex singleton cross-motor** (`EngineMutex` inyectado por Hilt) compartido entre reproducción y worker [#1372; ChapterRenderJob.kt:52-55] — **el mismo motor JNI no se puede instanciar dos veces**.
7. **`chunkerVersion` en la clave de caché** [spec:383] y **versionado del plan de capítulos** (`fiction.chapterPlanVersion`, #1621): invalidación explícita de datos derivados cuando cambia el algoritmo. Barato y evita bugs fantasma.
8. **Un módulo puro-JVM para la matemática de capítulos/offsets** (`:source-audiobook-writer`, 11 ficheros, sin Android): offsets, QuickTime text samples y cajas MP4 testables sin emulador [Mp4ChapterMarkers.kt:15-19, Chapterizer.kt:18]. **Esto sí es un módulo extra que vale la pena.**
9. **AAC-LC mono 64 kbps + `MediaMuxer` MPEG-4 + `chpl`/`udta`** [AacM4bEncoder.kt:65-75, 197-205; Mp4MetadataInjector.kt:5-23] con sus **guardas** (moov debe cerrar el fichero; si no, no tocar el fichero) — y **el offset de cada capítulo calculado del byte length del PCM**, no de los timestamps del codec [:79-81].
10. **Chequeo de contenido, no solo de estructura** en artefactos de audio: `PCM_SILENCE_TOLERANCE_BYTES = 0` y delete+re-render si sale silencio [PcmSilence.kt:5-37]. Es la trampa que más silenciosamente rompe una app de audiolibros.
11. **Tipo de contenido `CONTENT_TYPE_MUSIC`** para que la DSP de voz del móvil no toque el audio neuronal [EnginePlayer.kt:1648-1652].

### 10.2 Qué NO merece la pena (sobreingeniería a evitar en un proyecto personal)

- **49 módulos y `:core-plugin-ksp`.** El andamiaje KSP + `@SourcePlugin` + `@VoicePlugin` existe porque tienen **20+ fuentes de contenido** y quieren autodescubrirlas. Con EPUB + PDF fijos, un `when` de dos casos es más simple y **más legible**. Su propio repo demuestra el coste: 15 módulos sin documentar y documentos que dicen "no leas los imports de un módulo desde otro" [docs/architecture.md:149].
- **`:core-llm` (7 proveedores), `:core-sync` (InstantDB), `:source-azure`, `:wear`, `:baselineprofile`, teleprompter, voz por personaje (#1283), inbox cross-source (#383), memoria cross-fiction (#217), estadísticas como DAO agregado dedicado.** Nada de esto sirve a "EPUB→audiolibro offline".
- **8 instancias del motor en paralelo (Tier 3)** [docs/architecture.md:187-189]: existe porque su caché renderiza en background mientras suena el foreground. Con un fichero de audio por capítulo ya renderizado, el paralelismo multi-motor es innecesario (y multiplica la RAM en un S23).
- **Caché PCM en crudo en disco** (~68 MB por capítulo de 26 min, hasta 2 GB/semana admitido [spec:378]). Luis va a Ogg/Opus: **mejor**, pero asumiendo el coste de decode que ellos evitaron por CPU — en un S23 (muy por encima de un Helio P22T) ese coste es irrelevante.
- **Codificar todo el libro en un solo `.m4b` en memoria** [AacM4bEncoder.kt:32-34, 39, 88]: **no escala** (ellos lo limitan a "un artículo, unos capítulos"). Para audiolibros completos, **un fichero por capítulo + índices en Room** (la decisión que Luis ya tomó) es la arquitectura correcta.
- **Depender de JitPack + fork propio del AAR + JNI** (SIGSEGV de XNNPACK en una versión concreta, coordinate renombrado, mavenLocal para iterar). Es su mayor deuda operativa; un proyecto de un solo usuario debe **fijar versión y mantener un solo camino de build** (o vendorizar el AAR localmente si es posible).
- **`durationEstimateMs` + progreso derivado de `charOffset`/caracteres-por-segundo** [PlaybackState.kt:185-222]: barato, pero la barra miente cuando cambia la velocidad o hay pausas largas. En una app con ficheros de audio reales, **la duración es exacta** — usar el player.

### 10.3 Qué haría distinto con 3-4 módulos

Esquema sugerido **[I]**, sin copiar código GPL:
1. **`:app`** — Compose, Hilt, navegación, WorkManager, servicios, DI. Guarda aquí los `*Impl` que necesitan Android (como hacen ellos: `PdfBoxTextProvider` y `MlKitOcrTextRecognizer` viven en `:app`, no en los módulos de fuente [AppBindings.kt:358-363]).
2. **`:core`** — Room (libro/capítulo/progreso/marcador), DataStore, repositorios, el seam del motor (una interfaz `TtsEngine` con `PiperLocal` y `SystemTts` como fallback), el pipeline de frases y el decodificador/resampler de PCM.
3. **`:sources`** — EPUB (XmlPullParser como ellos, o `epub4j` si prefieres) + PDF (`PdfRenderer` nativo + PdfBox para texto + ML Kit para OCR de páginas sin capa de texto), con el contrato "página: `null` ⇒ OCR".
4. **`:writer` (puro JVM)** — capitulación, matemática de offsets, escritura de metadatos (aquí sí copiar el *patrón*: funciones puras + tests sin emulador).

Y las tres decisiones que tomaría rectas, justificadas por sus cicatrices: **(a)** renderizar **un fichero de audio por capítulo** (no PCM gigante, no un M4B monolítico en memoria) y encolar cada capítulo como `WorkManager` único con progreso; **(b)** el estado de reproducción **es** el resaltado: `(chapterId, charOffset, sentenceRange)` en Room + StateFlow a Compose, con el player mandando el rango **antes** de escribir el audio; **(c)** un **chequeo de contenido** (no solo de tamaño/estructura) al finalizar cada render, porque un capítulo silencioso estructuralmente válido es el failure mode que ellos tardaron hasta el issue #1281 en detectar.

---

## Anexo — Índice de rutas citadas

- `settings.gradle.kts` (35-161 includes; 15-31 repositorios; 33 nombre)
- `core-playback/build.gradle.kts` (55-125: deps + comentarios del motor)
- `core-playback/src/main/kotlin/in/jphe/storyvox/playback/tts/EnginePlayer.kt` (101-127 doc de clase; 13-19 imports; 1431-1435; 1579-1583; 1648-1652)
- `.../playback/tts/SentenceChunker.kt`, `.../tts/ChunkGapLogger.kt`, `.../tts/source/EngineStreamingSource.kt`
- `.../playback/cache/ChapterRenderJob.kt` (34-125), `PcmSilence.kt` (5-55), `PcmCacheManifest.kt`, `PcmRenderScheduler.kt`
- `.../playback/audiobook/AacM4bEncoder.kt` (15-205), `AudiobookExportJob.kt` (18-140), `AudiobookExportScheduler.kt`, `AudiobookSynthesizer.kt` (157-162)
- `.../playback/voice/ModelSpec.kt`, `VoiceEnginePlugin.kt`, `engines/PiperEnginePlugin.kt`, `engines/KokoroEnginePlugin.kt`, `VoiceManager.kt`
- `.../playback/PlaybackState.kt` (9, 17, 64, 185-222), `PlaybackController.kt`
- `source-audiobook-writer/.../writer/Chapterizer.kt`, `Mp4ChapterMarkers.kt`, `Mp4MetadataInjector.kt`
- `source-epub/.../parse/EpubParser.kt`; `source-pdf/.../parse/PdfTextProvider.kt`, `PdfChapterBuilder.kt`
- `app/src/main/kotlin/in/jphe/storyvox/data/ocr/MlKitOcrTextRecognizer.kt`, `app/.../di/AppBindings.kt` (358-363)
- `core-data/.../db/StoryvoxDatabase.kt` (35-143), `.../db/entity/{PlaybackPosition,Chapter,Fiction,Annotation,Shelf}.kt`
- `core-ui/.../ui/component/SentenceHighlight.kt` (32-80), `WordHighlightMapper.kt`
- `docs/architecture.md` (105-215), `docs/faq.md`, `docs/compose-gotchas.md`, `docs/voices.md`, `docs/ROADMAP.md`
- `docs/superpowers/specs/2026-05-07-pcm-cache-design.md` (8-60, 291-341, 374-403), `2026-05-08-voxsherpa-knobs-research.md`, `2026-05-05-storyvox-design.md`
- `README.md` (236-240)

**No verificado en esta sesión (declarado):** cuerpo completo de `EnginePlayer.kt`, `SentenceChunker.kt` (reglas), `EpubParser.kt` (cuerpo), `PdfChapterBuilder.kt`, `Chapter.kt`, `Fiction.kt`, `Annotation.kt`, `Shelf.kt`, `PlaybackController.kt`, `WordHighlightMapper.kt`, `PcmRenderScheduler.kt`, `VoiceManager.kt`, `PiperEnginePlugin.kt`/`KokoroEnginePlugin.kt`, `AudiobookSynthesizer.kt` (cuerpo), `docs/voices.md`, `docs/ROADMAP.md`, y los 43 `.md` de `docs/` no citados. Ninguna de mis afirmaciones se apoya en ellos.
