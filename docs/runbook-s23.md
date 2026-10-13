# Runbook — medición en el S23 (fases 2–7)

Objetivo: ejecutar en el S23 la lectura continua de la fase 2, la importación
masiva, la conversión de un libro completo, la escucha prolongada con pantalla
apagada, el read-along y los flujos nuevos de la fase 7 (carpeta, Gutenberg,
voces en línea y modo lectura), dejando evidencia estable de cada criterio.

Criterio de la fase 2: una pulsación de «Leer» rinde **> 60 s de audio**, con
`max_gap_ms < 250` y `underruns == 0`.

## A. Vía app (la medición de producto)

1. Prepara el teléfono: activa **Opciones de desarrollador → Depuración USB**,
   conecta el cable y confirma que aparece:
   ```bash
   adb devices        # el S23 debe salir como "device"
   ```
2. Instala la app:
   ```bash
   export JAVA_HOME="C:/Program Files/Android/Android Studio/jbr"
   ./gradlew :app:installDebug
   ```
3. Copia la voz extraída (la del tarball de la fase 2) a `Download/`:
   ```bash
   export MSYS_NO_PATHCONV=1
   adb push "C:/Users/Luis/AppData/Local/Temp/opencode/tts-spike/vits-piper-es_ES-davefx-medium" \
     /sdcard/Download/
   ```
4. En la app, pulsa **Importar voz** y elige `Download/` o la carpeta
   `vits-piper-es_ES-davefx-medium` (la importación localiza la voz en la raíz
   o un nivel más abajo). Espera al estado «Voz lista».
5. Limpia y sigue el resumen por Logcat:
   ```bash
   adb logcat -c
   adb logcat -s VoiceReport:V
   ```
6. Apaga la pantalla (el audio debe seguir sonando) y pulsa **Leer**. Deja
   correr **> 60 s**; el párrafo fijo rinde ~87 s.
7. Al terminar aparece la línea estable:
   ```
   TOTAL frases=<n> audio_ms=<n> max_gap_ms=<n> underruns=<n>
   ```
   Criterio: `audio_ms >= 60000`, `max_gap_ms < 250`, `underruns == 0`.
8. La misma línea queda en `files/voice-report.txt` (se sobrescribe en cada
   lectura):
   ```bash
   adb shell run-as com.artur282.audilibros cat files/voice-report.txt
   ```

## B. Vía tests instrumentados (`:tts:connectedDebugAndroidTest`)

Los tests de `:tts` provisionan la voz aparte, en el media dir del **paquete de
test** de la librería (`com.artur282.audilibros.tts.test`), no en el de la app:

```bash
export MSYS_NO_PATHCONV=1
adb shell mkdir -p /sdcard/Android/media/com.artur282.audilibros.tts.test/voices
adb push "C:/Users/Luis/AppData/Local/Temp/opencode/tts-spike/vits-piper-es_ES-davefx-medium" \
  /sdcard/Android/media/com.artur282.audilibros.tts.test/voices/
export JAVA_HOME="C:/Program Files/Android/Android Studio/jbr"
./gradlew :tts:connectedDebugAndroidTest
```

Corren `AudioPlayerTest`, `SpeechPipelineTest` (20 frases + estrés) y
`TtsEngineTest` (9 tests en total). El resumen del pipeline y la línea de
estrés se leen con:
```bash
adb logcat -d -s SpeechPipelineTest:V
```

## C. Qué capturar para el informe

- La línea `TOTAL …` de la vía A (Logcat **y** `files/voice-report.txt`).
- El RTF de la voz desde `TtsEngineTest` (tag del mismo nombre):
  ```bash
  adb logcat -d -s TtsEngineTest:V
  ```
  Cada frase imprime `rtf=…`; el informe completo queda en
  `files/tts-rtf-report.txt` del paquete de test.
- `./gradlew :app:connectedDebugAndroidTest` (2 tests, 0 *skipped*, 0 fallos)
  con la voz en `/sdcard/Android/media/com.artur282.audilibros/voices/`.

Nota: desinstalar la app borra `/sdcard/Android/media/com.artur282.audilibros/`;
si un test dice «No hay voz», repite el `adb push` correspondiente.

---

## D. Aceptación de fases 4–6 en el S23

Preparación común (una vez):

```bash
export PATH="$PATH:$LOCALAPPDATA/Android/Sdk/platform-tools"   # o el SDK del equipo
export MSYS_NO_PATHCONV=1
adb shell svc power stayon true
adb shell input keyevent KEYCODE_WAKEUP
```

### D.1 Importar el corpus real de 42 EPUB

1. Provisiona el corpus **en el teléfono** (el test no conoce rutas del PC):
   ```bash
   adb shell "rm -rf /data/local/tmp/epub-corpus; mkdir -p /data/local/tmp/epub-corpus"
   adb push "<carpeta-del-corpus>/." /data/local/tmp/epub-corpus/
   adb shell "find /data/local/tmp/epub-corpus -type f -name '*.epub' | wc -l"   # 42
   ```
2. Ejecuta la aceptación (importa con el `BookImporter` real y busca en SQL):
   ```bash
   ./gradlew :app:connectedDebugAndroidTest \
     -Pandroid.testInstrumentationRunnerArguments.class=com.artur282.audilibros.biblioteca.ImportacionCorpusTest
   ```
3. Evidencia: Logcat `-s ImportacionCorpusTest:V` y
   `files/importacion-corpus-report.txt` (`importados=42`, `busqueda_ms < 1000`,
   `portadas=42`). El test falla si falta un EPUB, si la búsqueda supera **1 s**
   o si algún libro queda sin metadatos/portada.

### D.2 Convertir `07 - Legion.epub` de principio a fin

1. Importa el EPUB desde la app (Biblioteca → Importar) y abre el detalle.
2. Pulsa **Convertir** y deja la cola en primer plano. Comprueba en la
   notificación el progreso real y que la app no pierde el capítulo si se
   cancela.
3. Reanudación: mata la app a mitad (`adb shell am force-stop
   com.artur282.audilibros`), reábrela y verifica que la cola sigue por el
   capítulo pendiente sin repetir los `DONE` (Room recupera `RUNNING→PENDING`).
4. Evidencia por capítulo (duración persistida en `chapters.durationMs`, que
   habilita el desalojo al 90 % y los porcentajes de la UI):
   ```bash
   adb shell run-as com.artur282.audilibros sqlite3 databases/audilibros.db \
     "SELECT chapterIndex, state, durationMs FROM conversion_jobs j LEFT JOIN chapters c USING (bookId, \"index\") WHERE bookId=(SELECT id FROM books WHERE title LIKE '%Legion%');"
   ```
   Nota: `sqlite3` no está en todos los builds; si falta, usa el detalle de la
   app (los capítulos muestran su duración) y el informe de la caché.
5. Criterio: los 36 capítulos en `DONE`, audio audible y continuo, y
   `durationMs` no nulo en todos.

### D.3 Escucha de 30 minutos con la pantalla apagada

1. Con el libro convertido, pulsa **Reproducir** y apaga la pantalla
   (`adb shell input keyevent KEYCODE_POWER`; `stayon` debe seguir en `true`
   solo para la provisión: apágalo con `adb shell svc power stayon false`).
2. Deja sonar **30 min** sin tocar el teléfono. El servicio
   `mediaPlayback` mantiene el audio y el progreso se guarda cada 5 s.
3. Evidencia:
   ```bash
   adb shell dumpsys media_session | grep -A3 audilibros
   adb logcat -d | grep -E "PlaybackService|ListeningSession" | tail -40
   ```
   Y en Room, el punto de reanudación avanzó:
   ```bash
   adb shell run-as com.artur282.audilibros sqlite3 databases/audilibros.db \
     "SELECT bookId, chapterIndex, positionMs, updatedAt FROM progress;"
   ```
4. Criterio: sin cortes audibles, la posición avanza y la sesión de escucha
   queda registrada al parar (Estadísticas → historial).

### D.4 Read-along (frase tocada → su audio)

1. En el reproductor abre **Read-along** de un capítulo convertido.
2. Toca una frase: el audio salta a su `startMs` y el resaltado sigue al
   sonido. El contrato automático es ±300 ms:
   ```bash
   ./gradlew :app:connectedDebugAndroidTest \
     -Pandroid.testInstrumentationRunnerArguments.class=com.artur282.audilibros.player.ReadAlongAceptacionTest
   ```
   Ese test usa el sidecar real y un controlador de mentira (no arranca el
   servicio Media3); la comprobación manual en la app es la que valida el
   servicio real.

---

## E. Verificación final (JVM + dispositivo)

```bash
# JVM
./gradlew :core:test :tts:test :data:testDebugUnitTest :app:testDebugUnitTest

# Dispositivo (despierta el teléfono antes)
adb shell input keyevent KEYCODE_WAKEUP
./gradlew :tts:connectedDebugAndroidTest :data:connectedDebugAndroidTest \
  :app:connectedDebugAndroidTest --console=plain
```

Criterio: 0 fallos y **0 *skipped*** en los tres módulos; los XML por test
quedan en `<módulo>/build/outputs/androidTest-results/connected/debug/`.

**Corrida rápida (política del proyecto, `.agents/skills/testing-setup/SKILL.md`):** en el día a día, JVM de los cuatro módulos + **solo las clases instrumentadas afectadas** (`-Pandroid.testInstrumentationRunnerArguments.class=…`), conservando la instalación (`-Pandroid.injected.androidTest.leaveApksInstalledAfterRun=true`); el debug compila **solo arm64** por defecto (emulador: `-Paudilibros.debugAbis=x86_64,arm64-v8a`). Antes de cada corrida: `adb shell svc power stayon true` + `KEYCODE_WAKEUP`. Ojo al ruido del harness: `UiAutomation.disconnect()` puede dejar `exit 1` **con 0 fallos en el XML**; validar por XML y por `TestRunner: run finished: N tests, 0 failed`.

---

## F. Aceptación manual de la fase 7 (flujos nuevos)

Preparación: la app de la fase 7 instalada (`./gradlew :app:installDebug`) y
red disponible solo para las descargas (los pasos 1 y 4 funcionan en modo
avión).

### F.1 Importar por carpeta (SAF `OPEN_DOCUMENT_TREE`)

1. Biblioteca → botón de importar → **«Escanear carpeta»**.
2. Elige una carpeta con EPUB/PDF (p. ej. `Documents/ebooks` o la que se
   preparó con `adb push` en D.1).
3. Comprueba el banner («Buscando EPUB y PDF…» con `total = 0` durante el
   barrido) y **Cancelar** a mitad: no debe dejar residuos ni romper la
   importación.
4. Evidencia del informe: importados / duplicados / fallos con su motivo; los
   repetidos dentro de la carpeta y contra la biblioteca se descartan por
   SHA-256.
5. Criterio: aparecen los EPUB/PDF de la carpeta (incluidos subdirectorios) y
   el informe cuadra; cancelar no revienta.

### F.2 Gutenberg (Gutendex): buscar, descargar y copia pública

1. Menú ⋮ → **Gutenberg** (o la hoja de importación → «Buscar en Gutenberg»).
2. Busca p. ej. `Quijote`; prueba los chips de idioma (**Español por defecto**,
   Inglés, Francés, Todos), el campo de **tema**, el **orden** (Popular, A-Z,
   Z-A, Aleatorio) y **«Cargar más»** (pagina con el `next` del catálogo).
3. Un resultado con EPUB ofrece **«Descargar EPUB»**; uno sin EPUB muestra
   **«Sin EPUB»** deshabilitado y no descarga.
4. Al terminar: el libro queda en la biblioteca y la copia en
   `Download/Audilibros/`. Comprobación por consola:
   ```bash
   adb shell ls -la /sdcard/Download/Audilibros/
   ```
   y en la app **Archivos** debe verse en `Download/Audilibros/`.
5. «Guardar en…» (`ACTION_CREATE_DOCUMENT`) permite colocarlo en `Audiobooks/`
   a mano (EPUB/PDF no se admiten ahí por MediaStore).
6. Detalle de un libro con capítulos `DONE` → **«Exportar audio a Audiobooks/»**
   copia el audio con `MediaStore.Audio` (API 29+; en 26–28 avisa de que no
   está soportado).
7. Criterio: búsqueda/filtros y paginación OK, EPUB descargado e importado,
   «Sin EPUB» honesto, copia visible en `Download/Audilibros/`, export de audio
   en `Audiobooks/` y cancelar en cualquier punto sin instalaciones parciales.

### F.3 Voces en línea: muestra y descarga con checksum

1. Voces → sección **«Voces en línea»**.
2. Pulsa **Muestra** en una voz con muestra (p. ej. `es_ES-davefx-medium` ya
   instalada) y **Detener**; sin red debe fallar con mensaje, no reventar.
3. Prueba la **búsqueda** y los filtros de **país** y **género** (el género
   solo aparece donde está establecido; el resto, «sin dato») y comprueba que
   las **7 voces sin muestra** (`glados`, `miro`) enseñan «sin vista previa»,
   nunca un botón falso.
4. **Descargar** `es_MX-claude-high` (o `es_ES-carlfm-x_low`, la más pequeña):
   observa las fases (descarga → verificando → extrayendo) y el checksum
   verde; al terminar el badge cambia a **Instalada**.
5. Cancela a mitad: el `.part` de GitHub se conserva (reanudable); un checksum
   inválido descarta la descarga y limpia el staging.
6. Si GitHub falla, la tarjeta ofrece **«Probar desde HuggingFace»**.
7. Criterio: preview audible, descarga con progreso/cancelación y `sha256`
   verificado; la voz queda instalada y disponible para convertir.

### F.4 Modo lectura (`PantallaLector`)

1. Detalle de un libro → **«Leer»** (con capítulos, aunque no tenga audio).
2. Navega con ‹ › y abre la hoja «Lectura»: cambia tamaño (14–24 sp) e
   interlineado (1,2–1,8); al reabrir deben persistir.
3. En un libro convertido, pulsa **«Escuchar desde aquí»** en un párrafo: el
   audio salta a ese párrafo (±1 frase).
4. Un PDF del corpus se lee; si no tiene audio, lo avisa; en `NEEDS_OCR` el
   botón «Leer» está deshabilitado con el aviso de OCR.
5. Criterio: texto visible y navegable, tipografía persistida, salto al audio
   por párrafo y avisos honestos cuando no hay texto/audio.

### F.5 Cierre de la fase 7

- Últimas suites documentadas (2026-09-13): `:tts` **17/17** · `:data` **60/60**
  y `:app` **104/104** (ola de captura de cierres), 0 *skipped*; el fix FGS se
  validó con la clase aislada (RED→GREEN) y manual. XML en
  `<módulo>/build/outputs/androidTest-results/connected/debug/`.
- ⚠️ Posteriores al cierre: la migración a **Gutendex**, el catálogo de **27
  voces** y la copia externa de crashes no se han re-probado en dispositivo ni
  con APK reconstruido; al retomar, re-ejecutar las suites o al menos las clases
  afectadas (ver la nota de corrida rápida en §E).
- Modo avión: todo funciona salvo las pantallas de descarga (Gutenberg, voces
  y muestras), que muestran «Sin conexión».
- Queda pendiente el cierre del dueño: los cuatro flujos de arriba,
  `07 - Legion.epub` completo y 30 min con la pantalla apagada.

---

## G. Informes de cierre (crash)

La app instala un manejador global que escribe `crash-<timestamp>.txt` en
`filesDir/crashes` **y** en el directorio externo propio
(`getExternalFilesDir("crashes")`) antes de delegar en el manejador anterior.

- APK **debug** (interno, `run-as`):
  ```bash
  adb shell run-as com.artur282.audilibros ls files/crashes
  adb exec-out run-as com.artur282.audilibros cat files/crashes/crash-<timestamp>.txt > crash.txt
  ```
- APK **release** (externo, sin depurar):
  ```bash
  adb shell ls /sdcard/Android/data/com.artur282.audilibros/files/crashes/
  adb pull /sdcard/Android/data/com.artur282.audilibros/files/crashes/ ./crashes/
  ```
- El informe incluye versión, dispositivo/API, hilo, traza con causas y cola de
  logcat best-effort (1 s / 32 KB).
- Recordatorio: los tests que revientan el proceso a propósito
  (`CrashRecorderDeviceTest`) se ejecutan aislados.
