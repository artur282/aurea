# Plan — velocidad de conversión

> **Objetivo:** bajar el tiempo de pared de conversión por capítulo sin degradar
> la calidad de voz por debajo de lo que Luis acepte al oído.
> **Alcance:** se permite cambiar la arquitectura del pipeline y el motor de voz.
> **No alcance:** calidad de audio codificado, read-along, UI, export M4B.
> **Estado:** L0, L1, L2 y L4 implementados (2026-12-06); pendiente medir en el S23 y decidir la voz (Fase 2).

**Prioridad de producto (Luis, 2026-12-06): el catálogo de voces pesa más que la
naturalidad.** La lectura es sencilla; no hace falta calidad alta. Toda decisión
de voz de este plan se resuelve a favor de **amplitud de catálogo y velocidad**,
no de naturalidad.

## 1. Línea base medida

| Fuente | Voz | RTF | Nota |
|---|---|---|---|
| Diagnóstico 2026-12-06 03:16 (dispositivo sin identificar) | `vits-piper-es_ES-davefx-medium-int8` | **0,181–0,192** (media 0,185) | 163 s de audio en 30,1 s |
| S23, 2026-09-12 (`ARQUITECTURA.md` §6.5) | `vits-piper-es_ES-davefx-medium` | **0,111–0,118** | ≈9× tiempo real |
| Emulador API 36 (`ARQUITECTURA.md` §6.5) | misma | 0,145–0,179 | calentamiento 21 s aparte |

**Advertencia 1:** 0,185 contra 0,111 del S23 es un 66 % más lento con la misma
voz. Antes de optimizar hay que **reproducir la línea base en el S23**, porque el
dispositivo del diagnóstico no está identificado y puede ser otro teléfono o el
mismo con la batería caliente.

**Advertencia 2:** esa voz es ahora el **default de la provisión automática**
(`VocesRemotas.TODAS.first()`), tras retirar Kokoro 82M el 2026-12-06.

### Qué mide la métrica actual (y qué no)

`ChapterWorker.convertChapter` arranca `startedNs` **después** de
`engineFactory(config).use { … }`. Por lo tanto `wallMs`/RTF **excluye**:

- la construcción del `TtsEngine` nativo (una por capítulo, §3 L1);
- la lectura del modelo desde disco;
- todo lo previo al primer `synthesize`.

Incluye, en cambio, síntesis + codificación + sidecar, sin desglose.

## 2. Dónde se va el tiempo

| Etapa | Dónde | Peso estimado | Evidencia |
|---|---|---|---|
| Inferencia VITS | `tts.generate()` → ONNX Runtime (C++) | ≥90 % | 1 llamada por frase, bloqueante, 2 hilos |
| Construcción del motor | `OfflineTts(config)` | **desconocido, fuera de la métrica** | ~21 s en emulador; en S23 sin medir |
| Codificación Opus/AAC | `MediaCodec` (hardware) | 2–4 % | 48 kHz mono, 24 kbps |
| Kotlin (segmentación, PCM, sidecar) | `:core`/`:tts` | <1 % | calculado |

## 3. Palancas, ordenadas por ganancia/costo

### L0 — Instrumentar el reparto (antes de tocar nada)

Sumar en `ChapterConverter.convert` la duración de cada `engine.synthesize()`
y de cada `encoder.encode()`, y medir `engineFactory` en `ChapterWorker`.
Añadir `synthMs`, `encodeMs`, `engineMs` a `ConversionMetric` (campos nuevos,
lector tolerante a líneas viejas).

Sin esto, L1–L6 son apuestas. **Es la primera tarea y bloquea la decisión de voz.**

### L1 — Reutilizar el motor entre capítulos (arquitectura, riesgo bajo)

Hoy la cola encola **un capítulo por Worker** y cada Worker crea y libera su
propio `TtsEngine`. Un libro de 36 capítulos paga 36 construcciones de motor, y
la métrica no las ve.

- Cachear el motor por `voiceId` en el proceso, con un solo dueño (actor o
  mutex) que lo presta a los Workers de la cola.
- Liberar tras N minutos sin cola pendiente, para no dejar 406 MB residentes
  cuando el usuario no está convirtiendo.
- Cerrar de verdad en `stop`/muerte del proceso ya está resuelto por
  `NativeEngineGate`.

**Ganancia:** elimina N × `engineMs`. Si son 3 s por capítulo, ~2 min por libro;
si son 21 s, ~12 min. **Riesgo:** memoria nativa residente (ver §6).

### L2 — Pool de motores y síntesis en paralelo (la palanca grande)

**Hecho:** VITS no escala con hilos intra-op. Bench externo
([voice-edge-benches](https://github.com/omrylcn/voice-edge-benches)): Piper con
1 núcleo da RTF 0,184 y con 4 núcleos **0,221 — peor**. Tu `numThreads = 2` ya
está en el óptimo de un motor.

**Consecuencia:** la CPU queda ociosa. Un RTF de 0,185 con 2 hilos es como mucho
0,37 CPU-s por segundo de audio: ~37 % de **un** núcleo. Hay 6–7 núcleos libres.

Diseño:

- Pool de N motores independientes (`OfflineTts` por sesión), cada uno con
  `numThreads = 1`.
- **Todas las sesiones del pool usan la misma voz**: un libro se convierte con un
  solo modelo. Mezclar voces multiplicaría los pesos en memoria sin ganar nada.
- N frases en vuelo, resultados ensamblados **en orden de índice**: el sidecar se
  calcula acumulando muestras en orden, no en orden de finalización.
- N adaptativo: `ActivityManager.isLowRamDevice` y `memoryClass` deciden 2, 3 o 4.
  Techo duro 4.

**Ganancia esperada:** 2–3× sobre L1, no 4× (el reparto no es perfecto y hay
contención de memoria). Techo teórico RTF 0,09; objetivo realista **0,06–0,08**.

**Riesgo:** el más alto del plan. Toca concurrencia (ítem de riesgo 4 de la
política de tamaño) y el orden persistido del sidecar.

### L3 — Voz por defecto rápida, catálogo intacto

Con la naturalidad fuera de la ecuación, la voz rápida deja de ser una
excepción y pasa a ser **default**. Catálogo verificado hoy
(`VocesRemotas.kt`, 2026-12-06):

| Voz | Calidad | Hz | Tarball | Rol propuesto |
|---|---|---|---|---|
| `es_ES-carlfm-x_low` | x_low | 16 kHz | **13,4 MB** | **candidata a default**: menor cómputo y menor disco |
| `es_ES-davefx-medium` | medium | 22,05 kHz | 21,2 MB | baseline actual |
| `es_ES-glados-medium` | medium | 22,05 kHz | 21,2 MB | alternativa |
| `es_ES-miro-high` | high | 22,05 kHz | 21,3 MB | techo de calidad |
| `es_ES-sharvard-medium` | medium | 22,05 kHz | 23,5 MB | **2 hablantes upstream** |
| `es_MX-claude-high` · `es_MX-ald-medium` | high/medium | 22,05 kHz | 21,2 MB | acento MX |

Dos consecuencias:

1. **Medir el RTF de cada voz del catálogo**, no solo de la elegida. El catálogo
   es el producto: una voz lenta condena a todo libro que la use. La tabla de
   aceptación es por voz.
2. **`x_low` es la palanca más barata de todo el plan.** Menos parámetros y
   16 kHz significan menos cómputo; si el costo escala con el tamaño del modelo,
   la ganancia es grande (verificar midiendo: no se asume).

**Voz adicional gratis:** `es_ES-sharvard-medium` tiene **2 hablantes** upstream
(`INVESTIGACION.md` §4) pero `TtsConfig.validate()` fuerza `speakerId == 0` en
VITS y la ficha del catálogo lo declara monohablante — hay una contradicción
interna. Exponer el `sid` en VITS daría **una voz más sin descargar nada y sin
costo de RTF**. Primero hay que verificar en la metadata del `.onnx` que el
segundo hablante existe; si no existe, corregir la ficha.

**Catálogo:** 7 paquetes Piper en ~143 MB (5 es-ES, 2 es-MX), uno por voz. Kokoro
82M se retiró el 2026-12-06: 132 MB para 3 voces no compensaba, y un paquete
Kokoro en disco se rechaza como obsoleto.

**Ganancia esperada:** hasta 2–3× con `x_low` frente a `medium` (a medir).
**Costo:** naturalidad, que aquí no está en juego.

### L4 — Solapar codificación con síntesis

Hoy `ChapterConverter` sintetiza y codifica **en el mismo bucle y en serie**.
Separar productor (síntesis) y consumidor (encoder) con una cola acotada quita la
serialización. De paso es el ensamblador natural de L2.

**Ganancia:** 3–8 %. **Riesgo:** bajo.

### L5 — No re-sintetizar lo ya sintetizado

Cache en disco de segmentos PCM por `(voiceId, hash(texto))`, acotado y con
purga. No acelera la primera conversión; sí convierte en instantánea una
reconversión tras un fallo, un cambio de sidecar o un cambio de voz parcial.

Hoy un fallo a mitad de capítulo **reconvierte el capítulo entero**
(`ChapterConverter` limpia el `.part`); con L5 se reanuda a nivel de frase.

**Riesgo:** duplica escrituras de disco si se guarda todo. Guardar solo el
capítulo en curso, y borrar al publicar.

### L6 — Menos invocaciones por frase corta

Las frases muy cortas pagan un costo fijo por llamada. Con los datos de L0,
medir RTF por longitud y, si el costo fijo es visible, **agrupar frases cortas
consecutivas** hasta ~200 caracteres por `synthesize()`, respetando los cortes de
párrafo del sidecar (el timeline se recalcula igual).

**Ganancia:** desconocida hasta L0. Barata de probar.

## 4. Fases

### Fase 0 — Medir (bloqueante)
- [x] L0: `synthMs`/`encodeMs`/`engineMs` en `ConversionMetric` y en el Markdown del Diagnóstico (2026-12-06).
- [ ] Reproducir línea base en el S23 con la voz actual, 3 capítulos, dispositivo frío.
- [ ] Anotar el reparto real en `INVESTIGACION.md`.

### Fase 1 — Gratis
- [x] L1: `TtsEnginePool` reutiliza motores entre capítulos y los libera cuando la cola queda vacía (`ConversionQueue.onIdle`).
- [x] L4: la ventana siguiente se sintetiza mientras se codifica la actual.
- [ ] Medir antes/después con el mismo capítulo en el S23.

### Fase 2 — Voz y catálogo
- [ ] L3: RTF de **las 10 voces** del catálogo en el S23, misma frase, mismo capítulo.
- [ ] Verificar la metadata de `es_ES-sharvard-medium`: ¿2 hablantes o 1?
- [ ] Luis escucha `carlfm-x_low` y decide si pasa a default.
- [ ] Actualizar `AGENTS.md` y `ARQUITECTURA.md` §6 con la voz elegida.

### Fase 3 — Arquitectura
- [x] L2: pool de motores (`TtsEnginePool`) con `parallelism = 2` (1 en `isLowRamDevice`) y ensamblado del sidecar en orden de índice.
- [ ] Test de orden en dispositivo: sidecar de 200 frases idéntico a la ruta serie.
- [ ] Test de memoria en dispositivo: pico nativo por N.
- [ ] Prueba térmica: 20 min seguidos, no 30 s.

### Fase 4 — Opcional
- [ ] L5 cache de frases.
- [ ] L6 agrupado de frases cortas.

## 5. Criterios de aceptación

1. **RTF objetivo:** ≤ 0,06 en el S23 con la voz por defecto (hoy 0,111–0,185).
   Un capítulo de 110 s de audio: de 20,4 s a **≤ 7 s**.
2. **Libro completo:** 36 capítulos de un libro real, cronometrado de punta a
   punta, con el motor reutilizado. Es la aceptación que sigue pendiente desde
   fase 7.
3. **Calidad:** el sidecar y los tiempos por frase son idénticos a la ruta serie
   (test de orden exacto, no aproximado).
4. **Memoria:** degradación automática a N=1 en dispositivos de RAM baja
   (`isLowRamDevice`). **Decisión de producto (2026-12-06): N=2 siempre en el
   resto.** El pico medido con dos motores vivos es 1424 MB en el S23 y se
   acepta: la prioridad es el tiempo de conversión y el dispositivo lo sostiene.
   El objetivo viejo de ≤1,2 GB queda descartado con esa decisión.
5. **Térmica:** RTF estable (±15 %) durante 20 minutos continuos.
6. **Catálogo:** las 10 voces convierten sin error; ninguna supera RTF 0,15, y
   las `x_low`/`low` quedan por debajo de 0,07. El catálogo no se recorta para
   ganar velocidad.

## 6. Riesgos

| Riesgo | Impacto | Mitigación |
|---|---|---|
| L2 rompe el orden del sidecar | Read-along desincronizado | Ensamblar por índice; test byte a byte contra la ruta serie |
| Pool ≠ más rápido (memoria saturada) | 0 % de ganancia, +RAM | Matriz L3 con N=1..4 antes de comprometer el diseño |
| Throttling térmico en el S23 | RTF degrada a los minutos | Medir 20 min; N adaptativo por temperatura si hace falta |
| Motor cacheado retiene 406 MB | Presión de memoria en segundo plano | Liberar en reposo; cerrar al vaciar la cola |
| int8 regresión en ARM | Voz más lenta que fp32 | A/B por voz en Fase 2 |
| `x_low` suena peor de lo tolerable | Producto | Decisión de Luis al oído; el catálogo conserva las `medium`/`high` |
| El segundo hablante de sharvard no existe | Plan de catálogo inflado | Verificar la metadata del `.onnx` antes de prometerlo |

## 7. Lo que NO se hace, y por qué

| Idea | Veredicto | Evidencia |
|---|---|---|
| Portar el convertidor a Rust | No acelera | VITS domina; wrapper Rust 0,149 vs Python 0,145 en el mismo modelo. sherpa-rs son los mismos bindings al mismo C++ |
| `TextToSpeech` del sistema como motor de conversión | No puede | Sin formato garantizado, sin `onRangeStart` en motores neuronales, se corta con pantalla apagada (`ARQUITECTURA.md` §6.1) |
| Más hilos intra-op | Empeora | Piper 1 núcleo 0,184 → 4 núcleos 0,221 |
| Paralelizar capítulos enteros | No | `ARQUITECTURA.md` §236; además duplica motores y encoders. L2 da el mismo paralelismo con memoria acotada y orden controlado |
| Cambiar a xTTS/MeloTTS/Supertonic | No | Más lentos, sin runtime Android o licencia no comercial (`INVESTIGACION.md` §3) |
| Bajar la calidad de codificación | Irrelevante | El encoder es 2–4 % del costo |
| Recortar el catálogo para ganar velocidad | No | Prioridad de producto: el catálogo manda sobre la naturalidad |
