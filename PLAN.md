# PLAN — audilibros

> App Android nativa (Kotlin + Jetpack Compose) que convierte **EPUB y PDF** en audiolibros **100% offline, en el propio dispositivo**, con biblioteca completa y read-along por frase.
> Herramienta personal + pieza de portafolio. Repo público, **sin Play Store en v1** (Q1).
> Documento vivo: se actualiza al cerrar cada fase.

---

## 0. Definición de "hecho"

> **La app me lee uno de mis libros de principio a fin sin que yo abra la boca.**

Concretado en números, para que no sea una frase bonita:

| Criterio | Umbral |
|---|---|
| Texto extraído del libro | ≥ 99 % de los caracteres con capa de texto |
| Frases vacías o cortadas por abreviaturas | **0** por cada 1000 frases |
| Huecos audibles entre frases | **0** huecos > 250 ms en el S23 |
| Reanudación tras cerrar la app | vuelve a la **frase** exacta, no al capítulo |
| Conversión interrumpida a mitad | **reanudable** sin perder ni rehacer el libro |
| Peso del audio | ≤ 20 MB por hora |
| Funciona en modo avión | 0 llamadas de red durante la conversión y la reproducción |

---

## 1. Estado actual verificado (2026-09-10)

| Hecho | Estado |
|---|---|
| Android Studio instalado | ✅ build 261 (2026.1), con **JDK 25** dentro |
| Emulador | ✅ **listo (2026-09-11)**: `android` CLI instalado, AVD `medium_phone` (API 36, x86_64) y app de fase 0 instalada y verificada en él |
| SDK de Android | ✅ **instalado (2026-09-10)**: `platforms;android-37.0` (+ revision 2), `build-tools;36.0.0`, `platform-tools` → **`adb 37.0.1` funcionando**, `sources`, y `emulator` (hoy con imagen de sistema API 36). ⚠️ Sin `cmdline-tools`, pero el `android` CLI (`android sdk install …`) cubre la consola |
| Discos | ✅ C: 220 GB libres · G: 209 GB libres |
| Espacio en el teléfono | 28 GB libres (Q15) |
| Biblioteca | ✅ **42 EPUB** en `Documents/ebooks` (0,4–3,5 MB, saga Horus Heresy numerada 07–58) + **9 PDF** en 3 subcarpetas de `Documents/libros` (Habla / Seducción / Social) |
| Corpus PDF | ✅ Los 9 PDF **tienen capa de texto** (ya extraídos a `.md` con pymupdf) → el camino PDF es viable, no hay que escanear nada |
| Motor de voz | ✅ Disponible ahora mismo: **sherpa-onnx v1.13.8**, asset `sherpa-onnx-v1.13.8-android.tar.bz2` |
| Informes de investigación | ✅ Los dos grandes llegaron: **TTS** (25 KB) y **arquitectura** (48 KB, al tercer intento tras dos muertes por el guardrail) |

### Estado global (2026-09-13)

| Hecho | Estado |
|---|---|
| Fases 0–1 | ✅ cerradas: emulador verificado (2026-09-11) y `:core` con corpus **42/42** EPUB y **9/9** PDF |
| Fase 2 | ✅ **cerrada en el S23 (2026-09-12/13):** `:tts` **17/17**, pipeline de 20 frases `max_gap_ms=0`, `underruns=0`, RTF de síntesis **0,111–0,118**; voz escuchada y aprobada por Luis |
| Fases 3–7 | ✅ **implementadas y verdes en el S23:** `:tts` **17/17** · `:data` **60/60** · `:app` **104/104** (última ola completa documentada, captura de cierres), 0 *skipped*; JVM **698 tests** (`:core` 217 · `:tts` 35 · `:data` 72 · `:app` 374; 1 *skipped* de corpus) |
| Fase 7 (features nuevas) | ✅ importación por carpeta (SAF recursivo), **Gutenberg vía Gutendex** + descarga de dominio público, **27 voces en línea** con búsqueda/filtros, checksum y muestra, **modo lectura** con salto al audio por párrafo, **captura global de cierres** (interna y externa) y fix del **FGS `mediaProcessing`**; red **solo manual** (auditoría: 0 red en `:core`/`:tts`/conversión/reproducción) |
| Aceptación manual pendiente | ⚠️ **`07 - Legion.epub` completo (36 capítulos) desde la app**, **30 min con la pantalla apagada**, la **aceptación manual de los flujos de la fase 7** (carpeta, Gutenberg, voces, lector), **re-ejecutar las suites de dispositivo y reconstruir el APK** tras Gutendex/voces/captura externa (hoy sin teléfono) y **revisión + commit** del árbol de trabajo por Luis |

---

## 2. Alcance de v1

**Bloque A — Núcleo (sin esto no hay app)**
- Importar EPUB y PDF (selector de ficheros del sistema)
- Cola de conversión con progreso real y cancelación
- Reproducir / pausar, 0,5×–3×, temporizador de apagado
- Reanudar en la frase exacta
- Navegación por capítulos

**Bloque B — Biblioteca (lo que la convierte en "una biblioteca", Q3)**
- Estanterías y rejillas, carátulas
- Metadatos editables (título, autor, serie, número, idioma)
- Orden por autor / serie / reciente, búsqueda, filtros por estado
- Etiquetas y colecciones, favoritos

**Bloque C — Avanzado (Q3: "todo lo que mencionaste")**
- Marcadores **con nota**
- **Read-along** por frase (Q14) ← el rasgo diferencial
- Saltar silencios
- Ecualizador
- Auto-apagado / temporizador
- Historial y estadísticas de escucha
- Diccionario de pronunciación ("Fulgrim" → "Fúlgrim")

**Fuera de v1 (a v2+, por orden)**
1. OCR para PDFs escaneados (Q8) · 2. Export M4B con capítulos · 3. Voces por personaje (la raya `—` marca el diálogo: regla barata) · 4. Play Store · 5. Sincronizar progreso entre dispositivos

---

## 3. Fases

Cada fase tiene **entregable**, **criterio de aceptación medible** y **por qué en ese orden**. Ninguna fase empieza sin que la anterior cumpla su criterio.

### Fase 0 — Entorno (medio día)

**Entregable.** SDK instalado ✅, banco de pruebas en el **emulador** listo y verificado ✅ (2026-09-11), teléfono conectado ⏳ (solo para audio, fase 2), proyecto Compose que arranca ✅, repo con `git init` y primer commit ✅.

**Estado real (2026-09-10) — escrito y verificado compilando:** el esqueleto Gradle completo está en el repo: 4 módulos (`:app`, `:core`, `:data`, `:tts`), `:core:test` **11/11 tests verdes**, `:app:assembleDebug` → `app-debug.apk` de **12 MB** (`com.artur282.audilibros`, `targetSdk 36`, lanzador `MainActivity`). **2026-09-11:** emulador API 36 + `android` CLI montados; app instalada y verificada en emulador. Queda conectar el S23, necesario solo para las pruebas de voz de la fase 2.

Pasos concretos:
1. ~~SDK Manager → `SDK Platform` + `Build-Tools` + `Platform-Tools`~~ ✅ **HECHO (2026-09-10)**. Quedó: `platforms;android-37.0`, `build-tools;36.0.0`, `platform-tools`, `sources`. Matices verificados:
   - ⚠️ **No hay `cmdline-tools`** → no existe `sdkmanager` por consola. Sólo hace falta si quieres instalar SDKs sin abrir el IDE o montar CI (fase 6). Se instala en un clic cuando llegue el momento.
   - ⚠️ Se instaló el **`emulator` pero sin imagen de sistema** → no arranca. **No se necesita**: el dispositivo de pruebas es el S23. Si algún día quieres emulador, son ~2 GB más de imagen — no ahora.
   - **NDK: NO** (el AAR de sherpa-onnx ya trae las `.so` arm64). Correcto no haberlo puesto.
   - **`compileSdk = 37`** (es la plataforma que hay) pero **`targetSdk = 36`**: compilar contra lo último y declarar comportamiento de Android 16. `minSdk = 26`. Si Gradle pide `build-tools;37.x`, se instala con un clic y se anota aquí.
   - **App ID: `com.artur282.audilibros`** (tu handle de GitHub, verificado en el remoto de `odoo-sgu`). **No se cambia después** sin desinstalar.
2. Rutas: dejar el SDK donde está (`C:\Users\Luis\AppData\Local\Android`) y el proyecto en `C:\Users\Luis\Documents\Desarrollo\personal\audilibros` (renombrada el 2026-09-10 desde `audilibros apk`: el espacio en la ruta es un footgun clásico de Android — escapes en `local.properties`, NDK/CMake, scripts. Git no se enteró del renombrado).
3. En el S23: Ajustes → Acerca del teléfono → **Número de compilación ×7** → activar **Depuración USB**; conectar por cable y aceptar la huella.
4. Windows → Herramientas del sistema → **Depuración de dispositivos**: elegir siempre **Modo MTP**. Por ahora se hará por cable (más fiable para depurar; la conexión inalámbrica queda como comodidad futura).
5. Verificar: `adb devices` debe listar el S23 como `device` (no `unauthorized`).

**Criterio de aceptación.** La app vacía compila, se instala y arranca (emulador verificado el 2026-09-11); `adb devices` lista el S23 cuando se conecte; el repo tiene su primer commit.

**Por qué primero.** Porque es el único paso que no depende de ninguna decisión y bloquea todo lo demás.

---

### Fase 1 — Núcleo puro en el PC (el corazón, sin Android)

**Entregable.** Módulo `:core` (Kotlin/JVM, sin `android.*`) + **tests verdes** que, dado un EPUB y un PDF reales, produzcan `List<Utterance>`.

**Estado real (2026-09-11) — escrito y verificado:** la fase está cerrada en todo lo automático.

- `AUDILIBROS_EPUB_CORPUS="C:/Users/Luis/Documents/ebooks" ./gradlew :core:test --rerun-tasks` → **BUILD SUCCESSFUL en 38 s** (real 40,2 s, dentro del umbral): **129 tests, 0 fallos, 0 *skipped***. Sin la variable, **128 pasan + 1 *skipped*** (el test de corpus se salta con `Assume`).
- **EPUB:** **42/42** libros; cobertura global **0.999940** (mínima **0.999742**, `19 - La Batalla de Calth.epub`); **416130** utterances; **32343966 / 32345912** caracteres. `BreakIterator`(es) **398581** frases vs segmentador propio **404772**, ambos con **0** finales en abreviatura sospechosa.
- **PDF:** **9/9** en el emulador (`medium_phone`, API 36, corrida en frío con `skipped=0`): **2006** páginas, **334** capítulos, **4510292** caracteres.
- **Implementación:** pipeline EPUB propio (`java.util.zip` + **jsoup 1.23.2** + `DocumentBuilderFactory` endurecido; **536 LOC** de producción + **1387 LOC** de tests) y *seam* PDF (contrato + armado en `:core`, `pdfbox-android` en `:app`). Spike y decisión en `INVESTIGACION.md` §7.
- **Pendiente (criterio humano):** la revisión manual de 1000 frases. El proxy automático da 0 finales sospechosos; el material para Luis es `core/build/reports/corpus/epub-sample-per-book.txt` (24 frases por libro).
- **Limitaciones escritas:** la apócope ante sustantivo no está implementada (`21 años` → «veintiuno años», documentado en `SpanishNumbers`); los PDFs sin *outline* producen un único capítulo (Manual práctico, Self-Therapy, Models y Carnegie del corpus actual). Menores de revisión sin corregir: decodificador de porcentaje duplicado entre `EpubReader` y `EpubArchive`, regex de espacios duplicada entre `TocParser` y `XhtmlTextExtractor`, `PdfBoxTextProvider` sin guarda `indexOf(page) == -1`, y un NCX con prefijo de *namespace* daría un TOC vacío.

Trabajo:
- Lector EPUB: **hecho con pipeline propio** (`java.util.zip` + **jsoup 1.23.2**, Maven Central, JAR puro) + parser NCX/nav y `DocumentBuilderFactory` endurecido. El *spike* descartó Readium para `:core` (publica AAR Android) y lo reserva para la UI de lectura (fase 5); decisión y números en `INVESTIGACION.md` §7.
- Lector PDF: **seam** — contrato `PdfTextProvider` + armado `PdfBookBuilder` (páginas, cabeceras/pies, guiones, párrafos y capítulos desde el *outline*) en `:core`; adaptador `PdfBoxTextProvider` con `pdfbox-android` 2.0.27.0 en `:app` (el AAR no puede vivir en `:core`). `PDFTextStripper` con orden por posición. Sin capa de texto → estado `NEEDS_OCR` y aviso.
- **Segmentador en frases:** `android.icu.text.BreakIterator` no existe en JVM puro → en `:core` se usa una implementación propia con `BreakIterator` de Java + reglas españolas (abreviaturas, decimales `3,5`, siglas, `—` de diálogo). ⚠️ Es el punto delicado del módulo: los tests son la única garantía.
  - **Ya escrito y verde (fase 0):** `SentenceSegmenter` + 11 tests en `:core`. Regla medida que hay que recordar: en la lista de abreviaturas que *nunca* cierran frase van los títulos (`Sr.`, `Dra.`) y las que preceden a cifras (`cap.`, `art.`), pero **`etc.`, `p.` y `ej.` NO van**: si van seguidas de minúscula ya las protege la regla de minúsculas, y si van seguidas de mayúscula **sí cierran frase** (`…pan, leche, etc. Luego volvió.`). Meterlas en la lista se come el corte más frecuente del corpus.
- **Normalizador para TTS:** números, fechas, símbolos y abreviaturas → palabras (`1984` → "mil novecientos ochenta y cuatro"), guiones de final de línea, espacios múltiples. El diccionario de pronunciación se aplica aquí.

**Criterio de aceptación (medible).**
- Sobre los **42 EPUB**: cobertura ≥ 99 %, **0** frases vacías, **0** cortes por abreviatura en una muestra de 1000 frases revisadas.
- Sobre los **9 PDF**: extracción completa de los 9, con sus capítulos desde el *outline*.
- `./gradlew test` en verde, **sin teléfono y sin emulador**, en < 60 s.

**Por qué aquí y no en la app.** Es el 60 % de la lógica, se testea en segundos, y es donde un error se multiplica por 42 libros. Además es la fase donde Kotlin se aprende de verdad: código puro, sin magia de Android.

---

### Fase 2 — La voz suena en el teléfono

**Entregable.** Una pantalla mínima con un botón: "sintetizar este párrafo y reproducirlo".

**Estado real (2026-09-11 emulador / 2026-09-12 S23) — cerrada.** Motor **sherpa-onnx v1.13.8** integrado como **AAR oficial vía JitPack** (`com.github.k2-fsa.sherpa-onnx:sherpa-onnx:v1.13.8`, 50.129.134 B idéntico al release; sin binarios en el repo) y enlazado in-process; voz oficial `es_ES-davefx-medium` (3 piezas); `AudioPlayer` + `SpeechPipeline` con prefetch. Medido en el AVD `medium_phone` (API 36, x86_64, 22050 Hz):

- **Pipeline con 20 frases reales: `max_gap_ms = 0`, `underruns = 0`, prefetch 19/19** (la síntesis va 5,6–12,1 s por delante). Pared 77.424 ms vs audio 74.887 ms.
- **RTF de síntesis: 1,026** el primer arranque (calentamiento) y **0,179 / 0,145** en régimen (media sin calentamiento **0,162**).
- **Pantalla real (`PantallaVoz`, párrafo del Quijote segmentado con `:core`): `frases=6 max_gap_ms=0 underruns=0`**; construcción del motor ~21 s.
- Test de estrés: la métrica nueva detecta `gap_ms = 1027–1136` con `underruns = 1` (la antigua topaba a ≤ 50 ms; mutación probada en unit test). `stop()` responde en **5 ms** con el escritor bloqueado.
- **APK debug: 149.011.402 → 89.391.410 B** (solo arm64-v8a + x86_64).
- Tests: `:tts:test` 21, `:app:testDebugUnitTest` 7, `:tts:connectedDebugAndroidTest` 8/0 *skipped*, `:app:connectedDebugAndroidTest` 2/0 *skipped*.

✅ **Cerrada en el S23 (2026-09-12).** `:tts` **17/17** en el dispositivo (SM-S911U, API 36), 0 *skipped*: pipeline de **20 frases reales** con `max_gap_ms=0` y `underruns=0` (pared 75.232 ms vs audio 73.781 ms, prefetch 19/19), síntesis en régimen **RTF 0,111–0,118** (arranque en frío 1,144 con un hueco inicial de 839 ms, informativo). Luis confirmó de oído que la voz suena bien. Cifras completas en `INVESTIGACION.md` §8.

Trabajo:
- ~~Descargar el AAR (`sherpa-onnx-v1.13.8-android.tar.bz2` ✅), poner las `.so` en `jniLibs/arm64-v8a`, y la primera llamada a `OfflineTts`.~~ **Hecho con otra ruta (2026-09-11):** AAR oficial vía JitPack (`implementation` en `:tts`), sin `.so` en el repo, y primera llamada a `OfflineTts` desde `TtsEngine`.
- Modelo `es_ES-davefx-medium` (la que ya tienes, ~63 MB) con sus **tres piezas** (§6.3 de `ARQUITECTURA.md`).
- `AudioTrack` propio con buffer grande + **prefetch de la frase siguiente** mientras suena la actual.
- Instrumentación: log de timestamps por frase → **hueco medido**. Y medida del **RTF** en el S23 (tiempo de CPU por segundo de audio generado), que decide si la conversión es viable.

**Criterio de aceptación.** 60 segundos de lectura continua **sin un solo hueco > 250 ms**, medido por log, no a oído. RTF medido y anotado en `INVESTIGACION.md` (referencia: 0,357 en una Raspberry Pi 4 con 4 hilos ✅, la razón por la que un móvil de 2023 debe ir bastante mejor).

**Por qué antes de la conversión.** Porque si la voz no suena bien, o el motor no arranca, todo lo demás sobra. Es la incógnita más grande del proyecto y se resuelve en una tarde, no en tres semanas.

---

### Fase 3 — Convertir y guardar

**Entregable.** Un capítulo real convertido a fichero, con su sidecar de frases, reanudable y cancelable.

**Estado real (2026-09-12) — implementada; aceptación de libro completo pendiente.** Encoder **Ogg/Opus 24 kbps a 48 kHz** (remuestreo lineal 22050→48000, porque Opus no declara 22050) con fallback **AAC-LC 40 kbps/M4A**; medido con 3 min de voz real: **15,97 MB/h** y **18,40 MB/h** (margen ~20 % y ~8 % sobre el límite de 20 MB/h). El sidecar de `:core` cierra con **Δ = 3 ms** frente a la duración decodificada (contrato ±1 s). `ChapterConverter` escribe `.part` + renombrado atómico, cancela sin residuos y no destruye una pareja audio+sidecar existente al reconvertir. Room v1 (`ConversionJob`, PK `bookId+chapterIndex`) con guardias de estado y cola FIFO reanudable (`RUNNING→PENDING` al arrancar). `WorkManager` + servicio en primer plano `mediaProcessing`, notificación con progreso real, acción de cancelar y **cancelación→PENDING** (ver anotación de `onTimeout` más abajo). `:tts` **17/17** en el S23 (incluye encoder y converter). ⚠️ **Pendiente:** la aceptación completa de `07 - Legion.epub` (36 capítulos, horas de cómputo) ejecutada desde la app en el teléfono, con reanudación a mitad y escucha.

Trabajo:
- Encoder: **Opus/Ogg 32 kbps mono** si `SDK_INT >= 29`, si no **AAC/M4A** (§5).
- `MediaMuxer` (o escritura propia de páginas Ogg si el muxer da guerra) → un fichero por capítulo + `sidecar.json` con `startMs/endMs` por frase (§9).
- `WorkManager` + servicio en primer plano `foregroundServiceType="mediaProcessing"` ✅ con notificación de progreso real.
- Estado en Room (`ConversionJob`), fichero `.part` → renombrado atómico, y **`onTimeout` anotado (2026-09-12)**: `ChapterWorker` **no tiene override de `onTimeout`**; cuando WorkManager o la plataforma agotan el trabajador en primer plano (`mediaProcessing`, límite de **6 h por cada 24 h**) **cancelan la corrutina**, y el `catch (CancellationException)` de `doWork` devuelve el capítulo a `PENDING` dentro de `NonCancellable`. Es decir, el efecto prometido (no perder el capítulo) está cubierto por la cancelación, no por un método `onTimeout` inexistente ✅.
- ⚠️ `MediaMuxer` **no tiene API de capítulos**: el M4B con capítulos (v2) se escribirá con **mp4parser 1.9.56** (Apache-2.0), que Media3 1.11.0 ya sabe leer — o escribiendo los átomos a mano en JVM puro, que es lo que hace candela (`docs/estudio-candela.md` §5). **Nada de ffmpeg**: ffmpeg-kit está retirado y su sucesor no publica binarios.
- Al importar, `takePersistableUriPermission` es **obligatorio**: sin él, el permiso del libro se pierde al cerrar la app.

**Criterio de aceptación.**
- `07 - Legion.epub` (tu libro más pequeño, 0,4 MB) convertido **de principio a fin** con audio audible y continuo.
- Interrumpir la conversión a mitad (matar la app), reabrir → continúa donde quedó, sin repetir capítulos hechos.
- El auditado pesa **≤ 20 MB por hora**.
- El sidecar cuadra: la última frase termina a ±1 s de la duración del fichero.

**Por qué ahora.** Es el paso que convierte "un TTS suelto" en "una app que produce audiolibros". Y valida la promesa completa (texto → audio en disco) antes de invertir en UI.

---

### Fase 4 — Biblioteca

**Entregable.** La pantalla principal de verdad: importar, ver, ordenar, buscar, filtrar, editar metadatos.

**Estado real (2026-09-12) — implementada y verde en el S23.** Room **v2** completo (`Book`, `Chapter`, `Progress`, `Bookmark`, `Collection`/`Tag`, `Voice`, `ListeningSession` + FK de `ConversionJob`) con **migración manual v1→v2** (recrea `conversion_jobs` y conserva la cola). Importación SAF múltiple de EPUB y PDF con metadatos, portada EPUB real (`EpubCover`) y PDF con *placeholder*, duplicados por SHA-256 y política conservar/sobrescribir; portadas propias con `BitmapFactory`+`LruCache` (sin Coil). Biblioteca con rejilla 3 columnas, orden/filtros/búsqueda resueltos en SQL, detalle, edición de metadatos con etiquetas/colecciones y catálogo de voces (importar/borrar/predeterminada). `:data` **59/59** (DAO, migración, voces, audios) y `:app` **69/69** en el S23. ⚠️ **Pendiente:** aceptación manual de la UX a escala real (los 42 EPUB importados de una vez desde el teléfono).

Trabajo: Room completo (`Book`, `Chapter`, `Collection`/`Tag`, `ConversionJob`), importación por SAF con extracción de metadatos y portada, rejillas/estanterías, orden por autor/serie/reciente, búsqueda, filtros por estado (sin convertir / convirtiendo / listo / escuchado), favoritos, y **pantalla de descarga de voces** con tamaños y borrado.

**Criterio de aceptación.** Importar los **42 EPUB** de una vez y navegar por ellos con carátula, autor y serie sin que la lista tartamudee; encontrar cualquier libro por búsqueda en < 1 s; cambiar de orden sin recargar.

**Por qué después de la fase 3.** Porque Q10 avisa del riesgo real: si empiezas por la UI bonita, la app se ve acabada cuando todavía no sirve para nada y la motivación se cae. El motor primero.

---

### Fase 5 — Reproductor y read-along

**Entregable.** La app funciona con la pantalla apagada y en segundo plano, y resalta la frase que se está leyendo.

**Estado real (2026-09-12/13) — implementada y verde en el S23; escucha larga pendiente.** Parser del sidecar (`SidecarJson`) e `ReadAlongIndex` (búsqueda binaria) en `:core`, JVM puro. `PlaybackService` con **Media3 1.11.0 `MediaSessionService`** + FGS `mediaPlayback`, cola de capítulos `DONE` y restauración `setMediaItems(items, index, positionMs)` desde `ProgressEntity` (Media3 no persiste posición); guardado cada 5 s, en pausa y en cambio de capítulo. Reproductor Portada ⇄ Read-along con 0,5×–3×, temporizador de apagado (con fundido opcional), hojas de capítulos y cola. Read-along con frase activa resaltada, tap-para-saltar y auto-scroll que cede a los 4 s. Marcadores con nota, «Continuar escuchando» real en biblioteca, mini-player y registro de `ListeningSession`. La suite `:app` del S23 (69/69) incluye reproductor, read-along, marcadores y cola. ⚠️ **Pendiente:** la aceptación de **30 minutos con la pantalla apagada** y la comprobación ±300 ms al volver.

Trabajo: `MediaSessionService` + `mediaPlayback` (fin del corte con pantalla apagada del prototipo), cola de capítulos, velocidad 0,5×–3×, temporizador de apagado, rebobinado al reanudar, marcadores con nota, resaltado de la frase activa desde el sidecar (búsqueda binaria por `currentPosition`), *tocar una frase te lleva a su segundo*, auto-scroll que se rinde si el usuario está leyendo. ⚠️ Media3 **no** guarda la posición de escucha: se restaura con `setMediaItems(items, índice, posiciónMs)` desde Room.

**Criterio de aceptación.** Escuchar 30 minutos con la pantalla apagada, sin cortes ni saltos; al volver, la frase resaltada coincide con lo que suena (± 300 ms); tocar una frase cualquiera salta a ese punto.

**Por qué al final.** El read-along depende de los sidecars (fase 3) y de la biblioteca (fase 4). Antes de eso no hay sobre qué resaltar.

---

### Fase 6 — Pulido

Saltar silencios, ecualizador, estadísticas e historial de escucha, diccionario de pronunciación editable, conversión de varios libros en cola, ajustes de caché, y — si aún lo quieres — **export M4B** con capítulos.

**Estado real (2026-09-13) — implementada y verde en el S23; criterios de escucha pendientes.** Estadísticas e historial con agregados SQL sobre `listening_sessions` (total, racha, promedio, ranking y barras). Diccionario de pronunciación editable (códec JSON propio en `:core`, persistido en DataStore) que se aplica en la **próxima conversión**. Saltar silencios (`setSkipSilenceEnabled`) y EQ/BassBoost sobre la sesión propia, con degradación honesta si el dispositivo no los soporta. Caché configurable **LRU 4 GB** con botón anclar, `JobState.EVICTED` (aditivo, sin migración) y reconversión de liberados. Cola de conversión multilibro con pausar/reanudar/reintentar y selección múltiple desde la biblioteca. **M4B con capítulos queda en v2** (decisión documentada en `ARQUITECTURA.md` §5/§12). ⚠️ **Pendiente:** comprobar de oído la regla `Fulgrim → Fúlgrim` tras reconvertir y que EQ/silencios no rompen el read-along.

---

### Fase 7 — Importar por carpeta, Gutenberg (Gutendex), voces en línea y modo lectura

**Entregable.** Importar una carpeta entera por SAF (no solo ficheros sueltos), buscar y descargar libros de dominio público de **Project Gutenberg (Gutendex)** con copia visible en el dispositivo, descargar y previsualizar voces sherpa-onnx desde sus fuentes oficiales con checksum, y leer el texto de EPUB/PDF en una pantalla de lectura con salto al audio por párrafo.

**Estado real (2026-09-13/14) — implementada y verde en el S23 en su cierre original; los cambios posteriores (Gutendex, voces ampliadas, captura externa) aún no se han vuelto a probar en dispositivo ⚠️.**

- **Importación por carpeta:** `OPEN_DOCUMENT_TREE` → barrido recursivo de `.epub`/`.pdf` (sin ciclos, ignora ocultos), dedupe SHA-256 y un fallo por fichero no detiene el resto; la UI muestra «Buscando EPUB y PDF…» y se puede cancelar. `CarpetaScanner` se prueba en JVM con un listador falso y el adaptador SAF `DocumentFile` tiene instrumentado escrito.
- **Gutenberg (Gutendex) + descarga de dominio público:** búsqueda en `https://gutendex.com/books/` **sin API key** (JSON): `search=`, `languages=` (chips con **español por defecto**), `topic=`, `sort=popular|ascending|descending|random` y paginación con `page=` / `next` del catálogo («Cargar más»). El resultado trae **URLs directas** de EPUB/HTML/TXT; la tarjeta muestra autores/temas/descargas y ofrece «Descargar EPUB» o «Sin EPUB» (deshabilitado). La descarga reutiliza `BookDownloader` (URL directa, `Range`, tamaño, espacio) → alta en la biblioteca + copia en **`Download/Audilibros/`** + «Guardar en…». Verificado en vivo: `?languages=es` → **920 libros** (2026-09-14). El código y los tests de Open Library **se eliminaron**; se conserva la infraestructura compartida (`DescargadorHttp`, `BookImporter`, `BibliotecaPublica`, `EspacioEnDisco`, `MensajeDeRed`, ritmo de peticiones).
- **Voces en línea:** catálogo ampliado a **27 voces en español** (25 assets `vits-piper-es*` del release `tts-models` de k2-fsa con `sha256`/tamaño del asset + 2 `mls_*` que solo publica el mirror HuggingFace), con **búsqueda por texto y filtros de país y género** (país derivado del id; género solo cuando es evidente, resto «sin dato»); **muestra MP3** en streaming desde `rhasspy/piper-voices` (**20 con muestra verificada, 7 sin** → «sin vista previa», sin inventar audio) y descarga con progreso/cancelación/checksum y extracción tar.bz2 con **commons-compress 1.28.0**. `User-Agent` propio `Audilibros/0.1 (Android; https://github.com/artur282)`.
- **Modo lectura:** `PantallaLector` extrae el texto del origen (EPUB/PDF) una vez y lo cachea en `filesDir/read/<bookId>/<cap>.json`; tipografía persistida en DataStore (`lectura_tamano_sp`, `lectura_interlineado`) y «Escuchar desde aquí» por párrafo con `playFrom` y el `startMs` del sidecar.
- **Captura global de cierres:** el manejador escribe `filesDir/crashes/crash-<timestamp>.txt` **y** una copia en `getExternalFilesDir("crashes")` (extraíble con `adb` aunque el APK sea un release no depurable); escritura síncrona (`fd.sync()`), cola de logcat best-effort y delegación en el manejador anterior.
- **Fix FGS (causa raíz real de un cierre):** `InvalidForegroundServiceTypeException: Starting FGS with type none … targetSDK=36` en el `SystemForegroundService` de WorkManager; el `ForegroundInfo` se construye **siempre con `FOREGROUND_SERVICE_TYPE_MEDIA_PROCESSING` desde API 29** (constructor de 2 argumentos en 26–28) en las tres llamadas del worker, con tests de regresión; reproducido en el S23 (RED) y verificado (GREEN) + manifiesto fusionado con tipo `0x2000`.
- **Red:** `INTERNET` **solo** para descargas manuales (libros, voces y muestras); auditoría de fase 7 con **0 llamadas de red** en `:core`, `:tts`, conversión y reproducción. Sin analytics.
- **Bugfixes del dueño (resueltos):** fallos tipados «sin texto»/cero samples + refresco de cola al convertir (los capítulos recién convertidos ya reproducen; el 0:00 era una portadilla válida de ~893 ms) y el «duplicado» de biblioteca (era el mismo libro en carrusel y rejilla), con infraestructura de identidad/merge.
- **Verificación:** última ola completa de dispositivo documentada `:tts` **17/17** · `:data` **60/60** · `:app` **104/104** (captura de cierres), 0 *skipped*; el fix FGS posterior se validó con la clase aislada (RED→GREEN) y manual en el S23. JVM: `:data` **72** + `:app` **374** = **446** en la verificación del fix (0 fallos), con `:core` **217** (1 *skipped* de corpus) y `:tts` **35** del mismo día. ⚠️ Los XML de JVM son anteriores a las fuentes de Gutendex y no hay corrida de dispositivo tras la ampliación de voces ni la captura externa; los **2 fallos JVM de `descargas/`/`gutendex/`** detectados el 2026-09-14 quedaron **corregidos** (la fase `DESCARGANDO` se emitía dos veces; tests verdes).
- ⚠️ **Pendiente:** aceptación manual con el dueño de los cuatro flujos (carpeta, Gutenberg, voces, lector), `07 - Legion.epub` completo, 30 min con la pantalla apagada, **re-correr las suites/APK con los últimos cambios (sin teléfono ahora)** y commit.

---

### Fase 8 — Rediseño UI según láminas (2026-09-14)

**Entregable.** Las pantallas dejan de ser funcionales y pasan a seguir las
láminas de `pantallas/**`: tipografía Roboto Flex del DESIGN.md, kit de
componentes propio, portadas con Coil 3, degradado con Palette en el
reproductor, marca (logo e iconos) y notificaciones con identidad.

**Estado real (2026-09-14) — implementada; aceptación visual pendiente.**
- Fundaciones: `ui/kit/` (chips, badges, botones, hojas, estados vacíos,
  shimmer propio), tipo con Roboto Flex empaquetada (OFL) y la escala del
  DESIGN.md; 158 iconos Material Symbols Rounded generados por script; Coil
  3.6.2 y Palette 1.0.0 (versiones verificadas en sus repos).
- 28 láminas cubiertas: Biblioteca, Detalle, Reproductor, Read-along, hojas,
  Voces/conversión, Estadísticas, Ajustes, Diccionario, Lector, Gutenberg,
  MiniPlayer y notificaciones.
- Pantallas nuevas: **Colecciones y etiquetas** y **Primer arranque**
  (bienvenida + permiso de notificaciones con flag en DataStore).
- Marca: logo de cabecera, iconos adaptativos (incluido monocromo) y el icono
  pequeño de la notificación de reproducción (Media3 con canal propio).
- Verificación: `:app:assembleDebug` verde; JVM de `:app` verde (los 2 fallos de `descargas/`/`gutendex/` se corrigieron el 2026-09-14); instrumentados **actualizados y compilados**, sin ejecutar (sin teléfono).
- ⚠️ **Pendiente:** aceptación visual en el S23 pantalla a pantalla contra
  `screen.png` y la ejecución de los instrumentados en el dispositivo.

---

## 4. Ritmo y prioridades

- **El tiempo no es una restricción (Q10):** se avanza cuando se pueda. Lo que sí es una regla es **no dejar una fase a medias**: cada fase se cierra con su criterio de aceptación o no se abre la siguiente.
- Sesiones de **2–3 h**, **3–5 veces por semana**. Cada sesión empieza leyendo `PLAN.md` y termina anotando en él qué quedó hecho y qué quedó a medias.
- **Antes de NexusBoard/Cortex.** Este proyecto es el que está en marcha; empezar otro antes de la fase 3 garantiza no tener ninguno de los dos.
- **Un commit por hito de fase**, con mensaje en castellano, y `git init` desde el primer día (Q7): el historial es parte del portafolio.
- Los documentos del repo (`PLAN.md`, `ARQUITECTURA.md`, `INVESTIGACION.md`, `GLOSARIO.md`) se actualizan **en el mismo commit** que el código que los invalida.

---

## 5. Licencia y reglas de honestidad

- **Licencia del repo: GPL-3.0 (Q21).** Razón técnica, no ideológica: Piper arrastra `espeak-ng` (GPL-3) dentro de sherpa-onnx. Como esto no se distribuye, no habría obligación legal — pero licenciar GPL-3 desde el principio es gratis y evita bloqueos si algún día quieres publicarlo.
- La app de referencia `techempower-org/candela` es GPL-3: **se lee para aprender y se cita; no se copia código**.
- Cada decisión técnica en `INVESTIGACION.md` lleva fuente o medición. Lo no verificado se marca como ⚠️ inferencia.
- Nada de datos inventados en los informes: si una cifra no está medida, se dice "no medido".

---

## 6. Lo que necesito de ti en cada fase

| Fase | Lo que solo puedes hacer tú |
|---|---|
| 0 | Instalar los componentes del SDK y conectar el S23 (esta guía te lleva de la mano) |
| 1 | Decirme si una frase larga se corta raro al leerla |
| 2 | **Escuchar** y decir si suena bien de verdad |
| 3 | Elegir con qué libro empezar (propuesta: `07 - Legion.epub`) |
| 4 | Importar tu biblioteca real y decir qué echas de menos |
| 5 | Escuchar de camino a algún sitio y contar dónde se rompe |
| 6 | Tirada larga: oír el libro entero sin abrir la boca |

---

## 7. Decisiones cerradas (referencia rápida)

| # | Decisión |
|---|---|
| Q1 | Herramienta personal + portafolio; repo público; **sin Play Store** en v1 |
| Q2 | Objetivo de pruebas: **Samsung Galaxy S23** |
| Q3 | Alcance: bloques A + B + C |
| Q4/Q9 | **v1** |
| Q5 | Motor TTS neuronal on-device, en español, licencias permisivas → investigado |
| Q6 | La fontanería Android la escriben los agentes; Luis aprende sobre la marcha |
| Q7 | Paquete de documentos `.md` + `git init` desde el principio, commits por fase |
| Q8 | **Sin OCR**: un PDF escaneado se avisa, no se convierte en basura |
| Q10 | Ritmo abierto; el proyecto va **antes** que NexusBoard |
| Q11 | Castellano y latino, voces de hombre y mujer, elegibles por libro |
| Q12 | Prioridad: **el motor**, no la UI |
| Q13 | El prototipo Flutter fue **eliminado**: se conservan las conclusiones, no el código |
| Q14 | **Read-along por frase** en v1 |
| Q15 | 28 GB libres en el teléfono |
| Q16 | El desarrollo se hace **en Android Studio** |
| Q17 | **A + D**: sherpa-onnx in-process + TTS del sistema como reserva |
| Q18 | La elección de voces la hago yo → §6.4 de `ARQUITECTURA.md` |
| Q19 | **A**: Ogg/Opus 32 kbps con reserva AAC, un fichero por capítulo |
| Q20 | Caché por capítulo con límite configurable y botón "anclar" |
| Q21 | Licencia **GPL-3.0** + **minSdk 26** con detección de Opus en runtime |
| Q22 | Estudio a fondo de la app de referencia → `INVESTIGACION.md` |
