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
| SDK de Android | ✅ **instalado (2026-09-10)**: `platforms;android-37.0` (+ revision 2), `build-tools;36.0.0`, `platform-tools` → **`adb 37.0.1` funcionando**, `sources`, y `emulator` (inerte: **sin imagen de sistema**, no arranca). ⚠️ Sin `cmdline-tools` → no hay `sdkmanager` por consola |
| Discos | ✅ C: 220 GB libres · G: 209 GB libres |
| Espacio en el teléfono | 28 GB libres (Q15) |
| Biblioteca | ✅ **42 EPUB** en `Documents/ebooks` (0,4–3,5 MB, saga Horus Heresy numerada 07–58) + **9 PDF** en 3 subcarpetas de `Documents/libros` (Habla / Seducción / Social) |
| Corpus PDF | ✅ Los 9 PDF **tienen capa de texto** (ya extraídos a `.md` con pymupdf) → el camino PDF es viable, no hay que escanear nada |
| Motor de voz | ✅ Disponible ahora mismo: **sherpa-onnx v1.13.8**, asset `sherpa-onnx-v1.13.8-android.tar.bz2` |
| Informes de investigación | ✅ Los dos grandes llegaron: **TTS** (25 KB) y **arquitectura** (48 KB, al tercer intento tras dos muertes por el guardrail) |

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

**Entregable.** SDK instalado ✅, teléfono conectado ⏳, proyecto Compose que arranca en el S23 ⏳ (ya compila y genera APK ✅), repo con `git init` y primer commit ✅.

**Estado real (2026-09-10) — escrito y verificado compilando:** el esqueleto Gradle completo está en el repo: 4 módulos (`:app`, `:core`, `:data`, `:tts`), `:core:test` **11/11 tests verdes**, `:app:assembleDebug` → `app-debug.apk` de **12 MB** (`com.artur282.audilibros`, `targetSdk 36`, lanzador `MainActivity`). Falta sólo el paso humano: conectar el S23.

Pasos concretos:
1. ~~SDK Manager → `SDK Platform` + `Build-Tools` + `Platform-Tools`~~ ✅ **HECHO (2026-09-10)**. Quedó: `platforms;android-37.0`, `build-tools;36.0.0`, `platform-tools`, `sources`. Matices verificados:
   - ⚠️ **No hay `cmdline-tools`** → no existe `sdkmanager` por consola. Sólo hace falta si quieres instalar SDKs sin abrir el IDE o montar CI (fase 6). Se instala en un clic cuando llegue el momento.
   - ⚠️ Se instaló el **`emulator` pero sin imagen de sistema** → no arranca. **No se necesita**: el dispositivo de pruebas es el S23. Si algún día quieres emulador, son ~2 GB más de imagen — no ahora.
   - **NDK: NO** (el AAR de sherpa-onnx ya trae las `.so` arm64). Correcto no haberlo puesto.
   - **`compileSdk = 37`** (es la plataforma que hay) pero **`targetSdk = 36`**: compilar contra lo último y declarar comportamiento de Android 16. `minSdk = 26`. Si Gradle pide `build-tools;37.x`, se instala con un clic y se anota aquí.
   - **App ID: `com.artur282.audilibros`** (tu handle de GitHub, verificado en el remoto de `odoo-sgu`). **No se cambia después** sin desinstalar.
2. Rutas: dejar el SDK donde está (`C:\Users\Luis\AppData\Local\Android`) y el proyecto en `C:\Users\Luis\Documents\Desarrollo\audilibros` (renombrada el 2026-09-10 desde `audilibros apk`: el espacio en la ruta es un footgun clásico de Android — escapes en `local.properties`, NDK/CMake, scripts. Git no se enteró del renombrado).
3. En el S23: Ajustes → Acerca del teléfono → **Número de compilación ×7** → activar **Depuración USB**; conectar por cable y aceptar la huella.
4. Windows → Herramientas del sistema → **Depuración de dispositivos**: elegir siempre **Modo MTP**. Por ahora se hará por cable (más fiable para depurar; la conexión inalámbrica queda como comodidad futura).
5. Verificar: `adb devices` debe listar el S23 como `device` (no `unauthorized`).

**Criterio de aceptación.** `adb devices` lista el S23; la app vacía compila y se instala en el teléfono desde Android Studio; el repo tiene su primer commit.

**Por qué primero.** Porque es el único paso que no depende de ninguna decisión y bloquea todo lo demás.

---

### Fase 1 — Núcleo puro en el PC (el corazón, sin Android)

**Entregable.** Módulo `:core` (Kotlin/JVM, sin `android.*`) + **tests verdes** que, dado un EPUB y un PDF reales, produzcan `List<Utterance>`.

Trabajo:
- Lector EPUB: Readium (`readium-shared` + `readium-streamer`, BSD-3, Maven Central ✅) para contenedor, TOC y metadatos. **Spike de 2 h**: ¿el API de contenido de Readium o parsear el HTML del *spine* con Jsoup? Se decide con una tabla de dos columnas (calidad del texto / líneas de código) y se escribe la decisión en `INVESTIGACION.md`.
- Lector PDF: `pdfbox-android` 2.0.27.0, página a página, `PDFTextStripper` con orden por posición, y el *outline* para los capítulos. Sin capa de texto → estado `NEEDS_OCR` y aviso.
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

Trabajo:
- Descargar el AAR (`sherpa-onnx-v1.13.8-android.tar.bz2` ✅), poner las `.so` en `jniLibs/arm64-v8a`, y la primera llamada a `OfflineTts`.
- Modelo `es_ES-davefx-medium` (la que ya tienes, ~63 MB) con sus **tres piezas** (§6.3 de `ARQUITECTURA.md`).
- `AudioTrack` propio con buffer grande + **prefetch de la frase siguiente** mientras suena la actual.
- Instrumentación: log de timestamps por frase → **hueco medido**. Y medida del **RTF** en el S23 (tiempo de CPU por segundo de audio generado), que decide si la conversión es viable.

**Criterio de aceptación.** 60 segundos de lectura continua **sin un solo hueco > 250 ms**, medido por log, no a oído. RTF medido y anotado en `INVESTIGACION.md` (referencia: 0,357 en una Raspberry Pi 4 con 4 hilos ✅, la razón por la que un móvil de 2023 debe ir bastante mejor).

**Por qué antes de la conversión.** Porque si la voz no suena bien, o el motor no arranca, todo lo demás sobra. Es la incógnita más grande del proyecto y se resuelve en una tarde, no en tres semanas.

---

### Fase 3 — Convertir y guardar

**Entregable.** Un capítulo real convertido a fichero, con su sidecar de frases, reanudable y cancelable.

Trabajo:
- Encoder: **Opus/Ogg 32 kbps mono** si `SDK_INT >= 29`, si no **AAC/M4A** (§5).
- `MediaMuxer` (o escritura propia de páginas Ogg si el muxer da guerra) → un fichero por capítulo + `sidecar.json` con `startMs/endMs` por frase (§9).
- `WorkManager` + servicio en primer plano `foregroundServiceType="mediaProcessing"` ✅ con notificación de progreso real.
- Estado en Room (`ConversionJob`), fichero `.part` → renombrado atómico, y **`onTimeout` implementado** por el límite de **6 h por cada 24 h** que impone la plataforma ✅.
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

Trabajo: Room completo (`Book`, `Chapter`, `Collection`/`Tag`, `ConversionJob`), importación por SAF con extracción de metadatos y portada, rejillas/estanterías, orden por autor/serie/reciente, búsqueda, filtros por estado (sin convertir / convirtiendo / listo / escuchado), favoritos, y **pantalla de descarga de voces** con tamaños y borrado.

**Criterio de aceptación.** Importar los **42 EPUB** de una vez y navegar por ellos con carátula, autor y serie sin que la lista tartamudee; encontrar cualquier libro por búsqueda en < 1 s; cambiar de orden sin recargar.

**Por qué después de la fase 3.** Porque Q10 avisa del riesgo real: si empiezas por la UI bonita, la app se ve acabada cuando todavía no sirve para nada y la motivación se cae. El motor primero.

---

### Fase 5 — Reproductor y read-along

**Entregable.** La app funciona con la pantalla apagada y en segundo plano, y resalta la frase que se está leyendo.

Trabajo: `MediaSessionService` + `mediaPlayback` (fin del corte con pantalla apagada del prototipo), cola de capítulos, velocidad 0,5×–3×, temporizador de apagado, rebobinado al reanudar, marcadores con nota, resaltado de la frase activa desde el sidecar (búsqueda binaria por `currentPosition`), *tocar una frase te lleva a su segundo*, auto-scroll que se rinde si el usuario está leyendo. ⚠️ Media3 **no** guarda la posición de escucha: se restaura con `setMediaItems(items, índice, posiciónMs)` desde Room.

**Criterio de aceptación.** Escuchar 30 minutos con la pantalla apagada, sin cortes ni saltos; al volver, la frase resaltada coincide con lo que suena (± 300 ms); tocar una frase cualquiera salta a ese punto.

**Por qué al final.** El read-along depende de los sidecars (fase 3) y de la biblioteca (fase 4). Antes de eso no hay sobre qué resaltar.

---

### Fase 6 — Pulido

Saltar silencios, ecualizador, estadísticas e historial de escucha, diccionario de pronunciación editable, conversión de varios libros en cola, ajustes de caché, y — si aún lo quieres — **export M4B** con capítulos.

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
