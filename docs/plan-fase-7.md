> **Actualizacion 2026-11-28:** el proyecto reemplazo Piper por **Kokoro 82M multi-lang v1.0 int8**. El contenido historico se conserva como evidencia de la fase anterior; el estado vigente esta en README.md e inicio.md.

# Plan de implementación — Fase 7 (importar por carpeta, voces en línea y modo lectura)

> **Nota (2026-11-28):** el buscador y la descarga de libros online
> (Open Library primero, **Gutendex/Project Gutenberg** después) se **retiraron
> del producto** a pedido del dueño: pantalla, ViewModel, cliente, parser de
> `:core`, `BookDownloader`, sus tests y todos los accesos de UI. Lo que sigue
> sobre T2/Gutendex en este documento es **histórico** y no describe el árbol
> actual; el resto de la fase 7 (carpeta, voces y lector) sigue vigente.
>
> **Nota (2026-09-14):** la tarea 2 se implementó con Open Library y después se
> **sustituyó por Gutendex (Project Gutenberg)**; donde este plan diga «Open
> Library», léase «Gutenberg (Gutendex)». Evidencia y números en la sección
> «Cierre».

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** importar una carpeta entera por SAF (no solo ficheros sueltos), buscar y descargar libros de dominio público de **Project Gutenberg (Gutendex)** con copia visible en el dispositivo, descargar y previsualizar voces sherpa-onnx desde sus fuentes oficiales con checksum, y leer el texto de EPUB/PDF en una pantalla de lectura con salto al audio por párrafo cuando exista.

**Architecture:** `:core` gana un lector JSON genérico (`JsonLigero`, a mano como el sidecar) y los parsers puros de las APIs (Open Library, metadatos de Internet Archive, árbol de HuggingFace), testeables en JVM. `:app` gana un `red/DescargadorHttp` reanudable por `Range` (206 verificado en los tres hosts) y tres flujos: `biblioteca/CarpetaScanner` (SAF `OPEN_DOCUMENT_TREE` → `BookImporter`, sin canal de importación nuevo), `gutendex/` (búsqueda + descarga + copia pública con MediaStore; antes `openlibrary/`) y `voz/catalogo/` (catálogo verificado + tar.bz2 con sha256 + extracción con commons-compress + preview MP3 en streaming). La lectura (`lector/`) no toca Room: extrae el texto original del origen (`EpubReader` / `PdfBookBuilder`) una vez por capítulo y lo cachea en `filesDir/read/<bookId>/<cap>.txt`; el tap-para-oir reutiliza el sidecar existente y un `playFrom` nuevo del reproductor. Las descargas son **solo manuales**: INTERNET se añade en T2, pero nada de red durante conversión ni reproducción.

**Tech Stack:** Kotlin/JVM puro en `:core` (JSON a mano, sin `org.json`) · `HttpURLConnection` (sin OkHttp/Retrofit) · commons-compress **1.28.0** Apache-2.0 (tar.bz2 de voces) · MediaStore.Downloads · Media3 1.11.0 (preview de muestras) · Room v2 **sin migración** · Compose BOM 2026.09.00 · DataStore 1.2.1.

## Global Constraints

- WORKING MODE (dueño, 2026-09-12): cada tarea corre sólo JVM tests + `:app:assembleDebug` + `:app:compileDebugAndroidTestKotlin`; los instrumentados se **escriben** y se ejecutan en la oleada final de dispositivos (T8).
- `:core` sigue sin `android.*` y sin dependencias nuevas: los parsers JSON son a mano, con el estilo de `SidecarJson` (BOM, escapes, errores con línea/columna).
- **Sin migración Room:** el texto de lectura se cachea en ficheros (`filesDir/read/`), no en una tabla; la fase no cambia el esquema v2.
- **Solo se añade `INTERNET`** (permiso normal, sin prompt): HTTPS en todos los hosts, sin `usesCleartextTraffic`. Nada de `ACCESS_NETWORK_STATE`: sin red, la petición falla y se muestra «Sin conexión».
- Toda descarga es **manual, en primer plano y cancelable**: no hay trabajo en segundo plano, ni durante la conversión, ni durante la reproducción. Los `.part` se conservan para reanudar y se borran al cancelar explícitamente.
- **Credenciales de API:** Gutendex **no exige API key**; se mantiene `User-Agent` propio (`Audilibros/0.1 (Android; https://github.com/artur282)`) y ritmo ≥ 350 ms entre peticiones (el correo que pedía Open Library dejó de aplicar al sustituirse por Gutendex).
- **Nunca se ofrece material con préstamo/DRM:** aplicaba a los ítems de Internet Archive de Open Library; Gutendex solo publica dominio público de Project Gutenberg. La descarga usa la URL directa de `formats["application/epub+zip"]`.
- La descarga de voces usa **fuentes oficiales verificadas** (release `tts-models` de k2-fsa y mirror `csukuangfj/vits-piper-*` de HuggingFace), con sha256 (asset `digest` / `lfs.oid`) y extracción a `filesDir/voices/<voiceId>/` con el rename atómico de `VoiceImporter`.
- UI según `docs/diseno-ui.md`: M3 oscuro ámbar, sin pestañas inferiores, español, cabeceras = pantalla real. Las pantallas nuevas (`gutenberg`, `lector`) no tienen lámina: se construyen con los tokens existentes y se documentan en T6/T8.
- Docs en el mismo commit que el código que invalidan; sin commits sin autorización.

## Investigación verificada (2026-09-12/13)

> ⚠️ Las filas 1–5, 13 y 14 son la evidencia **histórica de Open Library** (la base con la que se implementó T2); la evidencia de **Gutendex** está en «Cierre → Sustitución posterior» (`?languages=es` → 920, re-verificado el 2026-09-14).

Todo lo de esta tabla se comprobó con peticiones reales (curl/HEAD) o con el SDK local; lo no verificado va marcado ⚠️.

| # | Hecho | Evidencia |
|---|---|---|
| 1 | **Open Library search** responde 200 y acepta `fields` con las claves necesarias | `https://openlibrary.org/search.json?q=the+time+machine+h+g+wells&fields=title,author_name,first_publish_year,cover_i,ia,key,language,ebook_access,public_scan_b&limit=10` → 200, `numFound 277`; el primer doc trae `title`, `author_name:["H. G. Wells"]`, `cover_i:9009316`, `ia:[…]`, `ebook_access:"public"`, `public_scan_b:true` |
| 2 | `ocaid` vive en las **ediciones**, no en el search | `https://openlibrary.org/works/OL52267W/editions.json` → p. ej. `{"key":"/books/OL7512934M","ocaid":"timemachineschcl00hgwe"}` |
| 3 | **Metadatos por ítem** de IA devuelven la lista de ficheros | `https://archive.org/metadata/timemachineinven00welluoft` → 200; `metadata.access-restricted-item` ausente; `files[]` con `name`, `format`, `size` |
| 4 | **Descarga directa de un ítem público** funciona con el patrón `download/<ocaid>/<name>` | EPUB `…/timemachineinven00welluoft.epub` → 200 `application/epub+zip` 4.796.528 B · PDF → 200 `application/pdf` 6.538.182 B · DJVU `…_djvu.txt` → 200 `text/plain` 226.677 B |
| 5 | **Los libros de préstamo se distinguen y su descarga da 403** | `https://archive.org/metadata/timemachine0000well_u3o9` → `access-restricted-item: true`, colección `inlibrary`, ficheros `.epub`/`.pdf`/`_djvu.txt` con `private: true`; `https://archive.org/download/…/timemachine0000well_u3o9.epub` → **403** |
| 6 | **Voces sherpa-onnx**: 25 assets `vits-piper-es*` con tamaño exacto | `https://api.github.com/repos/k2-fsa/sherpa-onnx/releases/tags/tts-models` → 643 assets; `es_ES-davefx-medium` 67.184.952 B · `es_MX-claude-high` 67.207.890 B · `es_ES-sharvard-medium` 80.318.184 B · `es_ES-carlfm-x_low` 26.520.563 B · `es_AR-daniela-high` 115.562.134 B |
| 7 | **Checksum publicado por GitHub** y descarga con 302→200 | asset JSON trae `"digest": "sha256:a3f6beb5…b22"`; HEAD del `.tar.bz2` → 302 a `release-assets.githubusercontent.com` → 200 `application/octet-stream` `Content-Length: 67184952` |
| 8 | **Estructura del tar.bz2** (verificada bajando `carlfm-x_low`, 26,5 MB) | 397 entradas: `vits-piper-es_ES-carlfm-x_low/{es_ES-carlfm-x_low.onnx, tokens.txt, espeak-ng-data/ (392 ficheros), MODEL_CARD}`; **sin `test_wavs/`** |
| 9 | **Muestras de audio por voz** en el mirror `rhasspy/piper-voices` | `https://huggingface.co/rhasspy/piper-voices/resolve/main/es/es_ES/davefx/medium/samples/speaker_0.mp3` → 200 `audio/mpeg` 191.084 B; también `es_MX/claude/high`, `es_ES/sharvard/medium` (`speaker_0` **y** `speaker_1`), `es_ES/carlfm/x_low`, `es_AR/daniela/high`, `es_MX/ald/medium`, `mls_9972/low`, `mls_10246/low`. ⚠️ `es_ES-miro-high` no existe en `rhasspy/piper-voices` (404): **sin muestra** |
| 10 | **Segunda fuente (HuggingFace) es viable** | `https://huggingface.co/api/models/csukuangfj/vits-piper-es_ES-carlfm-x_low/tree/main?recursive=true` → 200, 399 entradas en **una** petición; `onnx` con `lfs.oid` sha256; `tokens.txt` y 391 ficheros de `espeak-ng-data/`; `…/resolve/main/<ruta>` → 200 |
| 11 | **Reanudación por `Range`** en los tres hosts | `Range: bytes=0-99` → **206/100 B** en GitHub release, Archive.org y HuggingFace CDN |
| 12 | **MediaStore no admite EPUB/PDF en `Audiobooks/`** | AOSP `MediaProvider.ensureFileColumns` (`android-10.0.0_r47` y master): para `FILES` los directorios primarios permitidos son **`[Download, Documents]`**; `Audiobooks` solo se permite en `AUDIO_MEDIA`, que es la colección de audio. `RELATIVE_PATH` documenta que el contenido debe ir bajo un directorio primario relevante al tipo. Local: `Environment.DIRECTORY_AUDIOBOOKS = "Audiobooks"` existe (SDK 37) |
| 13 | **Portadas** de Open Library | `https://covers.openlibrary.org/b/id/9009316-M.jpg` → 200 `image/jpeg` |
| 14 | **Límites de la API de Open Library** | `https://openlibrary.org/developers/api`: 1 req/s sin identificar, 3 req/s con `User-Agent` + email; pide cachear y no usar la API como backend masivo |
| 15 | **commons-compress 1.28.0** disponible en Maven Central (Apache-2.0) | `https://repo1.maven.org/maven2/org/apache/commons/commons-compress/1.28.0/` → 200; último estable |
| 16 | **Estado de partida del repo** | `AndroidManifest.xml` **no** tiene `INTERNET`; `VoiceImporter` ya sabe validar las 3 piezas de una voz y hacer staging+rename atómico; `BookImporter.importDocuments` ya importa bytes con dedupe SHA-256; `EpubReader.read` devuelve capítulos con párrafos originales; `PdfBoxInspector` arma `PdfBookBuilder`; `ConversionStorage` no tiene raíz de lectura |

## Decisiones cerradas y ⚠️ abiertas

1. **Carpeta pública por defecto: `Download/Audilibros/`, no `Audiobooks/`.** MediaStore rechaza EPUB/PDF en `Audiobooks/` (`IllegalArgumentException: Primary directory Audiobooks not allowed for content://media/external/file; allowed directories are [Download, Documents]`, código AOSP citado). Se implementa `MediaStore.Downloads` + `RELATIVE_PATH="Download/Audilibros"` + `IS_PENDING` en API 29+, y en API 26–28 la copia privada `filesDir/descargas/` con **«Guardar en…» (SAF `ACTION_CREATE_DOCUMENT`)** para que el dueño elija `Audiobooks/` a mano donde sí puede. ⚠️ **Pregunta al dueño:** ¿se acepta `Download/Audilibros/` como carpeta pública por defecto, dejando «Guardar en…» para `Audiobooks/`? (Es la única vía soportada por la plataforma sin `MANAGE_EXTERNAL_STORAGE`.)
2. **Texto de lectura: caché en ficheros + reextracción, sin Room.** El coste de una migración v2→v3 por datos derivados no se justifica; el texto sale del origen que ya se copia al importar (`sourcePath`) y se cachea por capítulo. `BookDataCleaner` borra `read/<bookId>` al borrar el libro.
3. **Preview de voces = MP3 de `rhasspy/piper-voices` en streaming**. Si una voz no tiene muestra (`es_ES-miro-high`), el botón se muestra deshabilitado con «Sin muestra» — no se inventa audio ni se descarga el modelo para probarlo. ~~Por eso `es_ES-miro-high` queda **fuera del catálogo**~~ (implementado después: `miro` y `glados` entran en el catálogo **sin vista previa**).
4. **Dos fuentes de voces, con GitHub por defecto.** GitHub (1 `.tar.bz2`, checksum `digest`) es la principal; HuggingFace (mismos 3 componentes, 399 ficheros en una petición de árbol, checksum `lfs.oid`) es la alternativa cuando GitHub falle o el dueño la elija.
5. **JSON a mano con un parser genérico nuevo** (`JsonLigero`) en `:core`: evita triplicar el tokenizador de `SidecarJson` y mantiene el test JVM sin `org.json` (los unit tests de Android no pueden usar las clases stub). ⚠️ Desviación consciente del estilo «parser por formato»: se documenta en T8.
6. **Lectura en el mismo shell, sin lector de EPUB embebido (Readium).** Se pinta texto plano por párrafos con `LazyColumn`; el EPUB/PDF es solo fuente de texto. Sin láminas para `lector`/`gutenberg`: ⚠️ se construyen con los tokens de `docs/diseno-ui.md` y quedan anotadas para una futura lámina.

## Estructura de ficheros

```
core/.../json/JsonLigero.kt + core/src/test/.../json/JsonLigeroTest.kt
core/.../online/OpenLibraryJson.kt · ArchiveMetadataJson.kt · HuggingFaceTreeJson.kt (+ tests)
app/.../red/DescargadorHttp.kt · DescargadorHttpUrlConnection.kt
app/.../biblioteca/CarpetaScanner.kt · ListadorDeCarpetaDocumentFile.kt · ImportadorBiblioteca.kt
app/.../biblioteca/BibliotecaViewModel.kt + tests JVM
app/.../openlibrary/OpenLibraryClient.kt · OpenLibraryViewModel.kt · PantallaOpenLibrary.kt · PortadasOpenLibrary.kt
app/.../openlibrary/RitmoOpenLibrary.kt · modelo de descarga
app/.../almacenamiento/BibliotecaPublica.kt (MediaStore.Downloads)
app/.../voz/catalogo/VocesRemotas.kt (+ test) · app/.../voz/descarga/DescargadorDeVoces.kt
app/.../voz/ReproductorDeMuestra.kt · ExoPlayerMuestra.kt
app/.../lector/FuenteDeTextoDeLibro.kt · FuenteDeTextoDeApp.kt · LectorTextCache.kt
app/.../lector/LectorViewModel.kt · PantallaLector.kt (+ HojaLectura.kt)
app/.../playback/PlaybackConnection.kt (+playFrom) · app/.../player/PlaybackController.kt (+playFrom)
app/.../conversion/ConversionStorage.kt (+readRoot/readFile) · app/.../biblioteca/BookDataCleaner.kt
data/.../settings/SettingsRepository.kt (+AjustesDeLectura) · data/.../ProgressRepository.kt (solo lectura)
app/.../ui/AudilibrosAppShell.kt (+Ruta.OpenLibrary/Ruta.Lector) · PantallaAjustes.kt
gradle/libs.versions.toml (+commonsCompress) · app/build.gradle.kts · app/src/main/AndroidManifest.xml (+INTERNET)
app/src/androidTest/... · docs/diseno-ui.md · docs/runbook-s23.md · INVESTIGACION.md
```

> **Retirados con la migración a Gutendex:** `core/.../online/OpenLibraryJson.kt`, `ArchiveMetadataJson.kt`, `app/.../openlibrary/*` (cliente, ViewModel, pantalla, portadas) y sus tests; el árbol actual es `core/.../online/GutendexJson.kt` + `app/.../gutendex/*` (ver `Cierre` y `ARQUITECTURA.md` §3).

**Láminas de referencia:** `voces_y_cola_de_conversi_n_audilibros` (catálogo de voces: "Descargas solo por Wi-Fi" pasa a "Descargas manuales solo Wi-Fi") · `cat_logo_de_voces_audilibros` (borrado con tamaño; ahora también descarga) · `importar_libros_revisi_n_y_ocr` (selector de ficheros; se añade carpeta) · `ajustes_y_diccionario_audilibros` (tamaño de texto ya previsto) · `reproductor_read_along_audilibros` (tono del lector).

---

### Tarea 1: Importación por carpeta (SAF `OPEN_DOCUMENT_TREE`)

**Files:** `app/.../biblioteca/CarpetaScanner.kt`, `app/.../biblioteca/ListadorDeCarpetaDocumentFile.kt`, `app/.../biblioteca/ImportadorBiblioteca.kt` (interfaz + `ImportadorDeApp`), `app/.../biblioteca/BibliotecaViewModel.kt`, `app/.../biblioteca/PantallaBiblioteca.kt` + nuevo `app/.../biblioteca/HojaImportar.kt`; tests JVM `app/src/test/.../biblioteca/CarpetaScannerTest.kt`, `BibliotecaViewModelCarpetaTest.kt`.

**Interfaces:** Consumes `BookImporter.import(uris, policy, onProgress)` y `ImportProgress` (fase 4). Produces `data class EntradaDeCarpeta(nombre, ruta, esDirectorio, uri: String)`; `fun interface ListadorDeCarpeta { fun entradasDe(uri: String): List<EntradaDeCarpeta> }`; `CarpetaScanner.esDocumentoDeLibro(nombre): Boolean` (`.epub`/`.pdf`, sin distinguir mayúsculas, ignora nombres que empiezan por `.`); `CarpetaScanner.documentosDe(raiz, listar): List<EntradaDeCarpeta>` (recursivo, sin ciclos por URI); `ImportadorBiblioteca.importarCarpeta(treeUri: Uri, onProgress): ImportReport`; `BibliotecaViewModel.onImportarCarpeta(treeUri)` y estado `importing` con `total = 0` durante el barrido (la UI muestra «Buscando EPUB y PDF…»).

- [x] TDD del filtro y la recursión en JVM con un `ListadorDeCarpeta` falso (anidamiento, mayúsculas, `.epub`/`.pdf`, otros formatos, directorios vacíos, nombres ocultos); `./gradlew :app:testDebugUnitTest`.
- [x] Adaptador `ListadorDeCarpetaDocumentFile(context)` sobre `DocumentFile.fromTreeUri` → `listFiles()`; no se pide `takePersistableUriPermission` (la importación copia al vuelo, como en fase 4).
- [x] `ImportadorDeApp.importarCarpeta`: barrido → `importer.import(uris, policy = CONSERVAR, onProgress)`; el dedupe por SHA-256 de `BookImporter` ya cubre repetidos dentro de la carpeta y contra la biblioteca; un fallo no detiene el resto (informe `failed`).
- [x] UI: `OpenDocumentTree` en `PantallaBiblioteca` y `HojaImportar` con tres opciones: «Elegir archivos» (picker actual), «Escanear carpeta» (tree) y «Buscar en Gutenberg» (navega, T2); el estado vacío mantiene «Importar primer libro».
- [x] `:app:assembleDebug` + `:app:compileDebugAndroidTestKotlin`; instrumentado escrito `CarpetaScannerDocumentFileTest` (árbol real en `getExternalFilesDir`).
- [ ] Commit (si el dueño autoriza): `feat: importar por carpeta con OPEN_DOCUMENT_TREE`.

### Tarea 2: Open Library + descarga de dominio público + copia pública *(sustituida por Gutendex; ver «Cierre»)*

> **Posterior (2026-09-13/14):** el flujo se reemplazó por **Gutendex (Project Gutenberg)** — URL directa del EPUB, sin resolver ediciones. El código y los tests de Open Library se eliminaron; la infraestructura compartida (`DescargadorHttp`, `BookImporter`, `BibliotecaPublica`, `EspacioEnDisco`, `MensajeDeRed`, ritmo) se conservó. Abajo queda la descripción histórica de lo que se implementó primero.

**Files:** `core/.../json/JsonLigero.kt`, `core/.../online/OpenLibraryJson.kt`, `core/.../online/ArchiveMetadataJson.kt`, `app/.../red/DescargadorHttp.kt` + `DescargadorHttpUrlConnection.kt`, `app/.../openlibrary/RitmoOpenLibrary.kt`, `OpenLibraryClient.kt`, `OpenLibraryViewModel.kt`, `PantallaOpenLibrary.kt`, `PortadasOpenLibrary.kt`, `app/.../almacenamiento/BibliotecaPublica.kt`, `AudilibrosApp.kt`, `app/src/main/AndroidManifest.xml` (+`INTERNET`); tests JVM `JsonLigeroTest`, `OpenLibraryJsonTest`, `ArchiveMetadataJsonTest`, `RitmoOpenLibraryTest`, `OpenLibraryViewModelTest`; instrumentado escrito `BibliotecaPublicaTest`.

**Interfaces:** Produces `sealed interface JsonValor { Objeto, Lista, Texto, Numero, Booleano, Nulo }` + `JsonLigero.parse(json): JsonValor` (BOM, escapes `\uXXXX`, errores con línea/columna, `JsonFormatException`); `LibroOpenLibrary(key, titulo, autores: List<String>, anio: Int?, coverId: Int?, iaIds: List<String>, accesoEbook: String?, esDominioPublico: Boolean)`; `OpenLibraryJson.busqueda(json): List<LibroOpenLibrary>`; `ArchivoInternetArchive(nombre, formato, sizeBytes, privado)`; `ItemInternetArchive(id, restringido, archivos)`; `ArchiveMetadataJson.item(json): ItemInternetArchive` y `elegirArchivoLibro(item): ArchivoInternetArchive?` (**prefiere** `<id>.epub`/formato EPUB; si no, `<id>.pdf`/«Text PDF»; descarta `private`, `*.lcpdf`, `*_encrypted.pdf`, y si no hay EPUB/PDF devuelve `null`); `data class RespuestaDeDescarga(codigoHttp: Int, bytesTotales: Long, reanudada: Boolean)`; `interface DescargadorHttp` con `descargar(url, destino, onProgress): RespuestaDeDescarga` (usa `Range` si `destino` ya tiene bytes; 206 reanuda, 200 reinicia, 416 = completo) y `getTexto(url): String`; `BibliotecaPublica.guardar(nombre, mime, bytes): Uri?` (MediaStore.Downloads en 29+, `null` en 26–28); `ClienteOpenLibrary.buscar(consulta, soloEspanol)`, `itemPublico(iaIds)`, `descargarLibro(item, archivo, onProgress)`; `OpenLibraryUiState(consulta, buscando, resultados, seleccionado, descargando, informe, error, soloEspanol)`; `Ruta.OpenLibrary`.

- [x] TDD de `JsonLigero` con fixtures reales mínimos: objeto/lista anidados, `null`, booleanos, números, `\u`, comillas escapadas, JSON truncado (excepción con contexto).
- [x] TDD de `OpenLibraryJson` con la respuesta real capturada (`numFound` 277, `ia[]`, campos ausentes y `null`, `author_name` como lista) y de `ArchiveMetadataJson` con los dos ítems verificados: el público (`access-restricted-item` ausente, `.epub` no privado) y el de préstamo (`true`, `.epub` `private: true` → `null`).
- [x] `DescargadorHttpUrlConnection`: HTTPS, `User-Agent`, `Range`, stream a `.part` con progreso, cancelación que no borra el `.part`, verificación de tamaño final; sin red en tests (fake).
- [x] `ClienteOpenLibraryHttp`: URLs exactas `https://openlibrary.org/search.json?q=…&fields=key,title,author_name,first_publish_year,cover_i,ia,ebook_access,public_scan_b&limit=20` (+`&language=spa` con «Solo español»), `https://archive.org/metadata/<id>` y `https://archive.org/download/<id>/<archivo>`; candidatos `iaIds` en orden hasta 5 con `RitmoOpenLibrary` (≥350 ms); caché en memoria por consulta; error claro si no hay edición pública descargable («No hay EPUB/PDF de dominio público en las ediciones de este libro»).
- [x] `BibliotecaPublicaMediaStore`: `MediaStore.Downloads.getContentUri(VOLUME_EXTERNAL_PRIMARY)`, `DISPLAY_NAME` saneado, `MIME_TYPE` (`application/epub+zip` / `application/pdf`), `RELATIVE_PATH = "Download/Audilibros"` (constante `AUDILIBROS_PUBLIC_DIR`), `IS_PENDING=1` → escritura → `IS_PENDING=0`; en API < 29 devuelve `null` (la UI ofrece «Guardar en…» SAF).
- [x] `OpenLibraryViewModel`: buscar (debounce 400 ms), seleccionar, descargar a `filesDir/descargas/<id>.<ext>.part` → `BookImporter.importDocuments(ImportedDocument(nombre, bytes), CONSERVAR)` (auto-alta en biblioteca) → copia pública e informe «Añadido a la biblioteca y guardado en Download/Audilibros»; duplicado → «Ya estaba en la biblioteca»; cancelar en cualquier punto.
- [x] `PantallaOpenLibrary`: campo de búsqueda + chip «Solo español», lista con portada remota (`PortadasOpenLibrary` con `BitmapFactory` + `LruCache`; `https://covers.openlibrary.org/b/id/<cover_i>-M.jpg`), autor/año, badge «Público» / «Préstamo» (deshabilitado), progreso de descarga y botón Cancelar; estado vacío/sin conexión honesto.
- [x] Manifiesto: `INTERNET`; `:app:assembleDebug`; instrumentado `BibliotecaPublicaTest` (insert en `Download/Audilibros`, visible tras `IS_PENDING=0`).
- [ ] Commit (si se autoriza): `feat: buscador Open Library y descarga de dominio público`.

### Tarea 3: Catálogo de voces en línea (descarga con checksum + muestra)

**Files:** `app/.../voz/catalogo/VocesRemotas.kt` (+ test), `core/.../online/HuggingFaceTreeJson.kt` (+ test), `app/.../voz/descarga/DescargadorDeVoces.kt` + `DescargadorDeVocesHttp.kt` (+ test JVM del plan de descarga), `app/.../voz/ReproductorDeMuestra.kt` + `ExoPlayerMuestra.kt`, `app/.../voz/VocesViewModel.kt`, `app/.../voz/PantallaVoces.kt`, `gradle/libs.versions.toml` + `app/build.gradle.kts` (+commons-compress); instrumentado escrito `VoiceDownloaderTest`, `PantallaVocesCatalogoTest`.

**Interfaces:** Produces `MuestraDeVoz(titulo, url, speakerId?)`, `OrigenDeVoz { GITHUB_TARBZ2, HUGGINGFACE_ARCHIVOS }`, `FuenteDeVoz(origen, url, sha256: String?, sizeBytes)`, `VozRemota(id, nombre, idioma, speakerId, sizeBytes, muestras, fuentes)` y `VocesRemotas.TODAS` (8 voces verificadas: davefx, claude, sharvard [speaker 0 y 1], carlfm, daniela, ald, mls_9972, mls_10246; `miro` excluida por no tener muestra, decisión 3) con URLs y tamaños de la evidencia; `HuggingFaceTreeJson.archivos(json): List<ArchivoHuggingFace(ruta, sizeBytes, sha256?)>`; `DescargadorDeVoces.descargar(voz, fuente, onProgress): File`; `ProgresoDeDescarga(vozId, fuente, fase, bytes, totalBytes, archivosHechos, archivosTotales)`; `ReproductorDeMuestra { val urlSonando: StateFlow<String?>; reproducir(url); detener() }`; `VocesUiState.catalogoRemoto: List<EstadoVozRemota>`; `VocesViewModel.onDescargarVoz(id)`, `onDescargaAlternativa(id)`, `onCancelarDescarga()`, `onReproducirMuestra(url)`, `onDetenerMuestra()`.

- [x] Test JVM de integridad del catálogo: ids únicos, todo HTTPS, tamaños > 0, sha256 de 64 hex (los del release), exactamente las fuentes/muestras esperadas; `HuggingFaceTreeJson` con el árbol real capturado (399 entradas, `onnx` con `lfs.oid`, `tokens.txt`, `espeak-ng-data/`).
- [x] `DescargadorDeVocesHttp` — GitHub: `.tar.bz2` a `voices/.download/<id>.tar.bz2.part` con `Range`, sha256 del asset antes de extraer; HuggingFace: árbol recursivo (1 petición), descarga secuencial de cada fichero con `lfs.oid` verificado, `espeak-ng-data/` incluido.
- [x] Extracción **tar.bz2** con `BZip2CompressorInputStream` + `TarArchiveInputStream` (commons-compress 1.28.0) a `voices/.import/tmp-<uuid>/` despojando el directorio raíz (`vits-piper-<id>/` → piezas directas en `tmp/`); al terminar, `replaceDirectory(staging, voices/<id>)`; cancelar/fallar limpia el staging; `./gradlew :app:testDebugUnitTest` con un `.tar.bz2` mínimo fixture.
- [x] `ReproductorDeMuestra` con `ExoPlayer` propio (Media3 ya presente) que reproduce el MP3 remoto en streaming y se libera al salir de la pantalla; sin `INTERNET` no hay preview (mensaje).
- [x] `VocesViewModel`: `catalogoRemoto` se reconcilia con `VoiceCatalog.scan` (instalada = badge, sin botón de descarga), descarga en serie (una a la vez), cancelable, con fase y bytes; al terminar, `reconciliar()` + recuento de tamaños; error por fuente con oferta de «Probar desde HuggingFace»; la copia de texto de la cabecera pasa a «Descargas manuales bajo demanda; nada de red al convertir ni al reproducir».
- [x] `PantallaVoces`: sección «Voces en línea» (tarjeta por voz: nombre, idioma, tamaño, hablante, botón Muestra/Detener, botón Descargar con progreso/cancelar, badge Instalada); las voces sin muestra llevan «Sin muestra» deshabilitado.
- [x] Catálogo: `commons-compress` en `libs.versions.toml` + `:app`; `:app:assembleDebug`.
- [ ] Commit (si se autoriza): `feat: descarga de voces en línea con checksum y muestra`.

### Tarea 4: Modo lectura (`PantallaLector`)

**Files:** `app/.../lector/LectorTextCache.kt`, `FuenteDeTextoDeLibro.kt`, `FuenteDeTextoDeApp.kt`, `LectorViewModel.kt`, `PantallaLector.kt` + `HojaLectura.kt`, `data/.../settings/SettingsRepository.kt` (+`AjustesDeLectura`), `app/.../playback/PlaybackConnection.kt` + `app/.../player/PlaybackController.kt` (+`playFrom`), `app/.../conversion/ConversionStorage.kt` (+`readRoot`/`readFile`), `app/.../biblioteca/BookDataCleaner.kt`, `app/.../ui/AudilibrosAppShell.kt`; tests JVM `LectorTextCacheTest`, `FuenteDeTextoDeAppTest` (EPUB fixture), `LectorViewModelTest`.

**Interfaces:** Consumes `BookEntity.format/sourcePath`, `EpubReader.read`, `PdfBookBuilder.build` + `PdfBoxTextProvider` (seam ya existente), `ChapterRepository.observeForBook`, `ProgressRepository.find`, `ConversionJobRepository.find(bookId, capítulo)?.sidecarPath`, `PlaybackController`. Produces `CapituloDeLectura(index, title?, paragraphs: List<String>)`; `interface FuenteDeTextoDeLibro { suspend fun capitulosDe(book: BookEntity): List<CapituloDeLectura> }`; `LectorTextCache(root).leer(bookId, index): List<String>?`, `.escribir(bookId, index, paragraphs)` (`.part` + rename), `.invalidar(bookId)`; `ConversionStorage.readFile(bookId, index)`; `AjustesDeLectura.tamanoTextoSp: Flow<Int>` (14–30, por defecto 18) + `interlineado: Flow<Float>` (1,2–2,0; por defecto 1,6) + setters; `PlaybackController.playFrom(bookId, chapterIndex, positionMs)`; `LectorUiState(titulo, capitulos, chapterIndex, parrafos, cargando, error, tamanoSp, interlineado, audioDisponible, reproduciendo)`; `Ruta.Lector(bookId, chapterIndex)`.

- [x] TDD de `LectorTextCache` con directorios temporales (ida y vuelta, párrafos vacíos, `.part` no se lee, invalidar).
- [x] `FuenteDeTextoDeApp`: EPUB → `EpubReader.read(bytes).chapters`; PDF → `PdfExtractionResult.Extracted.book.chapters` o lista vacía con aviso honesto si `NeedsOcr` (mismo criterio de fase 4: no se promete OCR).
- [x] `LectorViewModel`: al abrir, capítulo inicial = `ProgressRepository.find(bookId)?.chapterIndex` (si existe) o 0; `cargarCapitulo` primero `LectorTextCache.leer` y, si falta, `fuente.capitulosDe(book)` (una extracción por libro) → escribe toda la caché → pinta; navegación anterior/siguiente y hoja de capítulos (`ChapterRepository`); `audioDisponible` si el capítulo tiene sidecar; `onParrafoTap(i)` → `playback.playFrom(bookId, capítulo, startMsDelPárrafo)` donde `startMs` es el primer utterance con `para == i` (alineación garantizada: `BookSegmenter` numera párrafos sobre la misma lista que lee `EpubReader`); PDF sin audio: sin acción, con nota.
- [x] `playFrom` en `PlaybackConnection`: como `play(bookId)` pero con `startIndex = queue.chapters.indexOfFirst { it.chapterIndex == chapterIndex }` y `startPositionMs` explícitos; se añade a la interfaz para el doble JVM.
- [x] `PantallaLector`: cabecera con título del libro y capítulo, texto por párrafos en `LazyColumn` (18 sp/1,6 por defecto, figuras legibles, ancho de lectura), botones ‹ ›, hoja «Lectura» (tamaño 14/16/18/20/24 y interlineado 1,2/1,5/1,8 persistidos en DataStore) y `SelectionContainer` para copiar; si hay audio, chip «Escuchar desde aquí» por párrafo; aviso «PDF sin capa de texto» o «Sin audio convertido» cuando toque.
- [x] `BookDataCleaner` borra `read/<bookId>`; `AjustesDeLectura` implementada en `SettingsRepository` (claves `lectura_tamano_sp`, `lectura_interlineado`).
- [x] `:app:assembleDebug` + `:app:compileDebugAndroidTestKotlin`; instrumentado escrito `PantallaLectorTest` (texto visible, cambio de tamaño, tap en párrafo con sidecar falso).
- [ ] Commit (si se autoriza): `feat: modo lectura con caché de texto y salto al audio por párrafo`.

### Tarea 5: Políticas de red, errores y cancelación

**Files:** `app/src/main/AndroidManifest.xml` (revisión final de `INTERNET`), `ARQUITECTURA.md` (nueva subsección de red/almacenamiento online), `docs/diseno-ui.md`, `app/.../openlibrary/PantallaOpenLibrary.kt`, `app/.../voz/PantallaVoces.kt`, `app/.../lector/PantallaLector.kt` (estados), tests de cancelación en `app/src/test/...`.

**Interfaces:** Consumes `DescargadorHttp`, `DescargadorDeVoces`, `DescargadorDeVocesHttp`. Produces `MensajeDeRed.desde(error: Throwable): String` («Sin conexión. Las descargas son manuales: vuelve a intentarlo cuando tengas red.» para `UnknownHostException`/`ConnectException`/`SocketTimeoutException`, mensaje específico para HTTP 4xx/5xx) reutilizado por las tres pantallas.

- [x] Auditoría escrita: `grep` de `http://`/`URL(`/`openConnection` en `:tts`, `:core`, `app/playback` y `app/conversion` → 0 llamadas (conversión y reproducción siguen 100 % offline); lo único con red son las tres pantallas de descarga.
- [x] Cancelación verificada en tests: cancelar una descarga deja `.part` reanudable; cancelar una descarga de voz no deja voz a medias (`replaceDirectory` atómico + limpieza de `.import/tmp-*`); cancelar la importación no revienta `BookImporter` (`CancellationException` re-lanzada, ya probado en fase 4).
- [x] Estados honestos en UI: sin conexión, HTTP 403/404 del ítem («Esta edición exige préstamo y no se descarga»), checksum inválido («La descarga llegó corrupta; se descartó»), tamaño insuficiente en disco (`StatFs`), reintentar/cancelar siempre visibles.
- [x] Documentar en `ARQUITECTURA.md` la política: «Red solo para descargas manuales; nada durante conversión ni reproducción; en modo avión la app entera funciona salvo esas tres pantallas»; actualizar `app/.../PantallaVoces` y el caption del catálogo.
- [x] `:app:assembleDebug` + JVM tests verdes.
- [ ] Commit (si se autoriza): `docs: política de red y estados de descarga`.

### Tarea 6: Integración de UI (biblioteca, detalle, ajustes, rutas)

**Files:** `app/.../biblioteca/HojaImportar.kt`, `PantallaBiblioteca.kt`, `app/.../biblioteca/PantallaDetalleLibro.kt`, `app/.../ui/AudilibrosAppShell.kt`, `app/.../ui/ajustes/PantallaAjustes.kt`, `docs/diseno-ui.md`; tests instrumentados actualizados de Biblioteca/Detalle/Shell.

**Interfaces:** Consumes `Ruta.Gutenberg` (T2, antes `Ruta.OpenLibrary`) y `Ruta.Lector` (T4). Produces rutas `"gutenberg"` (título «Gutenberg») y `"leer/{bookId}?capitulo={capitulo}"` (título «Lectura»); entrada en el menú ⋮ «Gutenberg» además de la hoja de importación; botón «Leer» en `PantallaDetalleLibro` (secundario, junto a «Reproducir»; habilitado siempre que existan capítulos, incluso sin audio; en `NEEDS_OCR` deshabilitado con el aviso de OCR de fase 4); en Ajustes, secciones «Lectura» (chips de tamaño/interlineado enlazados a `AjustesDeLectura`) y «Descargas» (texto de política + carpeta pública `Download/Audilibros` + botón «Guardar copia en…» que lanza `ACTION_CREATE_DOCUMENT` para guardar el origen del libro en la carpeta que el dueño elija, p. ej. `Audiobooks/`).

- [x] Shell: `Ruta.Gutenberg` (antes `Ruta.OpenLibrary`) y `Ruta.Lector(bookId, chapterIndex?)` con `ViewModels` cableados por `AudilibrosApp` (mismo patrón `factory(app)`).
- [x] Detalle: botón «Leer» + callback `onLeer`; el «Reproducir» actual sigue igual.
- [x] Ajustes: secciones «Lectura» y «Descargas»; la sección de audios actual no se toca.
- [x] Biblioteca: hoja de importación con las tres opciones y ⋮ «Gutenberg»; estado de barrido de carpeta en el banner de progreso.
- [x] `docs/diseno-ui.md`: inventario + láminas pendientes (`gutenberg`, `lector`), textos definitivos, política de red y estados de descarga; en T8 se cierra el checklist.
- [x] `:app:assembleDebug` + instrumentados actualizados escritos (Biblioteca/Detalle/Shell).
- [ ] Commit (si se autoriza): `feat: integrar Open Library, lectura y carpeta en la navegación`.

### Tarea 7: Tests (JVM + instrumentados escritos; oleada final en T8)

**Files:** `core/src/test/.../json/JsonLigeroTest.kt`, `core/src/test/.../online/{OpenLibraryJsonTest,ArchiveMetadataJsonTest,HuggingFaceTreeJsonTest}.kt`, `app/src/test/.../{biblioteca/CarpetaScannerTest,biblioteca/BibliotecaViewModelCarpetaTest,openlibrary/OpenLibraryViewModelTest,openlibrary/RitmoOpenLibraryTest,voz/CatalogoVocesTest,voz/VocesViewModelDescargaTest,lector/LectorTextCacheTest,lector/LectorViewModelTest,red/DescargadorHttpPlanTest}.kt`, instrumentados `app/src/androidTest/.../{biblioteca/CarpetaScannerDocumentFileTest,almacenamiento/BibliotecaPublicaTest,openlibrary/PantallaOpenLibraryTest,voz/VoiceDownloaderTest,voz/PantallaVocesCatalogoTest,lector/PantallaLectorTest}.kt`.

**Interfaces:** Consumes todas las puertas anteriores (`ClienteOpenLibrary`, `DescargadorHttp`, `DescargadorDeVoces`, `ReproductorDeMuestra`, `FuenteDeTextoDeLibro`). Produces dobles JVM reutilizables (`ClienteOpenLibraryFalso`, `DescargadorHttpFalso`, `DescargadorDeVocesFalso`) para los ViewModels.

- [x] JVM `:core`: `JsonLigero` (casos límite), `OpenLibraryJson` (fixture real del search con 277 resultados y edición sin `ia`), `ArchiveMetadataJson` (público vs préstamo; selección EPUB > PDF; `null` sin EPUB/PDF), `HuggingFaceTreeJson` (árbol recursivo real, `lfs.oid`).
- [x] JVM `:app`: `CarpetaScanner`; descarga por `Range` con fake (206 reanudado, 200 reinicia, 416 completo, cancelación conserva `.part`, checksum inválido descarta); ViewModels con dobles (buscar → resultados, descargar → informe y auto-alta, cancelar; voces: progreso/fases y reconciliación; lector: caché/extracción/`playFrom` por párrafo); `CatalogoVocesTest` de integridad (URLs, tamaños, sha256, muestras).
- [x] Instrumentados **escritos** (no ejecutados aún): MediaStore (`Download/Audilibros` con `IS_PENDING`), SAF real por árbol, preview con un MP3 local del fixture, pantallas con dobles, lector.
- [x] `./gradlew :core:test :app:testDebugUnitTest` + `./gradlew :app:assembleDebug :app:compileDebugAndroidTestKotlin` verdes.
- [ ] Commit (si se autoriza): `test: cobertura JVM e instrumentada de la fase 7`.

### Tarea 8: Aceptación final (oleada de dispositivos) y documentación

**Files:** `app/src/androidTest/...`, `data/src/androidTest/...` (sin cambios esperados, se corre igual), `docs/runbook-s23.md`, `ARQUITECTURA.md`, `PLAN.md`, `docs/diseno-ui.md`, `INVESTIGACION.md`, `GLOSARIO.md` si aparece término, este plan.

- [x] S23/anfitrión conectado: `./gradlew :core:test :tts:connectedDebugAndroidTest :data:connectedDebugAndroidTest :app:connectedDebugAndroidTest` (runbook inalámbrico); un fallo se arregla antes de cerrar; anotar cifras en `runbook-s23.md`.
- [ ] ⚠️ **Pendiente** — Criterios de fase (manual, con el dueño): escanear una carpeta con EPUB y PDF y ver el informe (importados/duplicados/fallos); buscar p. ej. «Quijote» en **Gutenberg**, descargar el EPUB y verlo en `Download/Audilibros/` de la app Archivos y abierto en la biblioteca; probar la búsqueda/filtros de voces, previsualizar `es_ES-davefx-medium` (ya instalada) y descargar `es_MX-claude-high` con checksum verde; abrir un libro convertido en modo lectura y tocar un párrafo: el audio salta a ese párrafo (±1 frase); abrir un PDF del corpus: se lee y avisa «sin audio»; modo avión: todo funciona salvo las pantallas de descarga (Gutenberg, voces y muestras), que muestran «Sin conexión». Además, **re-ejecutar las suites de dispositivo y reconstruir el APK** tras Gutendex/voces/captura externa (hoy sin teléfono).
- [x] Docs: `ARQUITECTURA.md` §2 (commons-compress; MediaStore/Download/Audilibros y por qué no Audiobooks), §10–11 (ajustes de lectura, caché `filesDir/read`), subsección de red; `PLAN.md` §3 con el estado real de la fase 7; `INVESTIGACION.md` con la evidencia de la tabla de investigación (URLs, tamaños, 403 de préstamo, 206, AOSP); cierre de este plan con desviaciones reales.
- [ ] ⚠️ **Pendiente de otro pase:** `docs/diseno-ui.md` §5/§8 (inventario y láminas de `gutenberg`/`lector`) y `GLOSARIO.md` si aparece algún término nuevo; no se tocaron en este cierre para no mezclarlos con la evidencia de la fase.
- [ ] Commit de cierre (si se autoriza): `docs: cerrar la fase 7`.

## Autorrrevisión del plan

- Cobertura: carpeta (T1), Gutenberg (Gutendex) + descarga + copia pública (T2), voces en línea con checksum y muestra (T3), lectura (T4), política de red (T5), integración UI (T6), tests (T7), aceptación y docs (T8). Las cuatro features del encargo quedan con tarea y criterio.
- Riesgos: (a) **Audiobooks/ no es escribible** para EPUB/PDF → resuelto con `Download/Audilibros/` + SAF «Guardar en…» y decisión abierta marcada; (b) tar.bz2 en Android → commons-compress 1.28.0 verificado; (c) preview sin muestra por voz → las voces sin muestra se ofrecen «sin vista previa» (`miro`/`glados`), sin audio falso; (d) alineación párrafo original ↔ sidecar → garantizada por `BookSegmenter` (misma lista de párrafos); (e) límites de las APIs → ritmo ≥350 ms, User-Agent y caché (Gutendex no exige API key); (f) PDF grande a memoria en la importación → ya es así en fase 4 (`BookImporter` recibe bytes) y se mantiene.
- Consistencia: sin migración Room; `ConversionJobEntity` sigue siendo la única verdad de audio/sidecar; `:core` sin `android.*` ni dependencias; la única dependencia nueva (commons-compress) va en `:app`; `VoiceImporter`/`VoiceFiles`/`VoiceResolver` reutilizados sin cambios de contrato; el reproductor de fase 5 solo gana `playFrom` (aditivo).

## Preguntas abiertas (⚠️)

> Estado 2026-09-14: **2 y 3 quedaron obsoletas** con la migración a Gutendex y la ampliación del catálogo; **1 está aplicada en código** (a falta igualmente de la aceptación manual).

1. ¿Se acepta `Download/Audilibros/` como carpeta pública por defecto (única vía soportada) y se deja «Guardar en…» para elegir `Audiobooks/`? (decisión 1) — **aplicado**.
2. ~~¿Email de contacto para el `User-Agent` de Open Library (sube el límite de 1 a 3 req/s)? (Global Constraints)~~ — **obsoleta**: Gutendex no exige API key ni email.
3. ~~¿Se confirma excluir `es_ES-miro-high` del catálogo por no tener muestra pública? (decisión 3)~~ — **obsoleta**: `miro` y `glados` están en el catálogo **sin vista previa**.

---

## Cierre (2026-09-13)

**Estado:** las cuatro features del encargo están implementadas y verdes en el S23; la aceptación manual y el commit siguen pendientes ⚠️ (no autorizado). **Actualización (2026-09-14):** la búsqueda online pasó de Open Library a **Gutendex (Project Gutenberg)** y el catálogo de voces creció a **27 voces ES**; ambos cambios quedan documentados aquí y pendientes de re-probar en dispositivo.

### Entregado

- **T1 — Carpeta:** `CarpetaScanner` recursivo (`.epub`/`.pdf`, sin ciclos), `OPEN_DOCUMENT_TREE`, dedupe SHA-256, progreso de barrido y cancelación; hoja de importación con tres opciones.
- **T2 — Open Library (sustituida por Gutendex):** `JsonLigero` + parsers de las APIs en `:core` (sin `android.*`); búsqueda, solo dominio público, descarga con `Range` a `.part`, copia `Download/Audilibros/` (`MediaStore.Downloads` + `IS_PENDING`) y export de audio a `Audiobooks/` (`MediaStore.Audio`); «Guardar en…» para elegir carpeta. → ver «Sustitución posterior».
- **T3 — Voces en línea:** catálogo de **27 voces ES** con tamaños y `sha256` reales (25 assets + 2 del mirror), búsqueda por texto y filtros de país/género, **20 con muestra MP3 verificada y 7 sin** («sin vista previa»), descarga GitHub (tar.bz2 reanudable, checksum) o HuggingFace (`lfs.oid`), extracción con commons-compress **1.28.0** y reconciliación con el catálogo local.
- **T4 — Lectura:** `PantallaLector` con caché `filesDir/read/<bookId>/<cap>.json`, tipografía en DataStore y `playFrom` por párrafo desde el sidecar.
- **T5 — Red:** auditoría escrita (0 red en `:core`, `:tts`, conversión y reproducción), `MensajeDeRed`, chequeo de disco y cancelación con `.part` conservado.
- **T6 — Integración:** rutas `gutenberg` (antes `openlibrary`) y `leer/{bookId}?capitulo=`, entrada ⋮, botones «Leer» y «Guardar copia en…», secciones «Lectura» y «Descargas» en Ajustes.
- **T7 — Tests:** instrumentados escritos para las tres pantallas nuevas, MediaStore, SAF y lector; dobles JVM reutilizables.
- **Bugfixes del dueño:** fallos tipados «sin texto»/cero samples + refresco de cola (`PlaybackQueueRefresh`) y duplicado carrusel/rejilla + infraestructura de identidad/merge.

### Sustitución posterior: Open Library → Gutendex (2026-09-13/14)

- **Por qué:** Gutendex (`https://gutendex.com/books/`) devuelve JSON **sin API key** con la **URL directa** del EPUB/HTML/TXT en `formats`, así que desaparece la resolución de ediciones y los metadatos de Archive.org.
- **Contrato UI:** pantalla **«Gutenberg»** con campo de texto, chips de idioma (**español por defecto**, inglés, francés, todos), campo de **tema**, selector de **orden** (`popular|ascending|descending|random`) y **«Cargar más»** siguiendo el `next` del catálogo; cada tarjeta muestra autores, temas y descargas, con **«Descargar EPUB»** o **«Sin EPUB»** deshabilitado.
- **Descarga:** `BookDownloader` usa la URL directa, reanuda por `Range` a `.part`, verifica tamaño, **auto-importa** (`BookImporter`, SHA-256) y copia a `Download/Audilibros/` + «Guardar en…»; el aviso de préstamo de Open Library ya no aplica (Gutenberg es todo dominio público).
- **Verificado en vivo (2026-09-14):** `?languages=es` → `"count": 920` (el catálogo del plan original daba 277 en Open Library).
- **Retirado:** `OpenLibraryJson`, `ArchiveMetadataJson`, `OpenLibraryClient`, `PortadasOpenLibrary` y sus tests; se conservan `JsonLigero` (Gutendex lo usa), `DescargadorHttp`, `BookImporter`, `BibliotecaPublica`, `EspacioEnDisco`, `MensajeDeRed` y el ritmo de peticiones.

### Verificación

| Suite | Tests | Fallos | *Skipped* |
|---|---|---|---|
| `:tts` (S23) | 17 | 0 | 0 |
| `:data` (S23) | 60 | 0 | 0 |
| `:app` (S23) | 104 | 0 | 0 |
| `:core` (JVM) | 217 | 0 | 1 (corpus sin variable) |
| `:tts` (JVM) | 35 | 0 | 0 |
| `:data` (JVM) | 72 | 0 | 0 |
| `:app` (JVM) | 374 | 0 | 0 |

Cifras leídas de los XML (`build/test-results`) y de las olas de dispositivo (`build/outputs/androidTest-results/connected/debug`, 2026-09-13). En `:app` (S23) hubo un fallo inicial (`DetalleLibroPantallaTest`, capítulos fuera del viewport); se corrigió el propio test con `performScrollToNode`. La cifra `:app` 104/104 es la ola de **captura de cierres**; el fix FGS posterior se validó con la clase aislada (RED→GREEN: `ChapterWorkerForegroundServiceTest` 2/2) y manual en el S23. ⚠️ Los XML de JVM son anteriores a las fuentes de Gutendex; los tests nuevos de Gutendex/voces ampliadas aún no tienen corrida registrada y la corrida JVM del rediseño UI (fase 8 de `PLAN.md`, 2026-09-14) arrastra **2 fallos preexistentes de `descargas/`/`gutendex/`**.

### Desviaciones reales

1. `JsonLigero` es un parser genérico nuevo en `:core` (decisión 5), en vez de triplicar el tokenizador de cada formato.
2. OCR `_djvu.txt` como último recurso (histórico de Open Library): se descargaba y copiaba, pero **no** se importaba; con Gutendex solo se descarga EPUB, así que ese camino desapareció.
3. `PantallaBuscarOnline` en vez de `PantallaOpenLibrary`; `ExportarAudiobooks` no estaba en el plan y se añadió por la decisión de `Audiobooks/`.
4. `miro` y `glados` están en el catálogo remoto **sin muestra** («sin vista previa», nunca audio falso); `mls_9972`/`mls_10246` solo con fuente HuggingFace (el release no publica su tarball).
5. El texto de lectura se cachea como JSON (`<cap>.json`), no como `.txt`; «Guardar copia en…» vive en el detalle del libro, no en Ajustes (ahí no habría origen concreto que copiar).
6. `User-Agent` real del código: `Audilibros/0.1 (Android; https://github.com/artur282)` (el brief lo pedía `+` y sin `Android`; el código final quedó con la forma del plan, según los informes de T2 y T5).
7. Gutendex sustituyó a Open Library: la URL del EPUB es directa, desaparecen el préstamo/403 y la resolución de ediciones; HTML/TXT se parsean pero no se descargan (solo EPUB entra a la biblioteca).

### Pendiente ⚠️

- `07 - Legion.epub` completo (36 capítulos) desde la app, con reanudación.
- 30 min de escucha con la pantalla apagada y ±300 ms.
- Aceptación manual de los cuatro flujos nuevos (carpeta, Gutenberg, voces, lector), con el dueño.
- **Arreglar los 2 fallos JVM preexistentes de `descargas/`/`gutendex/`** que deja la corrida diaria (fase 8 de `PLAN.md`, 2026-09-14) ⚠️.
- **Re-ejecutar las suites de dispositivo y reconstruir el APK** tras Gutendex/27 voces/captura externa (hoy sin teléfono).
- Commit del árbol de trabajo (no autorizado; incluye las fases 3–7 completas).
- Preguntas abiertas: la 1 está aplicada en código; la 2 y la 3 quedaron **obsoletas** con la migración (ver arriba).
