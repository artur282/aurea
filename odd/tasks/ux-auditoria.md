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
S2.2 El detalle tiene un CTA principal claro; "Escuchar muestra" no duplica "Reproducir"; las dos exportaciones explican su diferencia; "Guardar copia" sale del flujo principal.
S2.3 Borrar datos del libro deja de ser la única opción escondida en "Más" y conserva confirmación.
S2.4 Las etiquetas de las acciones se leen (sin 8sp mayúsculas) y no duplican el anuncio de TalkBack.
S2.5 El aviso de voz ausente ofrece una acción para resolverlo y se puede descartar.
S2.6 El modo selección se descubre (pista de pulsación larga) y permite seleccionar todo.
S2.7 La píldora "Listo" no se repite en cada tarjeta; favorito y selección no comparten indicador.
S2.8 El informe de importación permite ver todos los fallos.
S2.9 "Limpiar búsqueda" no restablece el filtro en silencio.
S2.10 El copy de importación explica el límite real de SAF sin afirmar que Android no permite Descargas.

### S3 — Reproductor, lector y read-along (issue #19)
S3.1 La fila de acciones del reproductor no se aprieta en 360dp y explica por qué "Marcadores" está deshabilitado.
S3.2 El riel de progreso expone semantics de seek para TalkBack y área táctil suficiente.
S3.3 El lector no apila dos "atrás" ni duplica la navegación con el chip "Capítulos".
S3.4 El lector no repite un botón "Escuchar desde aquí" por párrafo; conserva el acceso fijo.
S3.5 El chip de auto-scroll del read-along es un toggle real y respeta tamaño/interlineado de Ajustes.
S3.6 El read-along tiene navegación de capítulo propia.
S3.7 Los targets táctiles del reproductor miden al menos 48dp.
S3.8 La hoja de cola permite reordenar o se presenta como "A continuación"; su chip "Todos" no incluye capítulos anteriores.
S3.9 La hoja de velocidad no sugiere un guardado inexistente y ofrece cancelar.

### S4 — Conversión y voz (issue #20)
S4.1 La app no descarga la voz (~126 MB) sin consentimiento explícito; se puede cancelar y se advierte sobre la red.
S4.2 La pantalla de conversión acepta EPUB y PDF, sus botones no desbordan y el error se puede descartar.
S4.3 La cola global pide confirmación al vaciar completados y permite pausar/reanudar.
S4.4 La tarjeta técnica de cuota horaria no se muestra sin trabajo.

### S5 — Ajustes, voces, colecciones y secundarias (issue #21)
S5.1 Las filas de colección/etiqueta abren su contenido y permiten renombrar y quitar libros.
S5.2 La sección de pantallas de depuración no se expone en Ajustes de usuario.
S5.3 El catálogo de voces se virtualiza; "Todos" limpia la búsqueda; "Importar voz" deja de ser el CTA principal.
S5.4 Almacenamiento pide confirmación antes de liberar o ajustar.
S5.5 Estadísticas muestra un estado vacío.
S5.6 Diagnóstico usa copy para usuario final.
S5.7 Ajustes permite repetir el onboarding, abrir los permisos de la app y borrar todos los datos.

## Tasks
- T1 S1.1–S1.9 · inline · commit `fix(navegacion)` · issue #17
- T2 S2.1–S2.10 · inline · commit `fix(biblioteca)` · issue #18
- T3 S3.1–S3.9 · inline · commit `fix(reproductor)` · issue #19
- T4 S4.1–S4.4 · inline · commit `fix(conversion)` · issue #20
- T5 S5.1–S5.7 · inline · commit `fix(ajustes)` · issue #21

## Log
L1 (2026-12-06): "haz todas las correcciones / recuerda al momento de hacer commit se hace por feature junto con su issue".
