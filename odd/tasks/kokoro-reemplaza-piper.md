#kokoro-reemplaza-piper

Objetivo: reemplazar Piper/VITS por Kokoro-82M en todo el pipeline de voz. Sin commits (Luis). Todos los artifacts fuera del repo.

## Specs

- **S1.** «cambia la generación de voz de tts a Kokoro-82M ya que las voces son más naturales».
- **S2.** Decisión del dueño (2026-11-28): **«Reemplazo total ya»** — Kokoro multi-lang v1.1, sin Piper; se aceptan 3 voces españolas y modelos ~147 MB.
- **S3.** El audio generado debe seguir cumpliendo el contrato: Ogg/Opus, sidecar con marcas de frase, sample rate correcto, reproducción y read-along intactos.
- **S4.** Catálogo, importación SAF, resolución de voz, tests y documentación deben reflejar Kokoro; sin referencias muertas a Piper en producción.

## Tasks

- T1 — Descargar/inspeccionar modelo Kokoro oficial y confirmar API — ✅ done (v1.0 int8 127 MB; 54 speakers; ES sids 28/29/53; v1.1 no tiene ES)
- T2 — Adaptar :tts (TtsConfig/VoiceFiles/TtsEngine/NativeEngineGate) — ✅ done (lang=es, voices.bin, sid por voz)
- T3 — Adaptar :app (catálogo, descarga, importación, resolución, UI) — ✅ done (3 voces comparten paquete; id paquete:sid)
- T4 — Tests JVM y ajuste de docs/licencias — ✅ done (RED→GREEN en :tts; 651 tests JVM verdes; lint 0 errores)
- T5 — Verificación E2E con el EPUB de El corazón delator — ✅ done (4 OGG + 4 sidecars, 100 %, reproductor y read-along OK)

## Log

- L1 (2026-11-28, pedido de Luis): «cambia la generación de voz de tts a Kokoro-82M ya que las voces son más naturales».
- L2 (decisión): «Reemplazo total ya». Verificado antes: sherpa-onnx v1.13.8 ya incluye OfflineTtsKokoroModelConfig; Kokoro es Apache-2.0; modelo int8 multi-lang v1.0 = 127 MB (el v1.1 no tiene voces ES); upstream lista 3 voces españolas y advierte soporte no-inglés delgado.
- L3 (restricción): Kokoro usa layout model.int8.onnx + voices.bin + tokens.txt + espeak-ng-data/ (+ lexicons en/zh), distinto del Piper anterior (model.onnx + tokens.txt + espeak-ng-data/); para v1.0 se pasa lang="es".

- L4 (verificación): `./gradlew :core:test :tts:test :data:test :app:testDebugUnitTest :app:assembleDebug :app:lintDebug` → SUCCESS; core 206 (1 skipped), tts 37, data 72, app 336 = 651 tests, 0 fallos; lint 0 errores.
- L5 (E2E 2026-11-28, AVD lite_phone_36): voz Kokoro v1.0 int8 en media dir → pantalla Voces detecta 3 hablantes ES; reconversión de corazon-delator.epub terminó con 4/4 capítulos, 4 OGG Opus 48 kHz y 4 sidecars (voice=kokoro-int8-multi-lang-v1_0); reproductor avanza (0:04/2:43) y read-along sigue la voz con auto-scroll.
