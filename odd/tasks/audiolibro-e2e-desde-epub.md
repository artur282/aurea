# audiolibro-e2e-desde-epub

Objetivo: descargar un EPUB corto de dominio público, crear un audiolibro con la app y registrar bugs/mejoras del proceso. Sin commits (Luis). Scratch fuera del repo: /tmp/opencode/audilibro.

## Specs

- **S1.** «Ok descarga de internet un libro corto en formato epub(de dominio público) y crea un audiolibro durante el proceso busca errores bugs y cosas que se puedan mejorar».
- **S2.** El audiolibro debe salir del pipeline real de la app (importación → segmentación → conversión TTS → audio + sidecar), no de un script paralelo.
- **S3.** Registrar con evidencia todo bug/error/hallazgo de mejora; corregir los que sean pequeños y claros dentro del alcance.

## Tasks

- T1 — Descargar EPUB corto de dominio público y voz VITS pequeña; verificar checksums — hecho: IA `El corazón delator` (11 KB, 2295 palabras, EPUB válido) + voz `vits-piper-es_ES-carlfm-x_low` (sha256 verificado)
- T2 — Preparar emulador (S1) — hecho: APK `-Paudilibros.debugAbis=x86_64`, voz y EPUB pusheados
- T3 — Importar y convertir (S2) — hecho: importación SAF, 5→4 capítulos, audio OGG + sidecars; reproducción y read-along verificados
- T4 — Bugs/mejoras (S3) — hecho: skip del aviso IA (con test RED→GREEN) + pista en la hoja de importación; otros hallazgos registrados
- T5 — Verificación (S3) — hecho: 4 OGG/4 JSON, 576 s, 2,57 MB; JVM 653 verdes, lint 0 errores

## Log

- L1 (2026-11-28, pedido de Luis): «Ok descarga de internet un libro corto en formato epub(de dominio público) y crea un audiolibro durante el proceso busca errores bugs y cosas que se puedan mejorar».
- L2: restricción conocida: el APK debug por defecto solo trae arm64-v8a; hay que compilar con -Paudilibros.debugAbis=x86_64,arm64-v8a para el emulador lite_phone_36 (API 36). La voz necesita modelo .onnx + tokens.txt + espeak-ng-data/ en getExternalMediaDirs()/voices/.
- L3 (descargas): EPUB `https://archive.org/download/el-corazon-delator-allan-poe_20210703/El%20corazón%20delator%20-%20Allan%20Poe.epub` (11.100 B, 4 páginas + notice). Voz `vits-piper-es_ES-carlfm-x_low.tar.bz2` del release tts-models de k2-fsa (26 MB; sha256 `15585c5a…` coincide con `VocesRemotas`). Gutendex/gutenberg.org no respondieron (503/timeout); Archive.org sí.
- L4 (E2E): emulador `lite_phone_36` + APK x86_64 + voz en `/sdcard/Android/media/com.artur282.audilibros/voices/`. Importación por SAF (file picker). Primera corrida: 5 capítulos, el primero era el aviso de Internet Archive en inglés leído con voz española (82,8 s). Conversión 5/5, reproducción (0:05/1:22) y read-along OK. Sidecars con Δ 5–15 ms frente a la duración decodificada.
- L5 (bug 1, corregido): `EpubReader` metía `notice.html` del EPUB generado por IA como capítulo 1. Test RED en `EpubReaderTest` y fix en `assembleChapters` (filename `notice.html` + frase del aviso en los 2 primeros párrafos). Re-importado desde cero (`pm clear`): **4 capítulos**, "Page 0" primero, 4/4 listos, 4 OGG + 4 JSON, 576 s totales, 2,57 MB.
- L6 (bug 2, corregido): el selector de carpeta SAF rechaza `Download` raíz ("Can't use this folder — To protect your privacy…") y el botón queda deshabilitado. Añadida pista en la descripción de «Escanear carpeta»: elegir una subcarpeta.
- L7 (hallazgos no corregidos): `android input tap` falló una vez con `UiTree/flags null` (fallo de la CLI, reintentando funcionó); System UI del AVD entra en ANR transitorio al arrancar con poca RAM (se recupera con «Wait»); el chip «Sin voz» del detalle significa "sin voz asignada al libro" aunque se usó la voz global (podría mostrar la voz efectiva del sidecar).
- L8 (verificación final): `./gradlew :core:test :tts:test :data:test :app:test :app:assembleDebug` → BUILD SUCCESSFUL (core 206/1 skipped, tts 35, data 72, app 340; 653 total); `:app:lintDebug` → BUILD SUCCESSFUL, 0 errores. APK de emulador compilado con `-Paudilibros.debugAbis=x86_64`. Sin commits.
