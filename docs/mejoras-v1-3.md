# Mejoras v1.3 — PDF, métricas y reproducción

Ola de mejoras de ingeniería y UX de audiolibro sobre la base 1.2.0. Todo el
código vive en la rama `mejoras-v1-3` (issue #7) y la suite JVM queda en **720
tests**.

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
 "rtf":0.1268,"heapPeakBytes":…,"nativePeakBytes":…,"voice":"kokoro-int8-multi-lang-v1_0:28"}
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

## Deuda documentada

- **WorkManager para modelos**: la descarga ya verifica SHA-256 y persiste en
  `filesDir`; falta envolverla en un `CoroutineWorker` con trabajo único y
  restricciones de red para sobrevivir a la muerte del proceso.
- **M4B**: requiere decodificar Ogg/Opus, codificar AAC con `MediaCodec` y
  multiplexar un track de capítulos en MP4 sin ffmpeg. Es un proyecto aparte;
  no se entrega a medias.
- **Bluetooth**: el doble toque de un auricular llega como
  `KEYCODE_MEDIA_NEXT/PREVIOUS`; mapearlo a ±15 s o «saltar frase» necesita
  validación con hardware (KZ ZVX) y una preferencia de usuario.

## Cómo verlo

1. Convertí un capítulo.
2. Menú ⋮ → **Diagnóstico**.
3. Revisá RTF y memoria; **Exportar Markdown** guarda el informe.
4. En el reproductor, pestaña **Read-along** → **Sueño** → **Fin de frase**.
5. En **Marcadores**, **Exportar citas** genera el `.md`.
