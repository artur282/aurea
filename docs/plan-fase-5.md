# Plan de implementación — Fase 5 (reproductor y read-along)

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** la app suena de principio a fin con la pantalla apagada y en segundo plano, con la frase activa resaltada (±300 ms) y salto por toque, más velocidad 0,5×–3×, temporizador, cola por capítulos y marcadores con nota.

**Architecture:** `:core` gana el parser del sidecar (el contrato ya lo escribe `ChapterSidecar.toJson`; JVM puro, sin dependencias) y `ReadAlongIndex` (búsqueda binaria por `currentPosition`). `:app` monta Media3 1.11.0: `MediaSessionService` en primer plano `mediaPlayback`, cola con los capítulos `DONE` de `conversion_jobs`, y restauración de `(índice, positionMs)` desde `ProgressEntity` con `setMediaItems(items, index, positionMs)` (Media3 no persiste posición). La pantalla del reproductor se transforma (Portada ⇄ Read-along) y los marcadores reutilizan `BookmarkEntity`/`BookmarkRepository` (Room v2, sin migración).

**Tech Stack:** Media3 1.11.0 (ExoPlayer + Session; versión ya verificada, faltan las entradas de librería en el catálogo) · Room 2.8.5 · Compose BOM 2026.09.00 · sidecar JSON propio (sin dependencias nuevas en `:core`).

## Global Constraints

- `:core` sigue sin `android.*`; parser e índice en TDD con `./gradlew :core:test`.
- Media3 se añade al catálogo (`androidx-media3-exoplayer`, `androidx-media3-session`) con `version.ref = "media3"` (1.11.0 ya verificado en Google Maven); no se cambia ninguna versión existente.
- El servicio declara `android:foregroundServiceType="mediaPlayback"` y el permiso `FOREGROUND_SERVICE_MEDIA_PLAYBACK`; sin ellos `MediaSessionService` no arranca en Android 14+.
- Media3 **no** guarda la posición: restaurar con `setMediaItems(items, index, positionMs)` desde `ProgressEntity`; guardar cada ≈ 5 s, al pausar y al cambiar de capítulo.
- Rutas: única verdad `ConversionJobEntity.audioPath`/`sidecarPath` (absolutas; hoy `filesDir/audio/<bookId>/…` según `ConversionStorage`, ARQUITECTURA §11). El audio y su sidecar se leen de ahí; no se duplica nada.
- El texto del read-along sale del sidecar (frases ya normalizadas, que es exactamente lo que suena); reconstruir el original con `charStart/charEnd` queda fuera de v1.
- UI según `docs/diseno-ui.md` §4–5: el reproductor se transforma (pestañas Portada | Read-along), sin pestañas inferiores, M3 oscuro ámbar, marcadores con nota.
- WORKING MODE (decisión del dueño, 2026-09-12): cada tarea corre solo JVM tests + `:app:assembleDebug` + `:app:compileDebugAndroidTestKotlin`; los instrumentados se **escriben** y se ejecutan en la oleada final de dispositivos.
- Sin red, sin OCR, sin permisos nuevos salvo los de reproducción; docs en el mismo commit que el código que invalidan y sin commits sin autorización.

## Estructura de ficheros

```
core/.../model/SidecarJson.kt + core/src/test/.../SidecarJsonTest.kt
core/.../readalong/ReadAlongIndex.kt + core/src/test/.../ReadAlongIndexTest.kt
gradle/libs.versions.toml · app/build.gradle.kts · app/src/main/AndroidManifest.xml
app/.../playback/PlaybackQueue.kt · PlaybackService.kt · PlaybackConnection.kt
app/.../player/PlayerViewModel.kt · PantallaReproductor.kt · ReadAlongViewModel.kt · ReadAlongView.kt
app/.../player/HojaVelocidad.kt · HojaTemporizador.kt · HojaCapitulos.kt · HojaCola.kt
app/.../player/MarcadoresViewModel.kt · HojaMarcador.kt · ListaMarcadores.kt
app/.../ui/AudilibrosAppShell.kt · app/.../biblioteca/PantallaDetalleLibro.kt
app/.../biblioteca/BibliotecaViewModel.kt · CarruselContinuar.kt · data/.../LibraryQuery.kt
data/.../settings/SettingsRepository.kt · app/src/androidTest/.../playback/… · player/…
```

**UI de referencia (láminas ya dibujadas):** `pantallas/reproductor_cl_sico_portada_audilibros` (portada, transporte ±10/30 s, slider, fila Velocidad · Sueño · Capítulos · Voz · Marcadores) · `pantallas/reproductor_read_along_audilibros` (frase resaltada, resto atenuado, chip "Auto-scroll activo", tap-para-saltar) · `pantallas/modal_cola_de_reproducci_n_audilibros` · `pantallas/modal_ndice_de_cap_tulos_audilibros` (renombrar a `modal_indice_de_capitulos`) · `pantallas/marcadores_y_notas_ficciones` + `pantallas/modal_crear_marcador_y_nota_audilibros` (sin Obsidian ni "IA") · `pantallas/modal_velocidad_y_temporizador_audilibros` y `pantallas/modal_temporizador_de_apagado_audilibros`.

---

### Tarea 1: Parser del sidecar + `ReadAlongIndex` (`:core`, JVM)

**Files:** `core/.../model/SidecarJson.kt`, `core/.../readalong/ReadAlongIndex.kt`; tests `core/src/test/.../model/SidecarJsonTest.kt`, `core/src/test/.../readalong/ReadAlongIndexTest.kt`.

**Interfaces:** Consumes `ChapterSidecar.toJson()` (fase 3) como contrato. Produces `SidecarJson.parse(json: String): ChapterSidecar` (deshace `\" \\ \b \f \n \r \t` y `\u00XX`, tolera espacios, ignora campos desconocidos, lanza `SidecarFormatException` con contexto si está corrupto); `ReadAlongIndex.of(sidecar): ReadAlongIndex`; `activeIndexAt(positionMs): Int?` (mayor `startMs <= positionMs`; `null` antes de la primera; los huecos resuelven a la anterior); `startMsOf(index): Long`; `paragraphs(): List<ReadAlongParagraph>` (`index`, `utterances` en orden).

- [x] Tests primero: ida y vuelta `toJson → parse` (acentos, comilla, barra, `\n`, `\u0001`, lista vacía); JSON corrupto → excepción explícita; bordes `0 ms`, `startMs` exacto, `endMs`, huecos, posición final; agrupación por `para`.
- [x] `./gradlew :core:test` verde (rojo antes de implementar: TDD).
- [x] Sin dependencias nuevas ni `org.json`: parser a mano.

### Tarea 2: Servicio de reproducción (Media3 + `mediaPlayback`)

**Files:** `gradle/libs.versions.toml`, `app/build.gradle.kts`, `app/src/main/AndroidManifest.xml`, `app/.../playback/PlaybackQueue.kt`, `PlaybackService.kt`, `PlaybackConnection.kt`; instrumentado `app/src/androidTest/.../playback/PlaybackQueueTest.kt`.

**Interfaces:** Produces `PlaybackQueue.of(bookId, jobs, chapters, progress): PlaybackQueue` (items ordenados de capítulos `DONE`, `startIndex` y `startPositionMs` del `ProgressEntity`); `PlaybackConnection(context)` con `play(bookId)`, `toggle()`, `seekTo(ms)`, `next()/previous()`, `setSpeed(Float)`, `seekToChapter(index)`, `state: StateFlow<PlayerUiState>`.

- [x] Catálogo: `androidx-media3-exoplayer` y `androidx-media3-session` con `version.ref = "media3"`; `@UnstableApi` donde la API lo exija.
- [x] `PlaybackService : MediaSessionService` con `ExoPlayer` + `MediaSession`, `onGetSession`, `onDestroy` libera; manifiesto: permiso `FOREGROUND_SERVICE_MEDIA_PLAYBACK` y `<service android:name=".playback.PlaybackService" android:foregroundServiceType="mediaPlayback" android:exported="true">` con el `intent-filter` de `androidx.media3.session.MediaSessionService`.
- [x] Restauración: `setMediaItems(items, startIndex, startPositionMs)` + `prepare()`; sin progreso, capítulo 0. Al empezar, `BookRepository.touchLastOpened`.
- [x] Guardado: `ProgressRepository.save(bookId, chapterIndex, sentenceIndex, positionMs)` cada `SAVE_INTERVAL_MS = 5000`, en pausa/parada y en `onMediaItemTransition`; `sentenceIndex` desde `ReadAlongIndex` del capítulo. *(+ `onDestroy` con `runBlocking`; + `ListeningSessionRecorder`.)*

### Tarea 3: Pantalla del reproductor (Portada ⇄ Read-along)

**Files:** `app/.../player/PlayerViewModel.kt`, `PantallaReproductor.kt`, `HojaVelocidad.kt`, `HojaTemporizador.kt`, `HojaCapitulos.kt`, `HojaCola.kt`; `app/.../ui/AudilibrosAppShell.kt`; `data/.../settings/SettingsRepository.kt`.

**Interfaces:** Consumes `PlaybackConnection` (T2), `ChapterRepository`, `ConversionJobRepository.observeJobsForBook`, `ProgressRepository`, `SettingsRepository`. Produces `PlayerUiState(bookId, capítulo, título, posiciónMs, duraciónMs, isPlaying, speed, sleepRestante)`; `onPlayPause/onSeekTo/onNext/onPrevious/onSpeed/onSleep/onCapitulo/onCola`; `Ruta.Reproductor(bookId)` en el shell.

- [x] Cabecera "Reproductor" y pestañas Portada | Read-along; transporte ±10/30 s, prev/next, slider con tiempos de figuras tabulares y fila Velocidad · Sueño · Capítulos · Cola · Marcadores (lámina `reproductor_cl_sico_portada_audilibros`). *(+ mini-player en el shell, T6.)*
- [x] Velocidad 0,5×–3× con `player.setPlaybackParameters(...)` (chips de la lámina, con extremos 0,5× y 3× como pide `diseno-ui.md` §5); velocidad por defecto y rebobinado al reanudar (5/10/15/30 s) persistidos en DataStore.
- [x] Temporizador de apagado (5/15/30/45/60 min y "fin de capítulo") en `PlayerViewModel`: cuenta atrás que pausa al llegar a cero. *(Cierre: `ReproductorViewModel`; fundido opcional en los últimos 30 s sólo con temporizador por minutos.)*
- [x] Hojas de capítulos y cola: sólo capítulos `DONE` navegables, actual resaltado, tap → `seekToChapter`; `PENDING`/`RUNNING` muestran estado y no navegan.

### Tarea 4: Read-along (frase activa, tap para saltar, auto-scroll que cede)

**Files:** `app/.../player/ReadAlongViewModel.kt`, `ReadAlongView.kt`; instrumentado `app/src/androidTest/.../player/ReadAlongTest.kt`.

**Interfaces:** Consumes `SidecarJson.parse` + `ReadAlongIndex` (T1), posición de `PlaybackConnection` (T2), `ConversionJobEntity.sidecarPath`. Produces `ReadAlongUiState(paragraphs, activeIndex, activeParagraph, autoScroll)`; `onFraseTap(startMs)`, `onAutoScroll(bool)`; `ReadAlongView(state, positionMs, onFraseTap)`.

- [x] Cargar el sidecar del capítulo en `Dispatchers.IO` (`File(sidecarPath).readText()`); si falta o no parsea, aviso honesto y sin resaltado (no se inventa texto).
- [x] `LazyColumn` de párrafos (lámina `reproductor_read_along_audilibros`): párrafo activo a plena opacidad, resto atenuado; frase activa con fondo `primaryContainer`; tap en cualquier frase → `player.seekTo(utterance.startMs)`. *(Cierre: `LinkAnnotation.Clickable` con `startMs`; párrafo activo con `semantics { selected }`.)*
- [x] Auto-scroll: `animateScrollToItem(activeParagraph)` sólo sin interacción del usuario; al arrastrar se desactiva, aparece el chip "Auto-scroll pausado" y se reactiva a los 4 s sin tocar (o al pulsar el chip). *(Cierre: máquina pura `CesionAutoScroll`, 4.000 ms exactos.)*

### Tarea 5: Marcadores con nota

**Files:** `app/.../player/MarcadoresViewModel.kt`, `HojaMarcador.kt`, `ListaMarcadores.kt`; `PantallaReproductor.kt` y `app/.../biblioteca/PantallaDetalleLibro.kt` (botón Marcadores); test JVM del ViewModel.

**Interfaces:** Consumes `BookmarkRepository.add/observeForBook/delete` y `BookmarkEntity` (ya en Room v2; **sin migración**). Produces `MarcadoresViewModel(bookId)` con `marcadores: StateFlow<List<BookmarkEntity>>`, `onCrear(sentenceIndex, positionMs, nota)`, `onBorrar(id)`, `onIrA(marcador)`; `HojaMarcador` (nota + ajuste ±1/5 s, sin Obsidian ni "IA") y `ListaMarcadores` (tap → salta, borrar con confirmación).

- [x] La creación usa la frase activa del read-along como `sentenceIndex` y la posición actual; se deshabilita si el capítulo no tiene sidecar.
- [x] Al tocar un marcador, el reproductor salta al capítulo/posición y el read-along resalta la frase.
- [x] Test JVM con fake DAO: crear sella frase/posición y nota; borrar por id; `onIrA` expone capítulo y ms. *(+ edición de nota con `updateNote`, sin migración.)*

### Tarea 6: Integración biblioteca/detalle ("Continuar escuchando" real)

**Files:** `app/.../biblioteca/PantallaDetalleLibro.kt`, `BibliotecaViewModel.kt`, `CarruselContinuar.kt`; `data/.../LibraryQuery.kt`; tests `LibraryQueryTest.kt` (JVM) y pantallas instrumentadas (actualizados).

**Interfaces:** Consumes `ProgressRepository.observe/find`, `ConversionJobRepository`, `Ruta.Reproductor`. Produces `LibraryRow` gana `progress: ProgressEntity?` (`@Embedded(prefix = "progress_")` + `LEFT JOIN progress` en la proyección); `DetalleLibroUiState` gana `puedeReproducir` y `puntoReanudacion`; `onReproducir(bookId)`.

- [x] Botón principal "Reproducir"/"Continuar en capítulo N · mm:ss" en Detalle (habilitado si hay algún capítulo `DONE`); activa el botón Marcadores, hoy deshabilitado.
- [x] Carrusel con datos reales: capítulo y tiempo desde `progress`, orden por `updatedAt`, tap → `Ruta.Reproductor`; `touchLastOpened` al empezar a sonar. *("Cap. N · P %" con duración conocida, "Terminado" si `completed`; mini-player añadido.)*
- [x] `LibraryQueryTest` actualizado (progreso embebido; libros sin progreso → `null`).

### Tarea 7: Tests de aceptación (escritos; ejecución diferida)

**Files:** `app/src/androidTest/.../playback/PlaybackProgressTest.kt`, `ReadAlongAceptacionTest.kt`, `ReproductorAceptacionTest.kt`; extiende `docs/runbook-s23.md`.

- [ ] `PlaybackProgressTest`: con un capítulo convertido de `TestEpub`/`ConversionTestSupport`, `play` → pausa → `play` de nuevo → la posición restaurada cae en la misma frase (±1 frase). *(⚠️ No se escribió: la restauración se cubre con `PlaybackQueueTest` instrumentado + `ProgressTracker`/`PlaybackProgressWriter` JVM.)*
- [ ] `ReadAlongAceptacionTest`: `seek` a posiciones conocidas → `activeIndexAt` coincide con el intervalo (±300 ms); tap en una frase de la UI → `currentPosition == startMs`. *(⚠️ No se escribió como test de aceptación: `ReadAlongTest` instrumentado en el S23 cubre párrafo activo, tap→inicio y avisos.)*
- [ ] `ReproductorAceptacionTest` (manual en oleada final): 30 min con pantalla apagada sin cortes ni saltos; al volver, la frase resaltada es la que suena; salto tocando una frase cualquiera; medir y anotar en `INVESTIGACION.md`. *(⚠️ Pendiente: no ejecutada; sigue en la lista de pendientes.)*
- [x] `./gradlew :core:test` y `:app:testDebugUnitTest` verdes en cada tarea; `:app:connectedDebugAndroidTest` queda escrito y listado para la oleada de dispositivos (`runbook-s23.md`).

### Tarea 8: Documentación

- [x] `ARQUITECTURA.md` §2 (librerías Media3 reales), §8 (servicio, restauración y guardado reales), §9 (el resaltado usa las frases normalizadas del sidecar), §10–11 (ajustes nuevos y rutas `filesDir/audio`).
- [x] `PLAN.md` §3: estado real de la fase 5; `docs/diseno-ui.md` §5: correcciones aplicadas; `docs/plan-fase-5.md`: cierre provisional con desviaciones (como fases 2–4). *(Cierre: `docs/diseno-ui.md` §5 no se actualizó en el pase final.)*

## Autorrrevisión del plan

- Cobertura: parser+índice (T1), servicio/cola/restauración (T2), reproductor/velocidad/sueño/navegación (T3), read-along (T4), marcadores (T5), integración biblioteca (T6), aceptación (T7), docs (T8).
- Riesgo principal: que Media3 no restaure o el FGS no arranque → manifiesto y `setMediaItems(items, index, positionMs)` se prueban primero (T2), con test instrumentado escrito y la oleada de dispositivos al final.
- Consistencia: `ConversionJobEntity.audioPath`/`sidecarPath` (absolutas) son la única fuente de rutas; `ProgressEntity` y `BookmarkEntity` no cambian; sin migración de Room.

## Cierre (2026-09-13)

✅ **Implementada y verde en el S23:** `:app` **69/69**, 0 *skipped*, con `PlaybackQueueTest`, `PantallaReproductorTest`, `ReadAlongTest`, `HojaMarcadoresTest`, `LibraryProgressRowTest`, `SettingsRepositoryReproduccionTest` y el resto; JVM `:core` 189 · `:app` 210. El servicio arranca con `mediaPlayback`, restaura `(índice, ms)` desde `ProgressEntity`, guarda cada 5 s/pausa/transición/`onDestroy` y registra `ListeningSession`.

Desviaciones registradas: `ReproductorViewModel` (no `PlayerViewModel`) y `PantallaReadAlong.kt` (con `ReadAlongView` dentro); `saveNow(..., completed)` al acabar la cola; `PlaybackController` invierte la dependencia para los tests; sin `currentPositionMs` en la interfaz (el estado se lee del `StateFlow`); iconos con `pathData` propio (sin `material-icons-extended`).

⚠️ **Pendiente:** los **30 min con la pantalla apagada** y la comprobación del resaltado ±300 ms. Los tests de aceptación previstos (`PlaybackProgressTest`, `ReadAlongAceptacionTest`, `ReproductorAceptacionTest`) no se escribieron; la cobertura equivalente corre por los instrumentados de UI y JVM citados. `docs/diseno-ui.md` §5 no se actualizó en el pase final.
