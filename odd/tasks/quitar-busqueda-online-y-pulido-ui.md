# quitar-busqueda-online-y-pulido-ui

Objetivo: quitar la búsqueda de libros online (Project Gutenberg), corregir bugs de UI y pulir insets/tap targets. Rama `main` (sin commits: los hace Luis). Runner JVM: `./gradlew :core:test :tts:test :data:test :app:test`; UI: emulador Medium_Phone_API_37.0 (`connectedDebugAndroidTest` por clase).

## Specs

- **S1.** Quitar toda opción de UI para buscar libros online: el ítem «Gutenberg» del menú ⋮, la opción «Buscar en Gutenberg» de la hoja de importación y el botón «Buscar en Gutenberg» del estado vacío. Ninguna ruta debe quedar alcanzable.
- **S2.** Eliminar la implementación de la búsqueda online de libros y su código muerto: pantalla, ViewModel, cliente Gutendex, parser de `:core`, descargador de libros y sus tests. El catálogo de voces online se conserva intacto.
- **S3.** La búsqueda de la Biblioteca debe poder usarse siempre que se active, también con la biblioteca vacía o sin resultados: el campo no puede desaparecer al escribir una consulta sin coincidencias.
- **S4.** La UI debe respetar las barras del sistema (edge-to-edge forzado por targetSdk 36): el onboarding no puede quedar bajo la barra de estado y el mini-player no puede quedar bajo la barra de navegación.
- **S5.** Corregir los defects de UI detectados en la revisión y actualizar la documentación afectada (README, inicio.md, AGENTS.md, docs de UI/fase 7) para que no anuncie la búsqueda online de libros.
- **S6.** Verificación: suites JVM verdes, `:app:assembleDebug` verde y las pruebas instrumentadas de Biblioteca/shell verdes en el emulador.

## Tasks

- T1 — Quitar entradas y código de Gutenberg (S1, S2) — hecho: sin referencias en `:app`/`:core` salvo los `assertDoesNotExist` de los tests
- T2 — Arreglar búsqueda de la Biblioteca en vacío/sin resultados (S3) — hecho: campo hoisted sobre los estados; test instrumentado actualizado
- T3 — Insets del onboarding y mini-player (S4) — hecho: `enableEdgeToEdge`, `systemBarsPadding`, `navigationBarsPadding` e iconos de barras según el tema
- T4 — Revisión de bugs, docs y verificación completa (S5, S6) — hecho: JVM 652 verdes, lint 0 errores, APK debug construido, docs actualizadas. Instrumentados actualizados pero **no ejecutados**: el emulador API 37 sufrió ANR de System UI por RAM del host (14 GB) y se apagó.

## Log

- L1 (2026-11-28, pedido de Luis): «revisa lo sigue / Si hay desarrollos pendiente / Busca bugs y errores / Mejora la interfaz / Quita la opción de buscar libros online».
- L2: Estado de partida verificado: árbol limpio salvo `.atl/` y `android-skills.zip` sin trackear; suites JVM verdes (build successful, 2m17s); lint con 1 error solo en un test instrumentado (`ViewModelConstructorInComposable`) y avisos menores.
- L3: Revisión de pendientes: PLAN.md solo lista aceptaciones manuales (Legion completo, 30 min con pantalla apagada, flujos de fase 7, APK y commit); no hay desarrollo de producto a medias.
- L4 (T1): borrados `app/.../gutendex/` (4), `app/.../descargas/BookDownloader.kt`, `core/.../online/GutendexJson.kt`, `red/RitmoDePeticiones.kt` y sus tests (8 archivos). Editados shell, `AudilibrosApp`, Biblioteca, HojaImportar, `MensajeDeRed` y comentarios. `grep -rn 'gutendex|Gutenberg' app/src core/src` solo devuelve los `assertDoesNotExist` de los tests.
- L5 (T2): el campo de búsqueda vivía dentro de `RejillaBiblioteca`; con biblioteca vacía la lupa no mostraba nada y al no haber resultados el campo desaparecía. Ahora se pinta en `ContenidoBiblioteca` antes del `when`, con padding 16 dp; `unaBusquedaSinResultados…` comprueba que sigue visible.
- L6 (T3): `MiniPlayer` bajo la barra de gestos y onboarding bajo la barra de estado (targetSdk 36 fuerza edge-to-edge). Añadidos `navigationBarsPadding`, `systemBarsPadding`, `enableEdgeToEdge()` y apariencia de iconos de barra según `shouldUseDarkTheme`.
- L7 (T4): revisión extra: el informe de importación no se podía cerrar (añadido «Ocultar») y el FAB quedaba activo durante una importación (oculto mientras `importing != null`). Arreglado el único error de lint (`ViewModelConstructorInComposable` en `ColaGlobalPantallaTest`). Evidencia: `./gradlew :core:test :tts:test :data:test :app:test` → BUILD SUCCESSFUL; `core 205 (1 skipped) · tts 35 · data 72 · app 340`; `./gradlew :app:lintDebug` → BUILD SUCCESSFUL, 0 errors.
- L8 (docs, S5): actualizados README (ES/EN), inicio.md, AGENTS.md, PLAN.md, ARQUITECTURA.md (§3 paso 8), INVESTIGACION.md (§12/12.1 como histórico) y runbook (F.2). PLAN/plan-fase-7/INVESTIGACION conservan la evidencia histórica marcada como retirada.
- L9 (limpieza): al retirar Gutenberg quedó muerto `BibliotecaPublica` (solo copiaba EPUB descargados); se eliminó la interfaz/implementación y su test instrumentado, y su helper `nombreSeguroParaMediaStore` se movió a `ExportarAudiobooks.kt` (único usuario). El texto de Ajustes ya no promete `Download/Audilibros`.
- L10 (verificación final, 2026-11-28): `./gradlew :core:test :tts:test :data:test :app:test :app:assembleDebug` → BUILD SUCCESSFUL; `core 205/1 skipped · tts 35 · data 72 · app 340`, 0 fallos; `./gradlew :app:lintDebug` → BUILD SUCCESSFUL, 0 errores; `app-debug.apk` 63.935.699 B. `grep -rn 'Gutenberg|Gutendex' app/src/main core/src/main` → sin referencias en producción (solo `assertDoesNotExist` en tests). `git diff --stat`: 42 archivos, +186/−3142.
- L11 (límite): pruebas instrumentadas de UI no corridas. Se intentó emulador `Medium_Phone_API_37.0`; System UI entró en ANR por falta de RAM del host y no fue posible una captura estable. Evidencia de UI queda en código + tests instrumentados (compilados con ./gradlew :app:compileDebugAndroidTestKotlin, BUILD SUCCESSFUL), pendiente de corrida en el S23.
