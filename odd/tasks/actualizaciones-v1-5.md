# Actualizaciones desde GitHub — v1.5

Feature #16. Rama `actualizaciones-v1-5` (stack sobre
`voces-navegacion-v1-5`).

## Specs

- **S1 (chequeo)**: consultar `releases/latest` de `artur282/aurea` por HTTPS,
  parsear tag, nombre, cuerpo y assets; elegir el `.apk`; comparar la versión
  semántica contra `BuildConfig.VERSION_NAME`. Tests JVM del parser y del
  comparador.
- **S2 (UI)**: sección «Actualizaciones» en Ajustes con versión actual,
  interruptor de búsqueda automática, «Buscar ahora», estados (comprobando, al
  día, disponible, descargando %, listo, error) y acción «Instalar».
- **S3 (automático)**: trabajo periódico diario con WorkManager y red no
  medida cuando el interruptor está activo; al encontrar una versión nueva,
  descarga el APK y publica una notificación. Android exige confirmación del
  usuario para instalar: no se promete instalación silenciosa.
- **S4 (seguridad)**: sólo HTTPS, User-Agent de la app, verificación del
  `packageName` del APK descargado y SHA-256 si el release lo publica; el APK
  vive en `cacheDir` y se instala con `PackageInstaller`.
- **S5**: tests JVM verdes, `:app:assembleDebug` OK, docs, issue #16.

## Tasks

- [x] T1 Núcleo: versión semántica + parser de release — S1
- [x] T2 Repositorio, descarga e instalación — S1/S4
- [x] T3 VistaModelo, sección de Ajustes y ajuste persistido — S2
- [x] T4 Worker periódico, notificación y scheduler — S3
- [x] T5 Tests, build y docs — S5

## Log

- **L1** (2026-12-06) Pedido del usuario: «Agrega la opción de buscar
  actualizaciones, revisar el repo en busca de nuevas versiones y actualiza
  automáticamente».
- **L2** (2026-12-06) Entregado y pusheado en `actualizaciones-v1-5`
  (`6c509c5`): parser/versión, repositorio, PackageInstaller, Worker diario,
  notificación y sección en Ajustes. 931 tests JVM verdes; `:app:assembleDebug`
  OK; en AVD contra la release real: «Ya tenés la última versión». Issue #16
  abierta hasta el merge.
