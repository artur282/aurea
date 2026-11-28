# Renombrado a Áurea

Objetivo: pasar de "Audilibros" a "Áurea" en el repo y en la aplicación. Branch: main (sin commits del agente; solo Luis commitea). Entrega: cambios en el árbol de trabajo, verificación JVM + auditoría de nombres. Runner: wrapper de `.agents/skills/gradle-run/scripts/gradle_run.py`.

## Specs

S1. "Áurea ese mismo es / Cambia el nombre en el repo y en la aplicación" — el nombre visible de la app pasa a ser **Áurea** (con tilde) y el proyecto deja de presentarse como Audilibros en app, Gradle y documentación.

S2. Alcance elegido por el usuario: "Todo local + GitHub (Recommended)" —paquetes Kotlin y `applicationId` → `com.artur282.aurea`, `app_name` "Áurea", docs y configuración; además renombrar el repo en GitHub de `artur282/audilibros` a `artur282/aurea` con la sesión autenticada de `gh`. Aceptado explícitamente que la app se instalará como nueva en el S23 y que los datos de la instalación anterior quedan aparte.

S3. Restricciones del repo que se respetan: `pantallas/` es fuente de diseño y **no se modifica** (por eso sus nombres de archivo y los enlaces que los apuntan se conservan); `odd/` conserva los logs históricos verbatim; los commits los hace Luis, no el agente.

## Tasks

- T1 — S1-S2 — inline — completado — Renombrado de código: paquetes, namespace/applicationId, clases, recursos, propiedades y variables de entorno; 363 archivos y 17 rutas. Commit: 0ce4876.
- T2 — S1-S2 — inline — completado — Documentación y herramientas: README, PLAN, ARQUITECTURA, inicio, docs/, GLOSARIO, INVESTIGACION, tools/, AGENTS.md; pantallas/ y logs odd/ intactos. Commits: 0ce4876, e9f630f (inicio.md).
- T3 — S2 — inline — completado — `gh repo rename aurea --repo artur282/audilibros --yes` confirmado; `gh repo view artur282/aurea` y `git remote -v` verificados. Commit: no aplica.
- T4 — S1-S3 — inline — completado — 651 tests JVM verdes + assembleDebug/compileDebugAndroidTestKotlin verdes; verificador independiente: S2/S3 PASS, S1 bloqueador corregido (5 textos sin tilde) y `NombreVisibleTest` verde (3 tests); revisión nativa no disponible (lens_context_budget_exceeded). Commit del test: 0ce4876.

Ruta elegida: inline para todas; no hay dos unidades independientes que justifiquen writers paralelos ni presión de contexto. Riesgo: ítem 3 (contrato público: applicationId/paquete) — activa verificador independiente.

## Log

L1 (verbatim): "Quiero darle un nombre a la aplicación. Ya que actualmente solo se llama audiolibro
Dame ideas"

L2 (verbatim): "Áurea ese mismo es
Cambia el nombre en el repo y en la aplicación"

L3 (2026-11-28): El usuario eligió la opción "Todo local + GitHub (Recommended)" en la pregunta de alcance: renombrado completo local (paquetes, applicationId,nombre visible, docs) y renombrado del repo en GitHub con gh autenticado.

L4 (2026-11-28): Mapa inicial: ~1814 ocurrencias de "audilibros" en 393 archivos (mayoría declaraciones de paquete). Puntos sensibles: applicationId `com.artur282.audilibros`, clases AudilibrosApp/AudilibrosDatabase/AudilibrosTheme/AudilibrosAppShell, `AUDILIBROS_EPUB_CORPUS`, `AUDILIBROS_PUBLIC_DIR`, permisos FileProvider y tests instrumentados. `pantallas/` tiene 27 archivos con el nombre viejo y está prohibido modificarlo.

L5 (2026-11-28): Verificación planeada con el wrapper gradle-run (create/run/finish como comandos standalone); sin commits del agente según AGENTS.md.

L6 (2026-11-28): `./gradlew :core:test :tts:test :data:test :app:test` → exit 0 (BUILD SUCCESSFUL, sin failed tasks; solo warnings preexistentes de deprecación). `./gradlew :app:assembleDebug :app:compileDebugAndroidTestKotlin` → exit 0 (82 tasks, 11 ejecutadas). Workflow gradle-run 380ecac7de0ab77dcd2084efa85f83bb finalizado.

L7 (2026-11-28): Correcciones de consistencia tras la auditoría: tag de logcat en docs (`AureaApp:V`), texto visible del shell (`"Áurea"`), referencia de lámina `audilibros_logo` conservada, docstring de `tools/generar_marca.py` con tilde.

L8 (2026-11-28): RDD activo por default. `gentle-ai review assess` → risk high / review_due true; tras declarar los 339 paths untracked del renombrado, `review start` devolvió `lens_context_budget_exceeded` (`mutation_outcome: not_started`): no se creó autoridad ni hubo consentimiento. Native review queda terminal/unavailable para este candidato; la cobertura independiente la aporta gentle-ai-verify.

L9 (2026-11-28): gentle-ai-verify: S2/S3 PASS; S1 FAIL con 5 literales visibles sin tilde (`PantallaPrimerArranque.kt:169,176,224`, `PantallaAjustes.kt:204`, `ForegroundStartPolicy.kt:54`). Corregidos en un lote y añadido `app/src/test/kotlin/com/artur282/aurea/NombreVisibleTest.kt` (JUnit4, 3 tests) como regresión; recheck enfocado `:app:testDebugUnitTest --tests com.artur282.aurea.NombreVisibleTest` → exit 0 (BUILD SUCCESSFUL). El test usa `org.junit.Assert` porque `:app` no depende de kotlin-test. Scratch del verificador `/tmp/opencode/aurea-verify-f21N5p` eliminado por el padre.

L10 (2026-11-28): Incidente del verificador (no estado del repo): sus dos primeras corridas Gradle escribieron en `/home/arthur/.gradle/` (caches, daemon log, kotlin-profile) porque `user.home` de Java ignora `$HOME` y un daemon preexistente sirvió los builds; ningún archivo del workspace cambió por eso.

L11 (2026-11-28): A pedido explícito del usuario se hicieron los commits `0ce4876` (renombrado + test) y `e9f630f` (inicio.md) y se pushearon a `origin/main` (`4495580..e9f630f`). Se excluyeron deliberadamente los untracked preexistentes `.atl/` y `android-skills.zip`.
