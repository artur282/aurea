# Plan de implementación — Fase 6 (pulido)

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** cerrar el Bloque C: estadísticas e historial de escucha, diccionario de pronunciación editable y aplicado al convertir, saltar silencios + ecualizador persistidos, caché configurable con desalojo LRU que respeta anclado/marcadores/en reproducción, y cola de conversión multilibro visible.

**Architecture:** Las estadísticas son consultas sobre `listening_sessions`, que el servicio ya escribe (fase 5): sin esquema nuevo. El diccionario reutiliza `PronunciationDictionary` de `:core` (ya aceptado por `TextNormalizer.normalize`), gana un códec JSON puro y se inyecta en `EpubChapterSource`, que es donde se normaliza al convertir. Los efectos se aplican en `PlaybackService` sobre su `ExoPlayer`: saltar silencios con `setSkipSilenceEnabled` (la cadena por defecto de `DefaultAudioSink` ya incorpora `SilenceSkippingAudioProcessor` en 1.11.0) y EQ/BassBoost sobre `player.audioSessionId`. La caché vive en un `CacheManager` de `:app` sobre `ConversionStorage` + `JobState.EVICTED`; la cola multilibro añade consulta global y selección en Biblioteca.

**Tech Stack:** Media3 1.11.0 · android.media.audiofx (sin permiso en sesión propia) · Room 2.8.5 · DataStore 1.2.1 · Compose BOM 2026.09.00 · JSON a mano en `:core`.

## Global Constraints

- WORKING MODE (dueño, 2026-09-12): cada tarea corre sólo JVM tests + `:app:assembleDebug` + `:app:compileDebugAndroidTestKotlin`; los instrumentados se **escriben** y se ejecutan en la oleada final de dispositivos (T6).
- `:core` sigue sin `android.*`; el códec del diccionario es JSON a mano (sin `org.json`, como el sidecar).
- **Sin migración Room:** `JobState` se persiste por nombre (verificado en `JobState.kt`); añadir `EVICTED` no cambia el esquema. Prohibido `fallbackToDestructiveMigration`.
- **Sin permisos nuevos:** verificado en `android-37.0` que `Equalizer`/`BassBoost` sólo exigen `MODIFY_DEFAULT_AUDIO_EFFECTS` en los métodos de sesión por defecto (no se usan); la sesión propia no pide permiso.
- **Saltar silencios es factible en fase 6:** verificado en el AAR de `media3-exoplayer` 1.11.0 que `SilenceSkippingAudioProcessor` existe y que `DefaultAudioProcessorChain` ya lo incluye; `ExoPlayer.setSkipSilenceEnabled` y `Player.Listener.onSkipSilenceEnabledChanged` existen. La posición compensa lo saltado; el read-along ±300 ms se mide en T6.
- **El EQ no puede romper la reproducción:** todo `android.media.audiofx` en `runCatching`; dispositivo sin soporte deja los controles deshabilitados con aviso honesto.
- **Nunca se desaloja:** el libro/capítulo sonando (`PlaybackConnection.state`), capítulos con marcador y libros `pinned`.
- Diccionario **global** (las reglas por libro de la lámina quedan v2); se aplica en la **próxima conversión**, no a capítulos ya convertidos (la UI lo dice).
- **M4B con capítulos es v2**, fuera de fase 6 (ARQUITECTURA §5/§12); sólo se documenta la decisión.
- Docs en el mismo commit que el código que invalidan; sin commits sin autorización.

## Estructura de ficheros

```
core/.../text/PronunciationDictionaryJson.kt + core/src/test/.../PronunciationDictionaryJsonTest.kt
data/.../settings/SettingsRepository.kt        (diccionario, caché, silencios, EQ)
data/.../ListeningSessionDao.kt + ListeningSessionRepository.kt  (agregados)
data/.../JobState.kt (+EVICTED) · ConversionJobDao.kt + ConversionJobRepository.kt
app/.../conversion/EpubChapterSource.kt + ConversionDependencies.kt · AudilibrosApp.kt
app/.../estadisticas/EstadisticasViewModel.kt · PantallaEstadisticas.kt
app/.../ui/ajustes/DiccionarioViewModel.kt · PantallaDiccionario.kt · PantallaAjustes.kt
app/.../playback/AudioEffectsController.kt · PlaybackService.kt
app/.../almacenamiento/CacheManager.kt · AlmacenamientoViewModel.kt · PantallaAlmacenamiento.kt
app/.../conversion/ColaViewModel.kt · PantallaCola.kt · biblioteca/BibliotecaViewModel.kt · PantallaBiblioteca.kt
app/.../ui/AudilibrosAppShell.kt (rutas ⋮) · app/src/androidTest/... · docs/runbook-s23.md
```

**Láminas de referencia:** `estad_sticas_e_historial` · `diccionario_de_pronunciaci_n` (sin asistente IA) · `ajustes_generales`/`ajustes_y_diccionario` (caché y saltar silencios) · `voces_y_cola_de_conversi_n` (cola).

---

### Tarea 1: Estadísticas e historial

**Files:** `data/.../ListeningSessionDao.kt`, `data/.../ListeningSessionRepository.kt`, `app/.../estadisticas/EstadisticasViewModel.kt`, `PantallaEstadisticas.kt`; tests JVM `app/src/test/.../estadisticas/EstadisticasViewModelTest.kt` + fake DAO extendido; instrumentado `data/src/androidTest/.../ListeningSessionDaoTest.kt`.

**Interfaces:** Consumes `ListeningSessionEntity` (ya escrita por `ListeningSessionRecorder`, fase 5). Produces `observeTotalMs(): Flow<Long>`, `observeHistory(): Flow<List<ListeningSessionEntity>>`, `observePerBook(): Flow<List<BookListeningRow>>` (JOIN `books`, `SUM(listenedMs) GROUP BY bookId`), `observePerDay(days): Flow<List<DailyListeningRow>>` (`date(startedAt/1000,'unixepoch','localtime')`); `ListeningStats(totalMs, sessions, rachaDias, promedioDiarioMs, porLibro, porDia, historial)`; `EstadisticasUiState`; ruta `Ruta.Estadisticas` en el menú ⋮.

- [x] DAO + repositorio: sumas y agrupaciones en SQL; `rachaDias` y promedio se calculan en Kotlin puro (test JVM).
- [x] Pantalla según lámina: total escuchado, racha, promedio diario, barras semanales, ranking por libro e historial. **Sin** "distribución de velocidad": la sesión no guarda velocidad y no se migra por cosmética. *(Cierre: barras con Compose plano, sin librería; "Histórico" agrupa por semana.)*
- [x] Tests: fake DAO + ViewModel en JVM; instrumentado del DAO (sumas solo con sesiones cerradas, `date()` en local). *(Cierre: `ListeningSessionDaoTest` verde en el S23 dentro de `:data` 59/59.)*

### Tarea 2: Diccionario de pronunciación (editar + aplicar al convertir)

**Files:** `core/.../text/PronunciationDictionaryJson.kt` (+ test), `data/.../settings/SettingsRepository.kt`, `app/.../conversion/EpubChapterSource.kt` + `ConversionDependencies.kt`, `AudilibrosApp.kt`, `app/.../ui/ajustes/DiccionarioViewModel.kt` + `PantallaDiccionario.kt` + `PantallaAjustes.kt`; tests JVM del códec, `EpubChapterSourceTest` (diccionario) y `DiccionarioViewModelTest`.

**Interfaces:** Consumes `PronunciationDictionary` y `TextNormalizer.normalize(text, dictionary)` (ya existen). Produces `data class PronunciationRule(pattern, replacement)`; `PronunciationDictionaryJson.parse(json): List<PronunciationRule>` (lanza excepción con el patrón ofensor si la regex es inválida; deshace `\" \\ \n \r \t \u00XX`) y `toJson(rules)`; `PronunciationDictionary.of(rules)`; `SettingsRepository.diccionarioPronunciacion: Flow<String>` (JSON, por defecto `"[]"`) + `setDiccionarioPronunciacion(json)`; `EpubChapterSource(storage, dictionaryProvider: suspend () -> PronunciationDictionary = { EMPTY })` que pasa el diccionario a `TextNormalizer`; `DiccionarioViewModel` con alta/edición/borrado, validación por regla y campo "Probar".

- [x] TDD del códec en `:core`: ida y vuelta, acentos/comillas/control, JSON corrupto, regex inválida.
- [x] Ajustes → "Diccionario": lista editable + "Probar" con `TextNormalizer`; aviso "se aplica al reconvertir un capítulo"; sin "IA" ni sincronización externa.
- [x] `AudilibrosApp.conversionDependencies` inyecta `{ PronunciationDictionary.of(PronunciationDictionaryJson.parse(settings.diccionarioPronunciacion.first())) }`; nada de globales en `:core`. *(Cierre: JSON corrupto degrada a `EMPTY` con log, no tumba la conversión.)*
- [x] Test JVM: la regla `Fulgrim → Fúlgrim` viaja del JSON al texto normalizado que sirve `EpubChapterSource`.

### Tarea 3: Audio — saltar silencios + ecualizador/bass

**Files:** `app/.../playback/AudioEffectsController.kt`, `PlaybackService.kt`, `AudilibrosApp.kt`, `data/.../settings/SettingsRepository.kt`, `app/.../ui/ajustes/PantallaAjustes.kt`; instrumentado `app/src/androidTest/.../playback/AudioEffectsControllerTest.kt`.

**Interfaces:** Consumes el `ExoPlayer` que ya construye `PlaybackService.onCreate` (línea 75). Produces `SettingsRepository.saltarSilencios/ecualizadorActivo/ecualizadorPreset/bassBoost` (flujos; bass 0..1000); `EffectsState(available, presetNames, presetIndex, bassPercent)` expuesto en `AudilibrosApp.effectsState`; `AudioEffectsController(player, settings, state, scope).start()/release()`.

- [x] `start()`: colecciona ajustes → `player.setSkipSilenceEnabled`; al recibir `Player.Listener.onAudioSessionIdChanged` crea `Equalizer(0, sessionId)` + `BassBoost(0, sessionId)` (recrea al cambiar de sesión, libera los anteriores); preset por índice validado contra `numberOfPresets`; todo con `runCatching`; si el dispositivo no soporta, `available = false` y log (la reproducción sigue intacta).
- [x] Ajustes → "Audio": switch Saltar silencios; switch EQ + chips de preset (de `effectsState`) + slider Bass; deshabilitados con texto honesto si no hay soporte.
- [x] Instrumentado: sin crash en un dispositivo/emulador sin efecto; el flag de silencios llega al player; `release()` no rompe `onDestroy`. *(Cierre: `AudioEffectsControllerTest` verde en el S23.)*

### Tarea 4: Almacenamiento y caché (LRU + anclar)

**Files:** `data/.../JobState.kt`, `ConversionJobDao.kt`, `ConversionJobRepository.kt`, `data/.../settings/SettingsRepository.kt`, `app/.../almacenamiento/CacheManager.kt` + `AlmacenamientoViewModel.kt` + `PantallaAlmacenamiento.kt`, `app/.../conversion/ConversionQueue.kt`, `AudilibrosApp.kt`, `PantallaDetalleLibro.kt`; tests JVM `CacheManagerTest.kt`; instrumentado del DAO.

**Interfaces:** Produces `JobState.EVICTED` (aditivo, sin migración); `ConversionJobDao.evictionCandidates(): List<ConversionJobEntity>` (DONE, libro no `pinned`, capítulo ya escuchado según `progress`, sin marcadores; orden LRU por `progress.updatedAt`), `markEvicted(...)` (limpia `audioPath`/`sidecarPath`) y `requeueEvicted(bookId)`; `CacheManager(storage, jobs).usage(): StorageUsage(audioBytes, librosBytes, stagedBytes)` + `enforceLimit(limitBytes, protegidoBookId?)` + `evictListened(protegidoBookId?) → EvictionReport(chapters, freedBytes)`; `SettingsRepository.cacheLimitBytes` (por defecto **4 GB**); `ConversionQueue.retryEvicted(bookId)`; ruta `Ruta.Almacenamiento` desde Ajustes.

- [x] El SQL excluye anclados y marcados; el filtro "sonando" lo pone el ViewModel con `PlaybackConnection.state.value.bookId`; el capítulo liberado sale de la cola de reproducción y el Detalle ofrece "Reconvertir capítulos liberados" (`retryEvicted`).
- [x] Pantalla: uso con desglose (audio/libros/voces vía `VoiceCatalog`), chips de límite (2/4/8 GB), "Liberar escuchados", anclar por libro (`BookRepository.setPinned`) y "Borrar datos del libro" (ya existe). *(Cierre: el límite se aplica a mano con "Ajustar al límite"; no hay desalojo automático tras convertir.)*
- [x] Tests: JVM con directorios temporales (respeta límite, protegido y cuadra `freedBytes`); instrumentado: candidatos excluyen `pinned`/marcados y `EVICTED` no se reencola solo. *(Cierre: `EvictionDaoTest` verde en el S23 dentro de `:data` 59/59.)*

### Tarea 5: Cola de conversión multilibro

**Files:** `data/.../ConversionJobDao.kt` (+`observeQueue`), `ConversionJobRepository.kt`, `app/.../conversion/ColaViewModel.kt` + `PantallaCola.kt`, `app/.../biblioteca/BibliotecaViewModel.kt` + `PantallaBiblioteca.kt`, `AudilibrosAppShell.kt`; tests JVM de ViewModels; instrumentado del DAO.

**Interfaces:** Produces `data class QueueRow(bookId, bookTitle, chapterIndex, chapterTitle, state, progress)`; `observeQueue(): Flow<List<QueueRow>>` (RUNNING primero y luego PENDING por `updatedAt`; **porcentaje**, no frases: la fila no guarda done/total y no se migra por UI); `ColaViewModel.onCancelar/onReanudar/onReintentar(bookId)`; `BibliotecaViewModel.seleccion` + `onToggleSeleccion` + `onConvertirSeleccionados` → `ConversionQueue.enqueueBook(bookId, chapters.forBook(bookId).map { it.index })` (la cola ya serializa entre libros); ruta `Ruta.Cola` en ⋮.

- [x] Pantalla "Cola de conversión": "Cola activa (N)" con libro/capítulo/estado/progreso y acciones pausar/reanudar/cancelar; vacía → mensaje claro. *(Cierre: `ColaGlobalViewModel`/`PantallaColaGlobal` con resumen por libro y "Vaciar completados" de vista.)*
- [x] Biblioteca: pulsación larga entra en selección; barra "N seleccionados · Convertir"; los capítulos DONE no se reencolan.
- [x] Tests: JVM de cola (orden y acciones con fake repo) y de selección; instrumentado: títulos del JOIN y orden RUNNING/PENDING. *(Cierre: `ColaGlobalPantallaTest` y los 3 casos de `ConversionJobDaoTest` verdes en el S23.)*

### Tarea 6: Aceptación final (oleada de dispositivos) y documentación

**Files:** `app/src/androidTest/...`, `data/src/androidTest/...`, `docs/runbook-s23.md`, `ARQUITECTURA.md`, `PLAN.md`, `docs/diseno-ui.md`, `INVESTIGACION.md`, `GLOSARIO.md`, este plan.

- [x] S23 conectado: `./gradlew :core:test :data:connectedDebugAndroidTest :app:connectedDebugAndroidTest` con todos los instrumentados diferidos de fases 4–6; un fallo se arregla antes de cerrar. *(Cierre: ola final inalámbrica en el S23 — `:tts` 17/17, `:data` 59/59 y `:app` 69/69, 0 *skipped*, tras corregir los fallos de la primera pasada.)*
- [ ] Criterios de la fase: regla `Fulgrim → Fúlgrim` audible tras reconvertir; las estadísticas acumulan al escuchar; el desalojo libera MB y respeta anclado/marcadores/en reproducción; la cola multilibro convierte en serie; EQ/Bass y saltar silencios no rompen la reproducción ni el read-along (±300 ms con silencios activado). *(⚠️ Sin acta de escucha: verificado por tests, no de oído.)*
- [x] Docs: `ARQUITECTURA.md` §2 (verificación Media3/audiofx), §10 (claves DataStore reales), §11 (política real y `EVICTED`); `PLAN.md` §3 (estado real de fases 4–6 y fase 6 cerrada); `docs/diseno-ui.md` §5; cierre provisional de este plan; `docs/runbook-s23.md`; `INVESTIGACION.md` (mediciones y decisión M4B v2); `GLOSARIO.md` si aparece término nuevo. *(Cierre: `docs/diseno-ui.md` §5 y `docs/runbook-s23.md` no se tocaron en el pase final.)*

## Autorrrevisión del plan

- Cobertura: estadísticas (T1), diccionario con wiring (T2), efectos con decisión verificada de silencios (T3), caché LRU/anclado (T4), cola multilibro (T5), aceptación + cierre de fases 4–6 (T6).
- Riesgos: EQ en dispositivos sin efecto (T3 lo degrada sin romper); read-along con silencios saltados (se mide en T6); desalojo de algo querido (SQL excluye anclado/marcado; la UI excluye lo que suena).
- Consistencia: `JobState.EVICTED` no cambia el esquema; `ConversionJobEntity` sigue siendo la única verdad de rutas; `:data` no gana dependencia de `:core` (el códec se usa desde `:app`).

## Decisiones cerradas (2026-09-12)

1. **Saltar silencios: sí en fase 6** — `SilenceSkippingAudioProcessor` existe en Media3 1.11.0 y la cadena por defecto ya lo incorpora: basta `setSkipSilenceEnabled` persistido. No se difiere a v1.1.
2. **M4B con capítulos: v2** — no se implementa (mp4parser/átomos `chpl`); se documenta en `ARQUITECTURA.md` y `PLAN.md`.
3. **Diccionario global** — las reglas por libro quedan v2; se aplica en la próxima conversión, no retroactivamente.
4. **Sin migración v2→v3** — `EVICTED` es aditivo por nombre; "distribución de velocidad" y "frases X/Y" se omiten antes que migrar por cosmética.

## Cierre (2026-09-13)

✅ **Implementada y verde en el S23** (`:data` **59/59** con `ListeningSessionDaoTest` y `EvictionDaoTest`; `:app` **69/69** con estadísticas, diccionario, efectos, almacenamiento y cola), 0 *skipped*. JVM: `:core` 189 · `:data` 48 · `:app` 210. `JobState.EVICTED` fue aditivo: la base sigue en v2 y sin `fallbackToDestructiveMigration`.

Decisiones cumplidas: saltar silencios con `setSkipSilenceEnabled`; **M4B con capítulos = v2** (documentado en `ARQUITECTURA.md` §5/§12 y `PLAN.md`); diccionario global aplicado en la próxima conversión; sin migración v2→v3. Desviaciones: `ColaGlobalViewModel`/`PantallaColaGlobal` en vez de `ColaViewModel`/`PantallaCola` (el encargo pedía «cola global»); «Vaciar completados» es estado de vista, no `DELETE`; el límite de caché se aplica a mano.

⚠️ **Pendiente:** comprobación de oído de los criterios de fase (regla `Fulgrim → Fúlgrim` tras reconvertir; EQ/silencios sin romper el read-along) y, fuera de esta fase, la aceptación de Legion y los 30 min con la pantalla apagada.
