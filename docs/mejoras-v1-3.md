# Mejoras v1.3 — PDF, métricas y reproducción

Ola de mejoras de ingeniería y UX de audiolibro sobre la base 1.2.0. Todo el
código quedó en `main` como **v1.3.0** (issues #7 y #8) y la suite JVM queda
en **779 tests**.

## Entregado

### 1. Estructura de PDF por coordenadas (S1)

- `PdfLine(text, y, height)` y `PdfPage.content/height` en `:core`; el
  constructor desde `List<String>` se conserva para proveedores sin geometría.
- `PdfBookBuilder` descarta la banda superior/inferior (8 % del alto), folios
  sueltos y cabeceras repetidas; une palabras cortadas por guion y abre párrafo
  cuando el hueco vertical supera 1,8× el alto de línea. Nunca corta por salto
  de página.
- `PdfBoxTextProvider` captura `yDirAdj` y alto por línea con pdfbox-android.
- Tests: `PdfBookBuilderLayoutTest` (9 casos) + los existentes.

### 2. Métricas locales de inferencia (S3)

Cada capítulo convertido agrega una línea a
`filesDir/metrics/conversion.jsonl`:

```json
{"bookId":"…","chapterIndex":0,"timestampMs":176…,"wallMs":5200,"audioMs":41000,
 "rtf":0.185,"heapPeakBytes":…,"nativePeakBytes":…,"voice":"vits-piper-es_ES-davefx-medium-int8"}
```

- **RTF** = tiempo de pared / duración del audio (menor es mejor).
- Pico de memoria: máximo observado al arrancar y tras cada frase (sin hilo
  extra).
- Pantalla **Diagnóstico** en el menú ⋮: agregados (RTF medio/mín/máx, total de
  audio y de pared, conteo) y lista por capítulo.
- **Exportar Markdown** con SAF para adjuntar números reales al README o a un
  portafolio.
- Sin Room ni migraciones; el lector tolera líneas corruptas y el append
  separa una línea truncada.

### 3. Sueño al final de la frase (S4)

- Nueva opción **Fin de frase** en la hoja de sueño: pausa en el `endMs` real
  de la frase activa del read-along, no a mitad de palabra.
- Sin sidecar o sin frase activa queda deshabilitada con aviso; si se invoca
  sin final conocido cae a fin de capítulo.
- La posición de Media3 se publica cada 250 ms: la pausa puede caer hasta ese
  margen después del final exacto.

### 4. Citas de marcadores en Markdown (S5)

- **Exportar citas** en la hoja de marcadores: libro, capítulos agrupados,
  tiempo `mm:ss`, cita resuelta del índice read-along y nota.
- Si la cita no se puede resolver (otro capítulo sin sidecar), conserva tiempo
  y nota; nunca inventa texto.
- Constructor puro `QuotesMarkdown` en `:core` con tests.

### 5. Diccionario con importación/exportación JSON (S2)

El editor de reglas ya existía; ahora **Importar JSON** y **Exportar JSON** con
SAF sobre el mismo formato que guarda DataStore
(`[{"pattern":"…","replacement":"…"}]`). Las reglas se aplican al reconvertir
un capítulo.

## Verificado (ya existía)

- **Diccionario de pronunciación**: `PronunciationDictionary` se aplica antes
  de sherpa-onnx vía `diccionarioVigente()`.
- **Saltar silencios**: `ExoPlayer.setSkipSilenceEnabled` desde Ajustes.
- **Velocidad 0,5×–3×** sin distorsión de tono: `setPlaybackSpeed` de Media3.
- **Descarga de voces**: SHA-256, reanudación y `filesDir/voices`; la voz por
  defecto se descarga sola al primer arranque desde v1.2.0.

## Deuda cerrada en 1.3.0

### WorkManager de la voz (S1)

- La provisión automática corre en `VozWorker` (CoroutineWorker) con trabajo
  único `descarga-voz-automatica`, `ExistingWorkPolicy.KEEP` y
  `NetworkType.CONNECTED`. Publica progreso throttleado por fase/porcentaje y
  `ProvisionamientoDeVoz` reconstruye `Comprobando/Descargando/Instalada/Error`
  desde `getWorkInfosForUniqueWorkFlow`, así que sobrevive a la muerte del
  proceso y no duplica la descarga.
- La descarga sigue siendo `DescargadorDeVocesHttp`: SHA-256, reanudación del
  `.part` e instalación atómica en `filesDir/voices`. El flujo manual del
  catálogo sigue directo y comparte el mutex del descargador.
- **Validado en instalación limpia del AVD**: `VozWorker` arrancó a las
  21:35:50 y terminó `SUCCESS` a las 21:38:11; quedó
  `filesDir/voices/kokoro-int8-multi-lang-v1_0` con 184 MB.

### Exportación M4B (S3)

- `M4bExporter` decodifica Ogg/Opus a PCM con `MediaExtractor`/`MediaCodec`,
  recodifica a AAC-LC 40 kbps 48 kHz con `AudioEncoder` y concatena las
  muestras en un único `MediaMuxer` MP4.
- `Mp4BoxEditor` inserta `chpl` (capítulos Nero, inicios en 100 ns) y
  `udta/meta/ilst` con `©nam`, `©ART` y `covr` (JPEG/PNG) sin librerías
  externas ni ffmpeg. `M4bPaths` sanea el nombre del archivo.
- **Validado con `La Odisea.m4b`** (101 KiB): AAC LC, 48 kHz, mono, 40 kbps,
  3 capítulos con tiempos y títulos, título y autor; `ffprobe` y `mediainfo`
  lo leen correctamente.
- **Portada**: se embebe si el libro tiene `coverPath`. Los EPUB de prueba no
  tenían portada, así que el archivo validado salió sin `covr`; los tests de
  caja cubren `covr` y el resultado informa `coverRequested/coverEmbedded`.
- **Límite honesto**: los capítulos usan `chpl` (VLC, mpv, ffmpeg,
  foobar2000). No se escribe la pista de texto QuickTime de Apple; un
  reproductor que ignore `chpl` mostrará el audio sin capítulos.

### Doble toque Bluetooth (S2)

- Preferencia `dobleToqueBluetooth` (activa por defecto) en Ajustes.
  `DoubleTapDetector` (ventana 350 ms) distingue un toque de dos: un toque
  conserva el salto de capítulo; dos retroceden 15 s o avanzan 30 s con
  `MediaSession.Callback.onMediaButtonEvent`.
- Tests JVM del detector, el límite de 350 ms y el clamp a 0.
- **Pendiente**: validación física con los auriculares KZ ZVX; el entorno no
  tiene hardware Bluetooth.

## Cómo verlo

1. Convertí un capítulo.
2. Menú ⋮ → **Diagnóstico**.
3. Revisá RTF y memoria; **Exportar Markdown** guarda el informe.
4. En el reproductor, pestaña **Read-along** → **Sueño** → **Fin de frase**.
5. En **Marcadores**, **Exportar citas** genera el `.md`.
