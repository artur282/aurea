# Plan de implementación — Fase 1 (núcleo puro EPUB/PDF → `List<Utterance>`)

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** `:core` convierte EPUB y PDF reales en `List<Utterance>` con cobertura ≥ 99 %, 0 frases vacías y tests verdes en el PC en < 60 s.

**Architecture:** `:core` es Kotlin/JVM puro (nada de `android.*`). EPUB se lee con ZIP + jsoup + parser NCX/nav propios. PDF queda detrás de un *seam*: contrato `PdfTextProvider` y armado de capítulos/párrafos en `:core` (testeable con fixtures), implementación `pdfbox-android` en `:app` (patrón verificado en candela, `docs/estudio-candela.md` §6.2). El segmentador y el normalizador son puros y se prueban contra el corpus real de 42 EPUB.

**Tech Stack:** Kotlin/JVM 2.4.20 · JUnit 4.13.2 · jsoup 1.23.2 (Maven Central) · pdfbox-android 2.0.27.0 (AAR, solo `:app`) · AndroidX Test (solo test instrumentado).

## Global Constraints

- `:core` no toca `android.*`. Si algo lo necesita, va en `:app`, `:data` o `:tts`.
- Nada de versiones a ojo: comprobar cada coordenada en Google Maven o Maven Central antes de añadirla y anotarla en `ARQUITECTURA.md` §2.
- `./gradlew :core:test` en verde, sin teléfono ni emulador, en < 60 s.
- 0 frases vacías; cobertura de texto ≥ 99 % por libro (42 EPUB); 0 cortes por abreviatura en la muestra de 1000 frases.
- Los 9 PDF se extraen completos con sus capítulos desde el *outline*.
- Sin OCR en v1: PDF sin capa de texto → `NeedsOcr` y aviso.
- No se commitea sin autorización explícita. Mensajes en castellano.
- Documentos (`PLAN.md`, `ARQUITECTURA.md`, `INVESTIGACION.md`) en el mismo commit que el código que los invalida.
- Jsoup decide el *spike* EPUB (Readium y pdfbox-android son AAR → prohibidos en `:core`; comparativa en `INVESTIGACION.md`).

## Estructura de ficheros

```
core/src/main/kotlin/com/artur282/aurea/core/
    model/Utterance.kt            (modificar: paragraphIndex, charStart, charEnd)
    model/ExtractedBook.kt        (nuevo: Book + Chapter)
    text/SentenceSegmenter.kt     (modificar: splitWithRanges + reglas)
    text/BookSegmenter.kt         (nuevo: capítulos → utterances con offsets)
    text/TextNormalizer.kt        (nuevo: números/fechas/símbolos/abreviaturas)
    text/PronunciationDictionary.kt (nuevo)
    epub/EpubArchive.kt           (nuevo: ZIP → entradas en memoria)
    epub/ContainerParser.kt       (nuevo: container.xml → ruta del OPF)
    epub/OpfParser.kt             (nuevo: OPF → metadatos/manifest/spine)
    epub/TocParser.kt             (nuevo: NCX + nav → entradas de TOC)
    epub/XhtmlTextExtractor.kt    (nuevo: XHTML → párrafos)
    epub/EpubReader.kt            (nuevo: orquestación → ExtractedBook)
    pdf/PdfTextProvider.kt        (nuevo: contrato del seam)
    pdf/PdfBookBuilder.kt         (nuevo: páginas+outline → ExtractedBook/NeedsOcr)

core/src/test/kotlin/com/artur282/aurea/core/
    ...espejo de los anteriores...
    epub/TestEpubBuilder.kt       (utilidad: EPUB sintético en memoria)
    epub/EpubCorpusTest.kt        (gated por env; informe de cobertura)

app/src/main/kotlin/com/artur282/aurea/pdf/PdfBoxTextProvider.kt  (nuevo)
app/src/androidTest/kotlin/com/artur282/aurea/pdf/PdfBoxTextProviderTest.kt (nuevo)
```

---

### Tarea 1: Dependencia jsoup + modelo de dominio

**Files:**
- Modify: `gradle/libs.versions.toml`
- Modify: `core/build.gradle.kts`
- Modify: `core/src/main/kotlin/com/artur282/aurea/core/model/Utterance.kt`
- Create: `core/src/main/kotlin/com/artur282/aurea/core/model/ExtractedBook.kt`
- Test: `core/src/test/kotlin/com/artur282/aurea/core/model/ExtractedBookTest.kt`

**Interfaces:**
- Produces: `ExtractedBook(title: String, author: String?, language: String?, chapters: List<ExtractedChapter>)`
- Produces: `ExtractedChapter(index: Int, title: String?, paragraphs: List<String>)` con `val text: String`
- Produces: `Utterance(text, chapterIndex, paragraphIndex, charStart, charEnd, startMs=0, endMs=0)`

- [x] **Step 1: TEST rojo** — `ExtractedBookTest`: `text` une párrafos con `"\n\n"`; offsets cuadran con `text`; capítulo sin párrafos → `text == ""`.
- [x] **Step 2: verificar que falla** (`./gradlew :core:test --tests '*ExtractedBookTest*'`).
- [x] **Step 3: implementar** los tres tipos (KDoc en castellano, estilo del módulo).
- [x] **Step 4: catálogo** — `jsoup = "1.23.2"` + `jsoup = { module = "org.jsoup:jsoup", version.ref = "jsoup" }`; `implementation(libs.jsoup)` en `core`. Comprobar que resuelve.
- [x] **Step 5: verde** (`./gradlew :core:test`).

### Tarea 2: Segmentador con rangos (`splitWithRanges`)

**Files:**
- Modify: `core/src/main/kotlin/com/artur282/aurea/core/text/SentenceSegmenter.kt`
- Modify: `core/src/test/kotlin/com/artur282/aurea/core/text/SentenceSegmenterTest.kt`

**Interfaces:**
- Produces: `SentenceRange(text: String, start: Int, end: Int)` y `SentenceSegmenter.splitWithRanges(text): List<SentenceRange>`; `split` pasa a delegar en `splitWithRanges().map { it.text }` (los 11 tests actuales deben seguir verdes).

- [x] **Step 1: TESTS rojos** — rangos:
  - `"Hola. Adiós."` → `(0,5)` y `(6,12)`.
  - Texto con espacios iniciales: `"  Uno.  Dos."` → `start` del primero = 2.
  - `""` y `"   "` → lista vacía.
  - Invariante: `text.substring(start, end) == range.text`.
- [x] **Step 2: verificar rojo**.
- [x] **Step 3: implementar** rangos en el bucle existente (registrar `start` al abrir frase y `end` al cerrarla, recortando espacios de los extremos).
- [x] **Step 4: reglas nuevas (test primero)**:
  - Comillas de cierre tipográficas `”` y `’` en `CLOSERS`.
  - `"¡Hola! ¿Qué tal?"` → 2 frases.
  - `"Dijo: «Ven.» Luego se fue."` → 2 frases.
  - `"El siglo XIX. Después XX."` → romanos no se rompen por inicial (ya cubierto: palabra de 3 letras no está en abreviaturas; verificar).
  - Mantener intacto el comportamiento de `etc.` documentado (tests actuales).
- [x] **Step 5: verde** y correr `:core:test` completo.

### Tarea 3: `BookSegmenter` (capítulos → `List<Utterance>`)

**Files:**
- Create: `core/src/main/kotlin/com/artur282/aurea/core/text/BookSegmenter.kt`
- Test: `core/src/test/kotlin/com/artur282/aurea/core/text/BookSegmenterTest.kt`

**Interfaces:**
- Consumes: `ExtractedBook`, `ExtractedChapter`, `SentenceSegmenter.splitWithRanges`, `Utterance`.
- Produces: `BookSegmenter.segment(book: ExtractedBook): List<Utterance>` y `segment(chapter: ExtractedChapter): List<Utterance>`.

- [x] **Step 1: TESTS rojos**:
  - Libro de 2 capítulos × 2 párrafos → `chapterIndex`, `paragraphIndex` correctos y en orden.
  - `charStart/charEnd` apuntan al `chapter.text` reconstruido (suma de párrafos + `"\n\n"`); `chapter.text.substring(charStart, charEnd) == utterance.text`.
  - Párrafo vacío o solo espacios no produce frases; 0 frases vacías en un capítulo con `"...", "   ", "!"` (el `!` solo tampoco produce frase si no hay letra/dígito — filtrar párrafos sin alfanuméricos).
- [x] **Step 2: verificar rojo**.
- [x] **Step 3: implementar** acumulando offset del párrafo dentro del capítulo (`+2` por el separador `"\n\n"`).
- [x] **Step 4: verde**.

### Tarea 4: EPUB — ZIP, contenedor y OPF

**Files:**
- Create: `core/.../epub/EpubArchive.kt`, `core/.../epub/ContainerParser.kt`, `core/.../epub/OpfParser.kt`
- Test: `core/src/test/.../epub/TestEpubBuilder.kt`, `ContainerParserTest.kt`, `OpfParserTest.kt`

**Interfaces:**
- Produces: `EpubArchive.open(bytes: ByteArray): Map<String, ByteArray>` (rutas normalizadas, sin `./`, con `/`; decodifica `%20`).
- Produces: `ContainerParser.rootfilePath(containerXml: ByteArray): String` (p.ej. `OEBPS/content.opf`).
- Produces: `OpfParser.parse(opfXml: ByteArray): OpfPackage`
  - `OpfPackage(title: String?, author: String?, language: String?, items: Map<String, ManifestItem>, spineHrefs: List<String>, tocManifestId: String?)`
  - `ManifestItem(id, href, mediaType, properties)`.

- [x] **Step 1: `TestEpubBuilder`** (test-only): construye ZIP en memoria (mimetype + container + OPF + capítulos XHTML + NCX) con `ZipOutputStream`.
- [x] **Step 2: TESTS rojos**:
  - `rootfilePath` del container mínimo y del container real de Legion (fragmento literal en el test).
  - OPF: título con `dc:title`, autor `dc:creator`, idioma `dc:language`, spine en orden, `toc` del atributo `spine toc="ncx"`.
  - XXE: OPF con `<!DOCTYPE` externo no revienta y no resuelve entidades externas.
  - OPF sin metadatos → campos `null`.
- [x] **Step 3: implementar** con `DocumentBuilderFactory` sin namespaces, desactivando entidades externas (`external-general-entities`, `external-parameter-entities`, `load-external-dtd`, `XIncludeAware`, `expandEntityReferences`).
- [x] **Step 4: verde**.

### Tarea 5: EPUB — XHTML → párrafos

**Files:**
- Create: `core/.../epub/XhtmlTextExtractor.kt`
- Test: `core/src/test/.../epub/XhtmlTextExtractorTest.kt`

**Interfaces:**
- Produces: `XhtmlTextExtractor.paragraphs(xhtml: String): List<String>`.

Algoritmo: jsoup `htmlParser`; recorrer `body`; bloques `p, div, li, blockquote, h1..h6, section, article, aside, header, footer, figcaption, td, dd, dt, pre`; vaciar el acumulador al entrar/salir de un bloque; `br` → espacio; ignorar `script`, `style`, `head`, `title`; normalizar espacios, descartar vacíos y párrafos sin alfanuméricos (separadores `***`, `—` sueltos).

- [x] **Step 1: TESTS rojos**:
  - `<p>A</p><p>B</p>` → `[A, B]`.
  - `<div>texto<div>interno</div> resto</div>` → `[texto, interno, resto]`.
  - `<p>Con <em>énfasis</em> y <strong>negrita</strong>.</p>` → `["Con énfasis y negrita."]`.
  - `<p>Línea<br/>siguiente</p>` → `["Línea siguiente"]`.
  - `<script>var x=1;</script>` y `<!-- comentario -->` no aparecen.
  - `<p>***</p>` se descarta; `<p>¿?</p>` se descarta.
  - `&nbsp;`, `&amp;`, `&laquo;` se decodifican.
  - Párrafo vacío `<p> </p>` no produce entrada.
- [x] **Step 2: rojo**; **Step 3: implementar**; **Step 4: verde**.

### Tarea 6: EPUB — TOC y ensamblado de capítulos (`EpubReader`)

**Files:**
- Create: `core/.../epub/TocParser.kt`, `core/.../epub/EpubReader.kt`
- Test: `core/src/test/.../epub/TocParserTest.kt`, `EpubReaderTest.kt`

**Interfaces:**
- Produces: `TocEntry(title: String, href: String, level: Int)`; `TocParser.parseNcx(bytes): List<TocEntry>`; `TocParser.parseNav(html): List<TocEntry>`.
- Produces: `EpubReader.read(bytes: ByteArray): ExtractedBook`.

Reglas de ensamblado:
1. Spine → lista de documentos (href resuelto relativo a la carpeta del OPF; fragmento `#...` fuera).
2. TOC → primer doc de cada entrada; una entrada abre capítulo si su doc es distinto del anterior. Entradas cuyo doc no está en el spine se ignoran.
3. Docs del spine sin entrada de TOC → capítulo propio; título = `<title>` no vacío, si no primer `h1..h6`, si no `null`.
4. Capítulos sin párrafos se descartan y se reindexan.
5. Sin TOC usable → un capítulo por documento del spine.
6. EPUB con `spine` que apunta a docs inexistentes → se saltan sin romper.

- [x] **Step 1: TESTS rojos** con `TestEpubBuilder`:
  - EPUB2 con NCX de 2 capítulos: metadatos + títulos del NCX + orden del spine.
  - EPUB3 con `properties="nav"`: capítulos desde el `nav`.
  - Sin TOC: capítulo por documento con título del `<h1>`.
  - Capítulo sin texto (solo imagen) se descarta.
  - TOC con entrada duplicada al mismo documento no crea capítulo vacío.
- [x] **Step 2: rojo**; **Step 3: implementar**; **Step 4: verde**.

### Tarea 7: Corpus EPUB (aceptación de cobertura)

**Files:**
- Create: `core/src/test/.../epub/EpubCorpusTest.kt`

- [x] **Step 1: TEST** gated por `AUREA_EPUB_CORPUS` (si no existe → `Assume` con mensaje). Recorre `*.epub` (42 libros):
  - por libro: `EpubReader.read` + `BookSegmenter.segment`; calcula `cobertura = charsExtraidos / charsFuente` (fuente = suma de `body().text()` normalizado de cada doc del spine, parseado con jsoup en el test);
  - asserts: cobertura ≥ 0.99 por libro; 0 utterances vacíos; 0 párrafos en blanco; > 0 capítulos; > 0 utterances;
  - escribe `core/build/reports/corpus/epub-report.txt` (una línea por libro) y `epub-sample-1000.txt` (primeras 1000 frases para revisión humana);
  - comparativa `BreakIterator` (`java.text.BreakIterator.getSentenceInstance(Locale("es"))`) vs segmentador propio: nº de frases y cuántas terminan en abreviatura sospechosa (lista estricta: `Sr|Sra|Srta|Dr|Dra|Prof|Gral|cap|pág|EE\. UU`) → volcado al informe, sin assert.
- [x] **Step 2: ejecutar** `AUREA_EPUB_CORPUS="C:/Users/Luis/Documents/ebooks" ./gradlew :core:test --tests '*EpubCorpusTest*'` y corregir lo que aparezca (este paso puede generar tareas correctivas: p.ej. docs sin `body`, rutas con `%20`, EPUB3 sin NCX).
- [x] **Step 3: anotar** los números reales en `INVESTIGACION.md` (sección nueva «Fase 1 — corpus EPUB»).

### Tarea 8: `TextNormalizer` + diccionario de pronunciación

**Files:**
- Create: `core/.../text/TextNormalizer.kt`, `core/.../text/PronunciationDictionary.kt`
- Test: `core/src/test/.../text/TextNormalizerTest.kt`, `PronunciationDictionaryTest.kt`

**Interfaces:**
- Produces: `TextNormalizer.normalize(text: String, dictionary: PronunciationDictionary = PronunciationDictionary.EMPTY): String`.
- Produces: `PronunciationDictionary(replacements: List<Pair<Regex, String>>)` con `apply(text)` y `EMPTY`; aplica en orden tras el resto de reglas.

Reglas (cada una con test primero):
1. Espacios: `\s+` → `" "`, `trim`, `\u00A0` → `" "`, soft hyphen `\u00AD` → `""`.
2. Guiones de final de línea: `([a-záéíóúüñ])-\s*\n\s*([a-záéíóúüñ])` → sin guion.
3. Números: cardenales en castellano (`0` cero … `1.000.000` un millón) con apócope correcto (`veintiún`, `un millón`); decimales `3,5` → `tres coma cinco`; millares `1.000` → `mil`.
4. Fechas `dd/mm/aaaa` y `dd-mm-aaaa` → `once de septiembre de dos mil veintiséis` (meses en minúscula).
5. Porcentaje `25 %`/`25%` → `veinticinco por ciento`; `€` → `euros`; `$` → `dólares`; `&` → `y`.
6. Abreviaturas (mapa): `Sr.→señor`, `Sra.→señora`, `Srta.→señorita`, `Dr.→doctor`, `Dra.→doctora`, `Prof.→profesor`, `EE. UU.→Estados Unidos`, `etc.→etcétera`, `p. ej.→por ejemplo`, `pág.→página`, `núm.→número`, `cap.→capítulo`, `art.→artículo`, `aprox.→aproximadamente`, `Ud./Vd.→usted`.
7. Diccionario: `Fulgrim → Fúlgrim` solo si está en el diccionario.

- [x] Steps por regla: test rojo → implementar → verde. Cerrar con `:core:test` completo.

### Tarea 9: PDF — contrato + armado puro (`PdfBookBuilder`)

**Files:**
- Create: `core/.../pdf/PdfTextProvider.kt`, `core/.../pdf/PdfBookBuilder.kt`
- Test: `core/src/test/.../pdf/PdfBookBuilderTest.kt`

**Interfaces:**
- Produces: `PdfTextProvider.extract(bytes: ByteArray): PdfTextDocument`.
- Produces: `PdfTextDocument(pages: List<PdfPage>, outline: List<PdfOutlineEntry>)`, `PdfPage(index: Int, content: List<PdfLine>, height: Float?)` (con constructor desde `List<String>`), `PdfLine(text, y, height)`, `PdfOutlineEntry(title, pageIndex, level)`.
- Produces: `PdfExtractionResult.Extracted(book)` / `PdfExtractionResult.NeedsOcr`; `PdfBookBuilder.build(document): PdfExtractionResult`.

Heurísticas (cada una con test):
1. Cabeceras/pies repetidos: primera/última línea de cada página normalizada con dígitos enmascarados (`\d+`→`#`); se elimina si aparece en ≥ max(3, 30 %) de las páginas.
2. Guiones: línea que acaba en `-` y siguiente empieza en minúscula → se une sin guion.
3. Párrafos: se unen líneas con espacio; se corta párrafo cuando la línea es «corta» (< 75 % de la mediana global de longitud) — nunca se corta una frase por salto de línea o de página.
4. Capítulos desde el outline: entradas ordenadas por página; entrada nueva abre capítulo en su página (entradas repetidas en la misma página se ignoran); páginas previas → capítulo inicial `title = null`; sin outline → un único capítulo.
5. `NeedsOcr` si no hay ningún carácter alfanumérico en todas las páginas.
6. Documento con texto en unas páginas y otras vacías → `Extracted` (las vacías no rompen), con las páginas vacías fuera.
7. **(v1.3) Geometría vertical**: si el proveedor informa `y`/alto, se descarta la banda superior/inferior (8 %), los folios sueltos y los títulos repetidos, y se abre párrafo cuando el hueco supera 1,8× el alto de línea; sin geometría valen las heurísticas 1–6.

- [x] Steps: tests rojos por heurística → implementar → verde.

### Tarea 10: PDF — adaptador `pdfbox-android` en `:app` + verificación en emulador

**Files:**
- Modify: `gradle/libs.versions.toml`, `app/build.gradle.kts` (dependencia + androidTest)
- Create: `app/src/main/kotlin/com/artur282/aurea/pdf/PdfBoxTextProvider.kt`
- Create: `app/src/androidTest/kotlin/com/artur282/aurea/pdf/PdfBoxTextProviderTest.kt`

- [x] **Step 1:** añadir `pdfbox-android 2.0.27.0` a `:app` (Maven Central) y versiones de test AndroidX verificadas en Google Maven (`androidx.test:runner`, `androidx.test.ext:junit`).
- [x] **Step 2:** implementar `PdfBoxTextProvider(context)`:
  - `PDFBoxResourceLoader.init(context.applicationContext)` en el constructor (obligatorio: los glifos viven en `assets/` del AAR);
  - `PDDocument.load(bytes)`; `PDFTextStripper` con `setSortByPosition(true)` página a página → líneas;
  - outline recursivo (`PDDocumentOutline` → `findDestinationPage`) → `PdfOutlineEntry(title, pageIndex, level)`; entradas sin página destino se saltan.
- [x] **Step 3:** test instrumentado: lee `context.getExternalFilesDir("pdf-corpus")` (si no existe → `Assume`), recorre `**/*.pdf`, extrae con `PdfBoxTextProvider` + `PdfBookBuilder`, y asserta por fichero: `Extracted`, páginas > 0, capítulos > 0, caracteres > 0. Escribe informe en `filesDir/pdf-corpus-report.txt`.
- [x] **Step 4:** ejecutar en el emulador:
  ```bash
  export PATH="$PATH:$USERPROFILE/AppData/AndroidCLI"
  adb devices                                  # arrancar medium_phone si hace falta
  adb push "C:/Users/Luis/Documents/libros/." /sdcard/Android/data/com.artur282.aurea/files/pdf-corpus/
  ./gradlew :app:connectedDebugAndroidTest
  adb shell run-as com.artur282.aurea cat files/pdf-corpus-report.txt
  ```
  Los 9 PDF deben aparecer con páginas > 0 y capítulos > 0; iterar heurísticas si no.

### Tarea 11: Aceptación y documentación

- [x] **Step 1:** `time AUREA_EPUB_CORPUS="C:/Users/Luis/Documents/ebooks" ./gradlew :core:test` → verde y < 60 s (sin corpus, `./gradlew :core:test` también verde con los tests de corpus *skipped*).
- [x] **Step 2:** actualizar `ARQUITECTURA.md` §2 (jsoup 1.23.2; pdfbox-android solo `:app`; Readium fuera de `:core`) y §3 (seam PDF).
- [x] **Step 3:** `INVESTIGACION.md`: tabla del *spike* EPUB (Readium vs jsoup: calidad / líneas de código), decisión y números del corpus (cobertura por libro, tamaño de muestra, comparativa BreakIterator).
- [x] **Step 4:** `PLAN.md`: fase 1 → estado real con lo verificado; lo que quede a medias, escrito.
- [ ] **Pendiente (paso humano):** pedir autorización a Luis antes de commitear (regla del proyecto).

## Autorrrevisión del plan

- **Cobertura:** los 4 trabajos de la fase 1 (EPUB, PDF, segmentador, normalizador) tienen tarea; el criterio de aceptación tiene su tarea de verificación (T7 EPUB, T10 PDF, T11 velocidad).
- **Placeholders:** no hay TBD; las tareas con algoritmo no trivial llevan reglas escritas y tests enumerados.
- **Consistencia de tipos:** `ExtractedBook/ExtractedChapter/Utterance` se definen en T1 y solo se consumen después; `SentenceRange` en T2; `OpfPackage` en T4; `TocEntry` en T6; `PdfTextDocument/PdfOutlineEntry/PdfExtractionResult` en T9 y los consume T10.

---

## Cierre de la fase (2026-09-11)

**Aceptación (verificada):** `AUREA_EPUB_CORPUS="C:/Users/Luis/Documents/ebooks" ./gradlew :core:test --rerun-tasks` → **BUILD SUCCESSFUL en 38 s** (real 40,2 s, < 60 s), **129 tests, 0 fallos, 0 *skipped***. Sin la variable: **128 pasan + 1 *skipped*** (el test de corpus se salta con `Assume`).

- **EPUB:** 42/42 libros; cobertura global **0.999940** (mínima **0.999742**, `19 - La Batalla de Calth.epub`); **416130** utterances; caracteres **32343966 / 32345912**; `BreakIterator`(es) **398581** frases vs segmentador propio **404772**, con **0** finales en abreviatura sospechosa en ambos.
- **PDF:** 9/9 en emulador `medium_phone` (API 36, corrida en frío con `skipped=0`): **2006** páginas, **334** capítulos, **4510292** caracteres. Provisión: `adb push "C:/Users/Luis/Documents/libros/." /data/local/tmp/pdf-corpus/` y `./gradlew :app:connectedDebugAndroidTest`.
- **Tamaño:** pipeline EPUB **536 LOC** de producción (`core/.../epub/`) + **1387 LOC** de tests.

**Desviación de T6 (precisión del plan, no bug):** los `href` del TOC se resuelven relativos al **documento del TOC** (NCX o nav), no a la carpeta del OPF. La regla del plan («href resuelto relativo a la carpeta del OPF») era exacta para el *spine*; para el TOC, la base es la carpeta de la NCX/nav. El corpus de 42 EPUB pasa con esa regla.

**Pendiente (criterio humano de la fase):** la revisión manual de **1000 frases**. El proxy automático da 0 finales sospechosos; el material para Luis es `core/build/reports/corpus/epub-sample-per-book.txt` (**24 frases por libro**) y `epub-sample-1000.txt`.
