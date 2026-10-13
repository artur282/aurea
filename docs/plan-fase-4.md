# Plan de implementación — Fase 4 (biblioteca)

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** la pantalla principal de verdad: importar los **42 EPUB de una vez** por SAF (metadatos + portada), navegar con carátula/autor/serie, buscar en **< 1 s**, cambiar de orden **sin recargar**, editar metadatos y gestionar voces (listar con tamaño, importar, borrar).

**Architecture:** `:data` completa el esquema Room (`Book`, `Chapter`, `Progress`, `Bookmark`, `Collection`/`Tag`, `Voice`, `ListeningSession` + FK `ConversionJob`→`Book`) con **migración manual v1→v2**; `:core` amplía `EpubReader`/`OpfParser` con serie y portada (JVM puro); `:app` gana `BookImporter` (SAF multi-fichero, `takePersistableUriPermission`, copia a `filesDir/sources/<bookId>.<ext>`, portada a `filesDir/covers/`), el shell M3 **sin pestañas** con menú ⋮ y las pantallas Biblioteca, Detalle, Editar metadatos y Voces. La cola de la fase 3 se conserva: importar da de alta los capítulos y encola su conversión.

**Tech Stack:** Room 2.8.5 (KSP; `MigrationTestHelper`) · DataStore 1.2.1 · Navigation Compose 2.10.1 (verificar en Google Maven antes de añadir) · Compose BOM 2026.09.00 / M3 1.4.0 · pdfbox-android 2.0.27.0 (solo `:app`) · sin dependencias nuevas en `:core`.

## Global Constraints

- Room v2 con `MIGRATION_1_2` manual; **prohibido** `fallbackToDestructiveMigration`: actualizar no puede borrar la cola de la fase 3.
- SAF con `takePersistableUriPermission`; cero `MANAGE_EXTERNAL_STORAGE`; todo en almacenamiento propio (`filesDir`).
- `:core` sigue sin `android.*`; metadatos y portada del EPUB se extraen ahí y se testean en JVM.
- Sin red ni OCR (Q8); un PDF sin capa de texto se avisa (`NEEDS_OCR`), no se convierte.
- UI según `docs/diseno-ui.md`: M3 oscuro por defecto, ámbar `#F5BE58`, sin pestañas, carrusel «Continuar escuchando» + rejilla 3 columnas 2:3; mini-player **no** (fase 5).
- Búsqueda/filtros/orden por SQL en Room sobre `Flow`; sin Paging ni FTS (42 libros no lo justifican).
- **Tests escritos en cada tarea (JVM donde se pueda; instrumentados para Room/UI), pero `connectedDebugAndroidTest` se ejecuta en la oleada final de dispositivos (decisión del dueño, 2026-09-12); `./gradlew test` verde en cada tarea.**
- Las pantallas de depuración de fases 2–3 pasan a Ajustes → Avanzado.
- Docs en el mismo commit que el código que invalidan; sin commits sin autorización.

## Estructura de ficheros

```
core/.../epub/OpfParser.kt · EpubCover.kt            (serie + portada; test JVM)
data/.../BookEntity.kt · ChapterEntity.kt · ProgressEntity.kt · BookmarkEntity.kt
data/.../CollectionEntity.kt · TagEntity.kt · VoiceEntity.kt · ListeningSessionEntity.kt
data/.../BookDao.kt · ChapterDao.kt · ProgressDao.kt · BookmarkDao.kt
data/.../CollectionDao.kt · VoiceDao.kt · ListeningSessionDao.kt
data/.../BookRepository.kt · ProgressRepository.kt · BookmarkRepository.kt
data/.../CollectionRepository.kt · VoiceRepository.kt · ListeningSessionRepository.kt
data/.../LibraryQuery.kt · Migracion1a2.kt · AudilibrosDatabase.kt
data/src/test/.../LibraryQueryTest.kt · BookRepositoryTest.kt
data/src/androidTest/.../Migracion1a2Test.kt · BookDaoTest.kt
app/.../biblioteca/BookImporter.kt
app/.../biblioteca/BibliotecaViewModel.kt · PantallaBiblioteca.kt · TarjetaLibro.kt
app/.../biblioteca/DetalleLibroViewModel.kt · PantallaDetalleLibro.kt
app/.../biblioteca/EditarMetadatosViewModel.kt · PantallaEditarMetadatos.kt
app/.../voz/VocesViewModel.kt · PantallaVoces.kt · VoiceCatalog.kt
app/.../ui/theme/Color.kt · Type.kt · Theme.kt · app/.../ui/navegacion/Navegacion.kt
app/.../MainActivity.kt                              (sustituye el conmutador de chips)
```

---

### Tarea 1: Room completo + migración v1→v2

**Files:** entidades, DAOs y repositorios del árbol; `AudilibrosDatabase.kt`; tests `LibraryQueryTest.kt` + `BookRepositoryTest.kt` (JVM, patrón `ConversionJobRepositoryTest`) y `Migracion1a2Test.kt` + `BookDaoTest.kt` (instrumentados).

**Interfaces:**
- Consumes: `ConversionJobEntity`/`ConversionJobDao` v1 y el esquema exportado `data/schemas/.../1.json`.
- Produces: `BookEntity(id, title, author, series, seriesIndex, language, format, sourcePath, coverPath, status, favorite, pinned, voiceId, addedAt, lastOpenedAt)`; `ChapterEntity(bookId, index, title, charCount, durationMs)`; `ProgressEntity(bookId, chapterIndex, sentenceIndex, positionMs, updatedAt, completed)`; `BookmarkEntity(id, bookId, chapterIndex, sentenceIndex, positionMs, note, createdAt)`; `CollectionEntity`/`TagEntity` + tablas cruzadas; `VoiceEntity(id, name, language, sizeBytes, speakerId, installedAt)`; `ListeningSessionEntity(id, bookId, startedAt, endedAt, listenedMs)`; `enum BookSort { RECENT, AUTHOR, SERIES, TITLE }`; `enum LibraryFilter { TODOS, CONVIRTIENDO, SIN_CONVERTIR, LISTO, ESCUCHADOS, FAVORITOS }`; `data class LibraryRow(book, runningProgress, doneChapters, totalChapters)`; `LibraryQuery.sql(sort, filter, query): String`; `BookRepository.observeLibrary(sort, filter, query): Flow<List<LibraryRow>>`, `find`, `insertImported(NewBook)`, `updateMetadata(bookId, MetadataPatch)`, `setFavorite`, `setPinned`, `touchLastOpened`, `delete`; `ProgressRepository.save/observe`; `BookmarkRepository.add/observeForBook/delete`; repos mínimos de colecciones, voces y sesiones.
- [x] Entidades con las columnas de `ARQUITECTURA.md` §10; `voiceId` FK `ON DELETE SET NULL`; índices por `status`, `author`, `series`, `addedAt`; `id` = SHA-256 (`BookId.of`). El estado/rutas de conversión siguen **solo** en `ConversionJobEntity`; `ChapterEntity` no los duplica.
- [x] `MIGRATION_1_2`: SQLite no añade FK con `ALTER`, así que `conversion_jobs` se **recrea** (CREATE nueva + `INSERT…SELECT` + DROP + RENAME) y se crean las tablas nuevas con sus índices; `.addMigrations(MIGRATION_1_2)` en `AudilibrosDatabase.create`. *(Cierre: además siembra un libro marcador por `bookId` de la cola v1 para que la FK no quede colgando.)*
- [x] `LibraryQuery` + `@RawQuery` en `BookDao`: filtros con `EXISTS` sobre `conversion_jobs`/`progress`, búsqueda `LIKE` sobre título/autor/serie y orden por columnas; nada se ordena en memoria.
- [x] Tests: JVM del SQL y de los repos con fake DAO; instrumentados de DAO y de migración (`MigrationTestHelper` abre v1, inserta jobs de la fase 3, migra y comprueba que siguen ahí con su FK). *(Cierre: `Migracion1a2Test` y `BookDaoTest` corrieron en el S23 dentro de los 59/59.)*

### Tarea 2: `BookImporter` (SAF + metadatos/portada + duplicados)

**Files:** `core/.../epub/OpfParser.kt` · `EpubReader.kt` · `EpubCover.kt`; `app/.../biblioteca/BookImporter.kt`; `app/.../conversion/ConversionStorage.kt` (origen por formato); `AudilibrosApp.kt`; tests `core/src/test/.../EpubCoverTest.kt`, `app/src/test/.../biblioteca/BookImporterTest.kt`.

**Interfaces:**
- Consumes: `EpubReader.read(bytes)`, `BookId.of(bytes)`, `ConversionQueue.enqueueBook`, `BookRepository.insertImported`/`ChapterRepository` (T1).
- Produces: `OpfPackage` gana `series`, `seriesIndex`, `coverItemId` (calibre + EPUB3) y `ExtractedBook` los propaga con default `null` (no toca `PdfBookBuilder`); `EpubCover.extract(bytes): CoverImage?` (`CoverImage(bytes, mediaType)`); `BookImporter.import(uris, policy, onProgress): ImportReport` con `ImportProgress(current, total, title)` e `ImportReport(imported, duplicates, failed)`; `enum DuplicatePolicy { CONSERVAR, SOBRESCRIBIR }` (por defecto CONSERVAR); `ConversionStorage.sourceFile(bookId, extension)` (la sobrecarga `.epub` de fase 3 delega).
- [x] SAF `OpenMultipleDocuments` (MIME EPUB + PDF), `takePersistableUriPermission` por URI y copia en streaming a `sources/<bookId>.<ext>`; portadas en `filesDir/covers/<bookId>.<ext>` (fuera de `ConversionStorage`). *(Cierre: el permiso persistible se retiró — la copia es inmediata y falla en proveedores no persistibles; escritura atómica `.part`+rename.)*
- [x] EPUB: título/autor/idioma/serie de `EpubReader` y portada de `EpubCover`; PDF: título/autor con `pdfbox-android` (ya está en `:app`). **Decisión abierta 1:** portada PDF sin render (placeholder) y si su conversión (`PdfBoxTextProvider` + `PdfChapterSource`) entra en esta fase o se difiere. *(Resuelta: portada placeholder; los PDF con texto se registran sin cola, la conversión PDF se difiere.)*
- [x] Duplicados por SHA-256: CONSERVAR no toca nada y lo lista; SOBRESCRIBIR actualiza metadatos/portada sin borrar conversión ni progreso. Alta `books`+`chapters` en una transacción y `queue.enqueueBook` una vez; PDF sin capa de texto → `NEEDS_OCR`, sin cola.
- [x] `BookIntake` (fase 3) se conserva para la pantalla de depuración; `AudilibrosApp` expone `bookImporter` y `db`.

### Tarea 3: Shell de navegación + tema M3

**Files:** `app/.../ui/theme/Color.kt` · `Type.kt` · `Theme.kt`; `app/.../ui/navegacion/Navegacion.kt`; `app/.../MainActivity.kt`; test instrumentado de navegación.

**Interfaces:**
- Consumes: tokens de `docs/diseno-ui.md` §2; pantallas de T4–T6.
- Produces: `AppTheme { }` (M3 oscuro por defecto); `sealed interface Ruta` (`Biblioteca`, `Detalle(bookId)`, `EditarMetadatos(bookId)`, `Voces`, `Ajustes`); `Navegacion(navController)` con barra superior + menú ⋮, sin pestañas inferiores.
- [x] `darkColorScheme` con primary `#F5BE58`, background `#12100D`, surface `#1C1813`, surfaceContainer `#26211A`, texto `#E9E2D8`, éxito `#85D78C`, info `#6DBBFF`, error `#FFB4AB`; Roboto Flex si está disponible. *(Cierre: Roboto Flex no viaja en el APK; se usa la del sistema hasta decidir su empaquetado.)*
- [x] Navigation Compose (verificar `2.10.1` en Google Maven y añadir al catálogo); `Scaffold` preparado para el mini-player sin pintarlo. *(Cierre: el mini-player real llega en fase 5.)*
- [x] `Ajustes` mínimo: versión, GPL-3.0 y «Avanzado» (PantallaVoz/PantallaConversion); diccionario y caché son fase 5–6. **Decisión abierta 2:** tema claro/sistema con DataStore en esta fase o oscuro fijo y preferencia en fase 5. *(Resuelta: tema claro/sistema con DataStore ya en fase 4.)*
- [x] Test instrumentado: Biblioteca → Detalle → Editar y el menú ⋮ abre Voces/Ajustes. *(Cierre: `AudilibrosAppShellTest` corrió verde en el S23; la ruta de edición pasó a ser una hoja en T5.)*

### Tarea 4: Pantalla Biblioteca

**Files:** `app/.../biblioteca/PantallaBiblioteca.kt` · `BibliotecaViewModel.kt` · `TarjetaLibro.kt` · `CarruselContinuar.kt`; `BibliotecaViewModelTest.kt` (JVM) e instrumentado de búsqueda/orden.

**Interfaces:**
- Consumes: `BookRepository.observeLibrary` (T1), `BookImporter.import` (T2).
- Produces: `BibliotecaUiState(sort, filter, query, books: List<LibraryRow>, importing: ImportProgress?)`; `BibliotecaViewModel.onSort/onFilter/onQuery/onImport/reintentar`; `TarjetaLibro(row, onClick)`; `CarruselContinuar(rows, onClick)`.
- [x] Carrusel «Continuar escuchando»: libros con `Progress`/`lastOpenedAt` (vacío hasta que el reproductor guarde progreso) y se oculta si no hay ninguno; tap → Detalle. *(Cierre: en fase 5 pasa a alimentarse del `ProgressEntity` real con capítulo y tiempo.)*
- [x] Rejilla 3 columnas 2:3 con badges (sin convertir / convirtiendo % / listo / escuchado / error / favorito); FAB Importar abre el picker múltiple y muestra «X de N» durante la importación.
- [x] Chips de filtro, menú de orden y búsqueda con debounce 150 ms; todo re-colecciona el `Flow` de Room: cambiar de orden **no** recarga ni reordena en memoria.
- [x] Estados biblioteca vacía (CTA Importar + «Cargar libro de prueba» del corpus) y «sin resultados» (`diseno-ui.md` §5). **Decisión abierta 3:** portadas con Coil (nueva dependencia, verificar en Maven Central) o decodificador propio (`BitmapFactory` + `LruCache`). *(Resuelta: `BitmapFactory` + `LruCache`, sin Coil.)*
- [x] Test JVM del ViewModel: emisión por (sort, filter, query) y debounce; instrumentado: 42 filas, búsqueda < 1 s y cambio de orden sin recrear la pantalla. *(Cierre: `BibliotecaPantallaTest` verde en el S23 con las 42 filas y la búsqueda < 1 s.)*

### Tarea 5: Detalle del libro + editar metadatos

**Files:** `app/.../biblioteca/DetalleLibroViewModel.kt` · `PantallaDetalleLibro.kt` · `EditarMetadatosViewModel.kt` · `PantallaEditarMetadatos.kt`; tests JVM de ambos ViewModels.

**Interfaces:**
- Consumes: `BookRepository.find/updateMetadata/setPinned`, `ChapterRepository.observeForBook`, `ConversionJobRepository.observeJobsForBook`, `ConversionQueue` (fase 3), `VoiceRepository`.
- Produces: `DetalleLibroUiState(book, chapters: List<ChapterRow>, convertState)` con `ChapterRow(index, title, state, progress, durationMs)`; `EditarMetadatosUiState(campos, saving, error)`; acción «Voz» que asigna `books.voiceId` desde `VoiceEntity` (Q11/Q18; el motor por libro es fase 5).
- [x] Detalle: portada, título/autor/serie/índice/idioma/formato, acciones Anclar · Voz · Marcadores (fase 5, deshabilitado) · Editar · Más, y tarjeta de conversión con progreso real y aviso «Requiere OCR» para PDF sin capa de texto. *(Cierre: en fase 5 se habilitan Marcadores y el botón Reproducir/Continuar.)*
- [x] Lista de capítulos con estado leído de `conversion_jobs` y botón Convertir/Reintentar que llama a `ConversionQueue`.
- [x] Editar: título (obligatorio), autor, serie, volumen, idioma y etiquetas; se indica que los metadatos ya se extraen al importar. **Decisión abierta 4:** colecciones/etiquetas como pantalla propia en esta fase o solo chips dentro de Editar (el modelo se crea igual en T1). *(Resuelta: chips dentro de la hoja de edición; la edición es `EditarMetadatosSheet`, no una ruta.)*

### Tarea 6: Pantalla de voces

**Files:** `app/.../voz/PantallaVoces.kt` · `VocesViewModel.kt` · `VoiceCatalog.kt`; `VoiceCatalogTest.kt` (JVM, directorios temporales); instrumentado del borrado.

**Interfaces:**
- Consumes: `VoiceImporter`/`VoiceResolver`/`VoiceFiles` (fase 2) y `VoiceRepository` (T1).
- Produces: `VoiceCatalog.list(context): List<VoiceInfo>` y `VoiceCatalog.delete(context, id)`; `VoiceInfo(id, name, language, sizeBytes, speakerId, installed)`; `VocesViewModel.importar/borrar`.
- [x] Lista con nombre, idioma, tamaño en MB, hablante (`speaker_id` en modelos multi-voz) y estado, ordenable por nombre/tamaño.
- [x] Borrado con confirmación y **tamaño antes de borrar** (`diseno-ui.md` §5): borra la carpeta en `filesDir/voices` y `getExternalMediaDirs()/voices`, y la fila de `VoiceEntity`; nunca toca libros ni audio.
- [x] Importar reutiliza `VoiceImporter` (valida las 3 piezas) y al terminar reconcilia disco ↔ Room. Sin descarga: la app no tiene `INTERNET`, así que el catálogo remoto de las láminas no entra (la vía es SAF/cable). *(Cierre: `VoiceCatalog`/`VocesViewModel`/`PantallaVoces`; el selector de hablante del motor queda para fase 5+.)*

### Tarea 7: Tests de aceptación (escritos; ejecución diferida)

**Files:** `app/src/androidTest/.../biblioteca/ImportacionCorpusTest.kt` · `BibliotecaAceptacionTest.kt`; los instrumentados de T1.

- [ ] Instrumentado con el corpus: importar los **42 EPUB** de una vez → 42 filas, capítulos encolados, 0 fallos (se salta con `Assume` si falta `AUDILIBROS_EPUB_CORPUS`, patrón `EpubCorpusTest`; corre en la oleada final). *(⚠️ No se escribió/ejecutó: la rejilla se probó con 42 filas sembradas, no con los 42 ficheros reales.)*
- [x] Instrumentado: búsqueda de un título concreto mide `< 1 s`; cambiar de orden no dispara reimportación (los jobs siguen intactos). *(Cierre: cubierto por `BibliotecaPantallaTest`, verde en el S23.)*
- [ ] Aceptación manual (emulador y S23): navegar la rejilla con carátula/autor/serie sin tartamudeo (medir jank con Android Studio y anotar), editar metadatos y verlo reflejado al volver. *(⚠️ Sin acta; pendiente junto con la importación real de los 42 desde el teléfono.)*
- [x] `./gradlew test` verde en todos los módulos; los conectados quedan escritos y listados para la oleada final.

### Tarea 8: Documentación

- [x] `ARQUITECTURA.md` §2 (Navigation/Coil si entran, con verificación), §10 (esquema y migración reales), §11 (portadas `covers/`, origen por formato).
- [x] `PLAN.md` §3: estado real de la fase 4; `docs/diseno-ui.md` §5: correcciones aplicadas; `GLOSARIO.md` si aparece término nuevo; `docs/plan-fase-4.md`: cierre provisional con desviaciones (como fases 2–3). *(Cierre: `docs/diseno-ui.md` §5 no se actualizó en el pase final de documentación.)*

## Autorrrevisión del plan

- Cobertura: esquema/migración (T1), importación/metadatos/portada/duplicados (T2), shell/tema (T3), biblioteca/orden/búsqueda/filtros (T4), detalle/edición (T5), voces (T6), aceptación (T7), docs (T8).
- Riesgo principal localizado: la migración v1→v2 obliga a recrear `conversion_jobs` para la FK; se prueba con `MigrationTestHelper` y datos reales de la fase 3 (T1).
- Consistencia: `ConversionJobEntity` sigue siendo la única verdad del estado/rutas de conversión; `LibraryRow` la cruza para badges y filtros.
- Decisiones abiertas marcadas (1 PDF, 2 tema, 3 portadas, 4 colecciones): no se inventan, se resuelven al ejecutar la tarea.

## Decisiones resueltas (2026-09-12)

1. **Portada PDF:** placeholder (sin render) en fase 4; el PDF se importa sin portada y se edita a mano si hace falta.
2. **Tema:** M3 oscuro por defecto + opción claro/sistema con DataStore **ya en fase 4** (toggle en Ajustes).
3. **Portadas:** `BitmapFactory` + `LruCache` (sin dependencia nueva). Coil queda como mejora futura.
4. **Colecciones/etiquetas:** chips dentro de «Editar metadatos»; pantalla dedicada en fase 6.

## Cierre (2026-09-13)

✅ **Implementada y verde en el S23:** `:data` **59/59** (Room v2, `Migracion1a2Test`, `BookDaoTest`, `VoiceDaoTest`, `BookmarkDaoTest`, audios) y `:app` **69/69** (biblioteca, detalle, voces, shell), 0 *skipped*. JVM: `:core` 189 · `:data` 48 · `:app` 210. La migración v1→v2 conserva la cola de la fase 3 y quedó validada con `MigrationTestHelper` en el dispositivo.

Desviaciones registradas: sin `takePersistableUriPermission` (copia inmediata con `.part`+rename); sin Coil (`BitmapFactory`+`LruCache`); edición como hoja, no como ruta; la búsqueda embebida/escapada va sin args porque `@RawQuery` recibe un único `String`.

⚠️ **Pendiente:** importar de verdad los 42 EPUB desde el teléfono y la pasada manual de UX (jank, edición reflejada); el test instrumentado de corpus (`ImportacionCorpusTest`) no se escribió. `docs/diseno-ui.md` §5 no se actualizó en el pase de documentación final.
