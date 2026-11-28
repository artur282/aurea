# cli-y-avd-liviano

Objetivo: usar Android CLI + un AVD liviano y documentar los casos de uso en AGENTS.md. Sin commits (los hace Luis). Runner: ./gradlew; dispositivo: emulador local.

## Specs

- **S1.** «Usa tanto la cli como el avd más liviano»: instalar y usar el `android` CLI y crear/configurar un AVD de bajo consumo.
- **S2.** «La cli se usa para probar funcionalidades mientras que el avd más liviano solo para visualizar como van quedando el desarrollo de manera rápida»: separar los roles — CLI = instalación, ejecución e inspección funcional; AVD liviano = repaso visual rápido.
- **S3.** «Documenta estos casos de uso en un agents.md (si no existe crealo)»: AGENTS.md ya existe en la raíz; actualizarlo con ambos casos de uso, comandos y límites.

## Tasks

- T1 — Instalar CLI y verificar comandos (S1) — hecho: v1.1.16919734 en ~/.local/bin/android
- T2 — Crear/configurar AVD liviano (S1, S2) — hecho: lite_phone_36 (google_apis API 36, swiftshader, 2560 MB efectivos, ~3,6 GB RSS) arrancado con CLI
- T3 — Probar funcionalidades con la CLI (S2) — hecho: install/run delta, input tap/text/key, layout, screen capture; menú sin Gutenberg y buscador en «Sin resultados» verificados en pantalla
- T4 — Documentar casos de uso (S3) — hecho: nueva sección «Banco de pruebas: Android CLI + AVD liviano» en AGENTS.md + línea coherente en inicio.md §5

## Log

- L1 (2026-11-28, pedido de Luis): «Usa tanto la cli como el avd más liviano / La cli se usa para probar funcionalidades mientras que el avd más liviano solo para visualizar como van quedando el desarrollo de manera rápida / Documenta estos casos de uso en un agents.md (si no existe crealo)».
- L2: estado previo: `android` no está en PATH; único AVD `Medium_Phone_API_37.0` con imagen `google_apis_playstore`, `hw.gpu.mode=auto` y 2048 MB que el emulador elevó a 4096 MB → ANR de System UI en este host de 14 GB.
- L3 (CLI): instalada con el script oficial en `~/.local/bin/android`; `android -V` → 1.1.16919734, `android info` → SDK /home/arthur/Android/Sdk. `android emulator create medium_phone` creó un AVD con imagen Play API 36; se renombró a `lite_phone_36` y se editó su config.ini.
- L4 (AVD liviano): se instalaron imágenes `system-images/android-36/google_apis/x86_64` y `system-images/android-37.0/google_apis/x86_64`. Comparación medida: API 37 google_apis → "Increasing RAM size to 4096MB", RSS ~4,9 GB; API 36 google_apis → "Increasing RAM size to 2560MB", RSS ~3,6 GB. El AVD original google_apis_playstore también elevaba a 4096 MB y dio ANR de System UI.
- L5 (funcional con CLI): `android install --apks=...` envió 60,97 MB; `android run --apks=...` hizo delta install de 1,02 MB (98,33 % menos). Onboarding completo con `android input tap "txt=Continuar"`, tap por resource-id del diálogo de permisos y `android input tap "txt=Empezar a escuchar"`. `android layout --pretty` listó los textos; `android input text "quijote" "clz=EditText"` dejó el campo visible en «Sin resultados».
- L6 (visual): `android screen capture --output=...` generó PNGs en /tmp/opencode/ (cli-onboarding.png, cli-biblioteca3.png, cli-menu.png, cli-busqueda.png). El menú muestra solo Voces/Cola/Colecciones/Estadísticas/Ajustes: sin Gutenberg. Insets correctos (logo fuera de la barra de estado, FAB sobre la barra de gestos).
- L7 (docs): AGENTS.md tiene ahora la sección con roles, instalación, config del AVD, comandos reales y límites; inicio.md §5 apunta al mismo flujo. Sin cambios de código en este objetivo; sin commits.
