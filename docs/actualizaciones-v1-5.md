# Actualizaciones desde GitHub — v1.5

Rama `actualizaciones-v1-5` (stack sobre `voces-navegacion-v1-5`), issue #16.

## Entregado

- **Chequeo:** `UpdateRepository` consulta
  `releases/latest` de `artur282/aurea`, parsea la respuesta con el JSON
  ligero de :core y elige el APK (prefiere arm64). `VersionAurea` compara
  major/minor/patch contra la versión instalada.
- **Ajustes:** sección «Actualizaciones» con versión actual, interruptor de
  búsqueda automática (activo por defecto), «Buscar ahora» y estados
  comprobando, al día, disponible, descargando (%), instalando y error.
- **Instalación:** descarga a `cacheDir` con `DescargadorHttp`, verifica
  tamaño, SHA-256 si la release publica `digest` y `packageName`; entrega el
  archivo a `PackageInstaller`. Android siempre muestra su confirmación: una
  app normal no instala un APK en silencio.
- **Automático:** `UpdateCheckWorker` diario con WorkManager y red no medida;
  al encontrar una versión nueva descarga y publica una notificación con acción
  «Instalar». El interruptor programa o cancela el trabajo.
- **Seguridad:** sólo HTTPS, User-Agent de la app y APK en caché.

## Verificación

- **931 tests** JVM verdes (`:core` 245 · `:tts` 48 · `:data` 78 ·
  `:app` 560; 1 skipped de corpus), 0 fallos; `:app:assembleDebug` OK.
- En AVD API 37, con la app 1.4.0 contra la release real del repo:
  «Ya tenés la última versión.».
- Commit `6c509c5`; rama `actualizaciones-v1-5` pusheada; issue #16 abierta
  hasta el merge.

## Límites

- El repo no tiene firma release: el APK publicado es debug arm64-v8a.
- La instalación real de una versión nueva no se pudo ejercitar porque la
  última release (1.4.0) es la misma que la instalada; el prompt del sistema
  queda verificado por compilación y diseño.
- GitHub limita 60 peticiones/hora sin token; la revisión diaria está muy por
  debajo.
- La notificación depende de POST_NOTIFICATIONS; si el usuario la niega, la
  sección de Ajustes sigue funcionando.
