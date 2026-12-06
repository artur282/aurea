# Mejoras v1.3 — estructura PDF, métricas y reproducción

Objetivo: sumar valor de ingeniería y de UX de audiolibro sobre la base 1.2.0:
mejor estructura de PDF, telemetría local de inferencia y controles de
reproducción. Rama `mejoras-v1-3`. Runner: Gradle.

## Specs

- **S1 (PDF, :core + :app)**: `PdfTextDocument`/`PdfPage` deben exponer la
  posición vertical de cada línea (texto, `y` y alto de página). `PdfBookBuilder`
  descarta líneas de la banda superior/inferior (8 % del alto) cuando se repiten
  entre páginas, números de página sueltos y títulos repetidos; une palabras
  cortadas por guion y párrafos partidos por salto de línea; abre párrafo nuevo
  cuando el hueco vertical supera 1,8× la altura de línea. Conserva el
  comportamiento actual cuando no hay posiciones (compatibilidad) y los tests
  existentes.
- **S2 (Diccionario, :core)**: ya existe `PronunciationDictionary` +
  `PronunciationDictionaryJson` y se aplica antes de sherpa-onnx vía
  `diccionarioVigente()`. Verificar cobertura y documentar; no reimplementar.
- **S3 (Métricas, :app + :core)**: cada capítulo convertido registra
  `wallMs`, `audioMs`, `rtf = wallMs / audioMs`, heap pico, nativo pico, voz,
  capítulo y timestamp. Se persiste en `filesDir/metrics/conversion.jsonl`
  (una línea JSON por capítulo), sin migración de Room. Pantalla
  **Diagnóstico** en el menú ⋮: lista por capítulo, agregados (RTF medio,
  mejor/peor, total de audio y de pared) y **Exportar Markdown** con SAF.
  `BenchmarkCalculator` puro con tests JUnit4.
- **S4 (Sueño por frase, :app)**: nueva opción **Fin de frase** en la hoja de
  sueño: pausa al terminar la frase activa del read-along, no a mitad de
  palabra. Sin sidecar se deshabilita o cae a fin de capítulo avisando.
- **S5 (Citas, :app + :core)**: **Exportar citas** en la hoja de marcadores:
  Markdown con libro, capítulo, tiempo, cita (frase del índice read-along) y
  nota; si no se resuelve la frase, incluye tiempo y nota. Guarda con SAF
  `text/markdown`.
- **S6 (Model Manager)**: la descarga de voces ya verifica SHA-256, reanuda y
  guarda en `filesDir/voices`. WorkManager queda como deuda documentada.
- **S7 (M4B)**: pendiente; requiere AAC + mux de capítulos sin ffmpeg.
  Documentar el bloqueo técnico.
- **S8 (Skip silence / velocidad)**: ya existen `setSkipSilenceEnabled` y
  `setPlaybackSpeed`; verificar y documentar.
- **S9 (Bluetooth)**: pendiente; mapeo de doble toque documentado.
- **S10**: tests JVM verdes, `:app:assembleDebug` OK, docs actualizados e issue
  ligada al commit.

## Tasks

- [x] T1 PDF con posiciones verticales y tests — S1 (delegado A)
- [x] T2 Métricas + Diagnóstico + Markdown — S3 (delegado B)
- [x] T3 Sueño por frase + exportar citas — S4-S5 (delegado C)
- [x] T4 Verificar diccionario, skip silence y velocidad — S2, S8 (inline)
- [x] T5 Integración, suite completa, build y commit — S10 (inline)

## Log

- **L1** (2026-12-05) Pedido del usuario: agregar gestión de modelos TTS con
  SHA-256 y WorkManager; diccionario de pronunciación editable/importable;
  benchmarking local (RTF, RAM, batería) con pantalla de diagnóstico; detección
  de estructura PDF por coordenadas Y; exportación .m4b con capítulos; sleep
  timer al final de la frase; skip silence y velocidad sin distorsión; botones
  Bluetooth; marcadores con cita y exportación Markdown.
- **L2** (2026-12-05) Implementado S1-S5. PDF: `PdfLine/PdfPage` con geometría,
  bandas del 8 %, folios, títulos y huecos verticales; adaptador pdfbox con
  `PositionedLineStripper`. Métricas: `BenchmarkCalculator` + JSONL en
  `filesDir/metrics`, `ChapterWorker` mide pared/picos y pantalla **Diagnóstico**
  con export Markdown. Reproducción: `FinDeFrase` con `endMs` del sidecar y
  `QuotesMarkdown` con SAF. Diccionario: importar/exportar JSON en el editor
  existente. Verificados skip silence, velocidad y descarga SHA-256.
- **L3** (2026-12-05) Suite JVM **720 tests** verde (`:core` 238 · `:tts` 37 ·
  `:data` 72 · `:app` 373; 1 skipped) y `:app:assembleDebug` OK. Deuda
  documentada en `docs/mejoras-v1-3.md`: WorkManager para modelos, M4B y mapeo
  Bluetooth. Issue #7.
