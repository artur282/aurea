package com.artur282.audilibros.data

/**
 * Estado de la conversión de un capítulo (ARQUITECTURA.md §7.2).
 *
 * Room lo persiste por su nombre (`PENDING`, `RUNNING`…), que es lo legible en
 * `sqlite3` y lo estable entre versiones: añadir un estado no renumera los que
 * ya están guardados.
 */
enum class JobState {
    PENDING,
    RUNNING,
    DONE,
    FAILED,

    /**
     * El audio publicado se liberó para respetar el límite de caché. Las rutas
     * (`audioPath`/`sidecarPath`) se limpian, pero el libro y el capítulo
     * siguen existiendo: el usuario puede reconvertirlo cuando quiera.
     */
    EVICTED,
}
