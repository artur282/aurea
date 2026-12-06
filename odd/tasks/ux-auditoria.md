# Correcciones de auditoría UX/UI — Áurea

Rama: `fix/ux-auditoria` · Estrategia de entrega: un commit por feature ligado a su issue · Runner: `./gradlew :app:testDebugUnitTest`

## Specs

### S1 — Navegación y shell (issue #17)
S1.1 El X del top bar que cierra la búsqueda debe limpiar la consulta; ningún cierre deja la rejilla filtrada sin campo visible.
S1.2 Atrás del sistema cierra la búsqueda, sale del modo selección y, en el paso 2 del onboarding, vuelve al paso 1.
S1.3 El menú ⋮ (Colecciones, Estadísticas, Diagnóstico) no se muestra en Reproductor, Lector ni Ajustes.
S1.4 La pestaña inferior que abre la cola se llama "Cola"; no compite con "Conversión" de Avanzado.
S1.5 El top bar del detalle muestra el título del libro en lugar de "Detalle".
S1.6 El mini player tiene un único target para abrir el reproductor y una acción para cerrarlo que detiene la reproducción.
S1.7 Los botones del top bar miden al menos 48dp.
S1.8 Si el primer arranque aún no se conoce, se muestra una pantalla de carga, no una Surface vacía.
S1.9 Aceptar el permiso de notificaciones completa el onboarding; denegarlo muestra una explicación y permite continuar.

### S2 — Biblioteca y detalle (issue #18)
S2.1 El detalle ofrece "Convertir todo" (todos los capítulos pendientes) sin depender del modo selección.
S2.2 El detalle tiene un CTA principal claro; "Escuchar muestra" vive en el selector de voz; las exportaciones se distinguen; "Guardar copia" pierde protagonismo.
S2.3 Borrar datos del libro deja de estar escondido en "Más": queda al final con su confirmación.
S2.4 Las etiquetas de las acciones se leen (10sp, sin mayúsculas forzadas) y el icono no duplica el anuncio de TalkBack.
S2.5 El aviso de voz ausente ofrece reintentar/descargar y se puede descartar.
S2.6 El modo selección se descubre (onLongClickLabel) y permite seleccionar todo.
S2.7 La píldora "Listo" no se repite; favorito va junto al título y no compite con la marca de selección.
S2.8 El informe de importación lista hasta 10 fallos y avisa si hay más.
S2.9 "Limpiar búsqueda y filtros" explicita que también restablece el filtro.
S2.10 El copy de importación explica el límite real de SAF.

### S3 — Reproductor, lector y read-along (issue #19)
S3.1 Las 6 acciones se reparten en dos filas de 3 y se explica por qué "Marcadores" está deshabilitado.
S3.2 El riel de progreso expone semantics de progreso/seek y área táctil de 48dp.
S3.3 El lector no apila dos "atrás"; la navegación de capítulo queda en el chip "Capítulos".
S3.4 El lector no repite un botón por párrafo; conserva el acceso fijo.
S3.5 El chip de auto-scroll es un toggle real y respeta tamaño/interlineado de Ajustes.
S3.6 El read-along tiene navegación de capítulo propia.
S3.7 Targets táctiles del reproductor a 48dp.
S3.8 La hoja de cola se presenta como "A continuación" y no lista capítulos anteriores.
S3.9 La hoja de velocidad dice "Listo" y ofrece "Cancelar" restaurando los valores iniciales.

### S4 — Conversión y voz (issue #20)
S4.1 La voz (~126 MB) sólo se descarga con consentimiento explícito desde el aviso de la Biblioteca.
S4.2 La pantalla de conversión acepta EPUB y PDF, los botones fluyen sin desbordar y el error se descarta.
S4.3 La cola global pide confirmación al vaciar completados y permite pausar/reanudar todo.
S4.4 La tarjeta técnica de cuota sólo aparece con trabajo pendiente.

### S5 — Ajustes, voces, colecciones y secundarias (issue #21)
S5.1 Las colecciones y etiquetas abren su contenido, permiten renombrar y agregar/quitar libros.
S5.2 La sección de pantallas de depuración ya no se expone en Ajustes.
S5.3 El catálogo de voces se virtualiza; "Todos" limpia la búsqueda; "Importar voz" deja de ser CTA primario.
S5.4 Almacenamiento pide confirmación antes de liberar o ajustar.
S5.5 Estadísticas muestra un estado vacío.
S5.6 Diagnóstico usa copy para usuario final (velocidad RTF y memoria explicadas).
S5.7 Ajustes permite repetir la introducción, abrir los permisos de la app y borrar todos los datos con confirmación.

## Tasks
- T1 S1.1–S1.9 · inline · commit `8e6e29b` · issue #17
- T2 S2.1–S2.10 · inline · commit `e2835b5` · issue #18
- T3 S3.1–S3.9 · inline · commit `8ca96aa` · issue #19
- T4 S4.1–S4.4 · inline · commit `f6ced0f` · issue #20
- T5 S5.1–S5.7 · inline · issue #21

## Log
L1 (2026-12-06): "haz todas las correcciones / recuerda al momento de hacer commit se hace por feature junto con su issue".
L2 (2026-12-06): implementadas las cinco olas; `:app:testDebugUnitTest` verde y `:app:compileDebugAndroidTestKotlin` compilado. Verificación instrumentada pendiente en dispositivo.
L3 (2026-12-06): merge a `main` `d398132` y release [v1.5.0](https://github.com/artur282/aurea/releases/tag/v1.5.0).
