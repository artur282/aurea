# Diseño de UI — Áurea v1 (guía para Figma)

> Documento vivo. Nace del inventario de láminas en `pantallas/**` y de los
> requisitos de `PLAN.md` (bloques A+B+C) y `ARQUITECTURA.md` (§8–11).
> Fecha: 2026-09-11. Cuando una corrección se aplique en Figma, se marca aquí.
> **2026-09-14 — implementado (fase 8):** las pantallas ya siguen las láminas;
> el estado real está en §9.
> **2026-12-05 — rediseño «Papel»:** se reemplaza el tema ámbar oscuro por la
> dirección elegida del prototipo B (papel cálido, tinta, verde bosque).
> **2026-12-06 — v1.4:** Dedo Libre, paletas de lectura, modo bolsillo, smart
> rewind, hero contextual y filtros de continuidad; detalle en
> `docs/experiencia-v1-4.md`.

---

## 1. Decisiones cerradas

| Tema | Decisión |
|---|---|
| Dirección visual | **Papel** (`docs/prototipos-rediseno/prototipo-b-papel.html`): papel cálido, tinta, verde bosque y terracota; bordes de tinta y sombras duras de riso |
| Tema | **Claro por defecto** (`ThemeMode.CLARO`); oscuro «papel nocturno» y «seguir al sistema» en Ajustes |
| Navegación | **Biblioteca · Conversión · Voces · Ajustes** en barra inferior; Colecciones, Estadísticas y Diagnóstico en el menú ⋮. El mini-player va sobre la barra |
| Alcance | **v1 completa (A+B+C)**: 14 frames base + hojas y notificaciones |
| Biblioteca | **Híbrido:** carrusel «Seguir leyendo» + rejilla de 2 columnas |
| Read-along | **El reproductor se transforma** (pestañas Portada ⇄ Read-along en la misma pantalla) |
| Idioma de la UI | Español |

---

## 2. Fundamentos (tokens)

- **Frame:** 360 × 780 dp, solo vertical, *edge-to-edge* (status bar 24 + gesture bar 24).
- **Paleta clara (defecto):**

| Rol | Valor |
|---|---|
| Fondo (papel) | `#EFE6D6` |
| Superficie / tarjeta | `#FBF6EA` |
| Tinta (texto y bordes) | `#1B1712` |
| Texto secundario | `#6F6352` |
| Verde bosque (primario) | `#26453A` |
| Terracota (secundario) | `#C0502E` |
| Arena (variante) | `#D8CEB6` |
| Mostaza (acento) | `#E8C170` |

- **Paleta oscura «papel nocturno»:** fondo `#17130F`, tarjeta `#211B15`,
  texto `#F1E7D8`, primario `#B7D3AE`, secundario `#E8A08A`, terciario `#E8C170`.
- **Tipografía:** Bricolage Grotesque (display/headline/title), Literata
  (body y lectura, interlineado 1.6), JetBrains Mono (labels, tiempos y sellos).
  Fuentes variables OFL en `app/src/main/res/font`; licencias en `docs/licencias/`.
- **Bordes y sombras:** trazo de tinta 1.5 dp; sombra dura desplazada 3 dp sin
  blur; radios 6–14 dp; hojas con radio 24 dp arriba.
- **Grid:** 8 dp (micro-paso 4), márgenes 20 dp en biblioteca, carátulas **2:3**,
  rejilla de **2 columnas**, targets ≥ 48 dp.
- **Hojas:** radio superior 24 dp, asa 32×3 en tinta, scrim cálido.

---

## 3. Mapa de navegación

```
Biblioteca (inicio)
├── Detalle del libro
│     ├── Reproductor ⇄ Read-along (pestañas Portada / Read-along)
│     ├── Editar metadatos
│     ├── Cola de reproducción (hoja)
│     ├── Índice de capítulos (hoja)
│     ├── Marcadores del libro
│     └── Selector de voz (hoja)
├── Importar (SAF del sistema → revisión)
├── Colecciones y etiquetas
├── Voces (catálogo + cola de conversión)
├── Estadísticas e historial
└── Ajustes → Diccionario de pronunciación
Mini-player persistente sobre todo el árbol (excepto reproductor y read-along)
Hojas: velocidad · temporizador · capítulos · cola · nota de marcador · voz del libro
```

---

## 4. Inventario de pantallas (14 frames base)

| # | Lámina (carpeta en `pantallas/`) | Estado |
|---|---|---|
| 1 | `biblioteca_audilibros` | ✅ sólida |
| 2 | `detalle_del_libro_audilibros` | ✅ sólida |
| 3 | `importar_libros_revisi_n_y_ocr` | 🔧 recortar OCR |
| 4 | `reproductor_cl_sico_portada_audilibros` | ✅ sólida |
| 5 | `reproductor_read_along_audilibros` | ✅ sólida |
| 6 | `voces_y_cola_de_conversi_n_audilibros` | ✅ canónica (frases + 6 h) |
| 7 | `cat_logo_de_voces_audilibros` | 🔧 añadir borrado |
| 8 | `marcadores_y_notas_ficciones` | ✅ sólida |
| 9 | `editar_metadatos_audilibros` | ✅ sólida |
| 10 | `colecciones_y_etiquetas_audilibros` | 🔧 recortar reglas |
| 11 | `estad_sticas_e_historial_audilibros` | ✅ sólida |
| 12 | `ajustes_y_diccionario_audilibros` | 🔧 chips de velocidad |
| 13 | `diccionario_de_pronunciaci_n_audilibros` | 🔧 sin "IA" |
| 14 | `primer_arranque_y_permisos_audilibros` | ✅ sólida |
| — | `biblioteca_estado_vac_o_audilibros` | 🔧 sin pestañas ni TXT |
| — | `plantillas_de_notificaci_n_android_audilibros` | 🔧 progreso en frases |
| — | `l_mina_ui_kit_componentes_m3_audilibros` | 🔧 mover telemetría a v2 |
| — | `audilibros_logo`, `audilibros_dark_material` | ✅ kit y marca |

Hojas y modales: `modal_selector_de_voz`, `modal_temporizador_de_apagado`,
`modal_velocidad_y_temporizador`, `modal_de_progreso_de_importaci_n_y_ocr`,
`modal_cola_de_reproducci_n`, `modal_crear_marcador_y_nota`,
`modal_ndice_de_cap_tulos` (renombrar carpeta a `modal_indice_de_capitulos`).

---

## 5. Correcciones por lámina (checklist para Figma)

### Transversales a todas
- [ ] **Sin pestañas:** eliminar la barra inferior de Biblioteca/Voces/Estadísticas/Ajustes (`biblioteca_estado_vac_o`); su acceso queda en el menú ⋮.
- [ ] **Sin icono de cuenta/perfil** en barras superiores (la app no tiene cuentas).
- [ ] **Cabeceras coherentes:** varias láminas muestran "Reproductor Read Along" o "Voces Y Cola" en pantallas que no lo son. Título = pantalla real.
- [ ] **Unificar "marcas" / "citas" / "marcadores"** → siempre **Marcadores**.
- [ ] **Progreso de conversión siempre en frases** (p. ej. `142/320 frases`), nunca en caracteres ni bloques/párrafos.

### `biblioteca_audilibros`
- [ ] Quitar icono de cuenta.
- [ ] Mantener: carrusel, chips (Todos/Convirtiendo/Sin convertir/Listo/Escuchados/Favoritos), orden, 3 columnas 2:3, badges de estado, FAB Importar, mini-player.
- [ ] Añadir estado **"sin resultados de búsqueda"**.

### `biblioteca_estado_vac_o_audilibros`
- [ ] Quitar **pestañas inferiores**.
- [ ] Quitar "**o TXT**": v1 importa **EPUB y PDF**.
- [ ] Mantener CTA "Importar primer libro" y "Cargar libro de prueba".
- [ ] "IPA/SAMPA en tiempo real" → suavizar a "diccionario de pronunciación local".

### `detalle_del_libro_audilibros`
- [ ] Quitar icono de cuenta.
- [ ] Mantener acciones Anclar · Voz · Marcadores · Editar · Más y la tarjeta de conversión con aviso OCR.

### `importar_libros_revisi_n_y_ocr`
- [ ] **Q8:** sin OCR en v1. El PDF sin capa de texto solo muestra **aviso** ("Requiere OCR — no soportado en v1"); eliminar "Configurar OCR" y el toggle "Ejecutar OCR neuronal al importar".
- [ ] Mantener: metadatos detectados, duplicados (Conservar/Sobrescribir), lote con recuento, voz por defecto.

### `modal_de_progreso_de_importaci_n_y_ocr_audilibros`
- [ ] Convertir en **"Progreso de importación"** (extracción y análisis); eliminar la transcripción OCR página a página.
- [ ] Mantener cola de archivos y minimizar a segundo plano.

### `reproductor_cl_sico_portada_audilibros`
- [ ] Cabecera "Reproductor" (no "Read Along"); pestañas **Portada | Read-along** ✅.
- [ ] Mantener transporte (10/30 s, prev/next), slider con tiempos, fila Velocidad · Sueño · Capítulos · Voz · Marcadores.

### `reproductor_read_along_audilibros`
- [ ] Mantener frase resaltada, atenuación del resto, chip "Auto-scroll activo", tap-para-saltar y transporte compacto.
- [ ] Modo "palabra por palabra" queda como variante v2 (el plan es por frase).

### `voces_y_cola_de_conversi_n_audilibros` (canónica de conversión)
- [ ] Añadir estado **"Reanudar"** (pausada / tras cierre o timeout) además de Pausar/Cancelar.
- [ ] Mantener **límite 6 h/24 h** ("4 h 15 m de 6 h"), progreso en frases, cola con OCR pendiente, almacenamiento y "Importar modelo (.onnx/.bin)".
- [ ] "Descargas solo por Wi-Fi": mantener (la única red es la descarga manual de voces); no usarlo para nada de la biblioteca ni de la síntesis.

### `cat_logo_de_voces_audilibros`
- [ ] Añadir acción **Borrar modelo** (el plan lo exige) y el tamaño antes de borrar.
- [ ] Añadir **selector de hablante (`speaker_id`)** para modelos multi-voz (p. ej. sharvard, 2 hablantes).
- [ ] Mover "Calibración y Benchmark NPU" a **v2**.

### `cola_de_conversi_n_audilibros` (telemetría)
- [ ] **No es pantalla de v1**: telemetría de NPU, consola de inferencia, export de log → laboratorio v2.
- [ ] Su contenido útil (cola, progreso, pausa) ya vive en `voces_y_cola_de_conversi_n`.

### `modal_crear_marcador_y_nota_audilibros`
- [ ] Quitar **"Sincronizar con Obsidian"** (fuera de alcance).
- [ ] "Transcripción asistida por IA" → "Fragmento de texto narrado".
- [ ] Mantener nota personal, ajuste ±1/5 s, etiquetas y "Guardar Marcador".

### `diccionario_de_pronunciaci_n_audilibros`
- [ ] Quitar **"Asistente Fonético IA"**; el diccionario es local y manual (reglas texto→texto y fonéticas).
- [ ] Mantener reglas por libro/global, probar, editar/borrar.

### `colecciones_y_etiquetas_audilibros`
- [ ] "Reglas de Colección Inteligente" y auto-agrupado → **v2**; mantener creación manual, series y etiquetas.

### `ajustes_y_diccionario_audilibros`
- [ ] Chips de velocidad por defecto: añadir **0,5×** y **3,0×** (rango del plan).
- [ ] Mantener rebobinar al reanudar (5/10/15/30), saltar silencios, tema, tamaño de texto, caché 4 GB, borrado de escuchados, GPL-3.0.
- [ ] `ajustes_generales_audilibros` es duplicado → **eliminar una de las dos**.

### `plantillas_de_notificaci_n_android_audilibros`
- [ ] Notificación de conversión: progreso en **frases** (no "bloques/párrafos"); mantener Pausar/Cancelar.
- [ ] Notificación de reproducción: mantener MediaStyle con transporte y carátula.

### `l_mina_ui_kit_componentes_m3_audilibros`
- [ ] Quitar "Hardware Telemetry Card" → v2.
- [ ] Añadir al kit: botón **Reanudar**, estado **voz borrable**, estado **sin resultados**.
- [ ] Mantener: MiniPlayer, scrubber, VoiceCard, ChapterRow, BookCard, chips, tokens.

### Extras → laboratorio v2 (no borrar, etiquetar)
Gamificación semanal · reglas inteligentes · pitch/pausas por voz · agitar para +5 min ·
telemetría NPU · consola de inferencia · Obsidian · asistente fonético IA ·
ecualizador de voz · "palabra por palabra" · export M4B.

---

## 6. Estados por entidad (variantes a dibujar primero)

| Entidad | Estados |
|---|---|
| Libro | `IMPORTED` · `NEEDS_OCR` (solo aviso) · `PENDING` · `CONVERTING %` · `READY` · `PLAYED` · `ERROR` |
| Capítulo | pendiente ○ · convirtiendo ◌ % · listo ✓ · escuchado ✓✓ · error ⚠ |
| Conversión | en curso · pausada · reanudable · límite 6 h · error |
| Voz | descargada · descargando % · no descargada · importada por cable (.onnx) |
| Búsqueda | resultados · sin resultados · biblioteca vacía |

---

## 7. Checklist de aceptación de la UI (contra `PLAN.md`)

- [ ] Reanudar muestra posición concreta (capítulo + tiempo) y el read-along resalta la frase activa.
- [ ] La conversión es pausable/cancelable/reanudable y muestra frases hechas/totales.
- [ ] El límite 6 h/24 h es visible en la pantalla de conversión.
- [ ] El almacenamiento muestra cuota (4 GB), uso y "liberar audio".
- [ ] No hay ninguna llamada de red visible salvo la descarga manual de voces; el reproductor indica "Sin conexión".
- [ ] Existe aviso claro para PDF sin capa de texto, sin prometer OCR.
- [ ] Ninguna pantalla usa pestañas inferiores.

---

## 8. Próximos pasos

1. Revisar este documento (ajustes de criterio).
2. Aplicar las correcciones en las láminas y pasar el resultado a Figma como plano definitivo.
3. Al construir cada fase, este documento es la referencia de UI; si una decisión cambia, se actualiza aquí en el mismo commit que el código.

---

## 9. Estado de implementación (fase 8 — 2026-09-14)

**Fundaciones**
- Tipografía: **Bricolage Grotesque** (display/títulos), **Literata** (cuerpo y
  lectura) y **JetBrains Mono** (labels, tiempos y sellos), variables y OFL en
  `docs/licencias/`; escala token a token en `ui/theme/Type.kt`; tiempos con
  cifras tabulares (`EstiloTiempo`).
- Kit de UI en `ui/kit/`: `ChipFiltro`, `BadgeEstado`, `BarraProgreso`, botones
  primario/tonal/contorno, `CabeceraSeccion`, `EstadoVacio`, `HojaBase` (radio 24 dp
  y asa 32×4), `TarjetaSeccion`, `AccionIcono`, shimmer propio (sin Accompanist).
- Portadas con **Coil 3** (`PortadaLibro`, crossfade y caché) y **Palette** para el
  degradado del reproductor (`calcularPaletaPortada`).
- Iconos: 158 Material Symbols Rounded generados por
  `tools/descargar_iconos_material.py` → `res/drawable/ic_*.xml` (sin
  `material-icons-extended`).
- Marca: `tools/generar_marca.py` genera logo de cabecera, iconos adaptativos
  (fondo `#12100D`, monocromo), respaldos por densidad y el icono pequeño de la
  notificación de Media3.

**Pantallas**: Biblioteca (cabecera de sesión + tarjeta «Seguir leyendo» con ondas +
chips + rejilla de 2 columnas con sellos de estado), Detalle, Reproductor (tinte
sutil de Palette, scrubber con buffer), Read-along, hojas de
velocidad/temporizador/capítulos/cola/marcadores/voz, Voces y conversión,
Estadísticas, Ajustes, Diccionario, Lector y Open Library. Mini-player verde con
borde de tinta y sombra dura.

**Rediseño Papel (2026-12-05)**: se reemplazó el tema ámbar oscuro por la
dirección Papel del prototipo B; el modo claro es el defecto y el oscuro es
«papel nocturno». Capturas reales en `docs/rediseno-papel/`.

**Pantallas nuevas**: `colecciones` (colecciones/etiquetas/series con crear y
borrar; `ConteoPorColeccion` en `:data`) y `primer_arranque` (bienvenida de dos
pasos + permiso de notificaciones; flag `primer_arranque_completado` en DataStore;
la petición automática de `POST_NOTIFICATIONS` de `MainActivity` se retiró).

**Correcciones aplicadas sobre las láminas**: sin pestañas inferiores, sin icono de
cuenta, sin OCR ni «IA» (diccionario local y manual, «Fragmento de texto narrado»),
progreso de conversión en frases (la cola mantiene `%` mientras el `Job` solo
exponga eso), límite 6 h/24 h visible, 0,5×–3,0× en Ajustes, «Reanudar» en
conversión, sin telemetría NPU (v2).

**Pendiente**: aceptación visual en el S23 pantalla a pantalla contra `screen.png`,
y ejecutar los instrumentados en el dispositivo (los tests se actualizaron y
compilan; la ejecución queda para la oleada con teléfono).
