package com.artur282.audilibros.biblioteca

import com.artur282.audilibros.data.BookEntity
import com.artur282.audilibros.data.BookStatus
import com.artur282.audilibros.data.LibraryRow
import com.artur282.audilibros.data.ProgressEntity
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * El badge de una tarjeta se deriva de [LibraryRow] con una prioridad clara:
 * el aviso de OCR manda, luego la conversión en curso, luego el recuento de
 * capítulos.
 */
class EstadoLibroTest {

    @Test
    fun `un PDF sin capa de texto avisa de OCR aunque no tenga capitulos`() {
        assertEquals(
            EstadoLibro.RequiereOcr,
            estadoDe(fila(status = BookStatus.NEEDS_OCR, totalChapters = 0)),
        )
    }

    @Test
    fun `un capitulo convirtiendose muestra su porcentaje`() {
        assertEquals(
            EstadoLibro.Convirtiendo(42),
            estadoDe(fila(runningProgress = 42)),
        )
    }

    @Test
    fun `sin trabajo y sin capitulos terminados esta sin convertir`() {
        assertEquals(EstadoLibro.SinConvertir, estadoDe(fila()))
    }

    @Test
    fun `con todos los capitulos hechos esta listo`() {
        assertEquals(
            EstadoLibro.Listo,
            estadoDe(fila(doneChapters = 3, totalChapters = 3)),
        )
    }

    @Test
    fun `un libro empezado y sin terminar se puede continuar`() {
        assertEquals(EstadoLibro.Continuar, estadoDe(fila(progress = progreso())))
    }

    @Test
    fun `un libro terminado de escuchar esta escuchado`() {
        assertEquals(
            EstadoLibro.Escuchado,
            estadoDe(fila(progress = progreso(completed = true))),
        )
    }

    @Test
    fun `mientras convierte el badge de conversion manda sobre continuar`() {
        assertEquals(
            EstadoLibro.Convirtiendo(42),
            estadoDe(fila(runningProgress = 42, progress = progreso())),
        )
    }

    private fun progreso(completed: Boolean = false) = ProgressEntity(
        bookId = "libro",
        chapterIndex = 1,
        sentenceIndex = 4,
        positionMs = 30_000,
        updatedAt = 1L,
        completed = completed,
    )

    private fun fila(
        status: BookStatus = BookStatus.IMPORTED,
        runningProgress: Int? = null,
        doneChapters: Int = 0,
        totalChapters: Int = 1,
        progress: ProgressEntity? = null,
    ) = LibraryRow(
        book = BookEntity(
            id = "libro",
            title = "Libro",
            sourcePath = "sources/libro.epub",
            status = status,
            addedAt = 1L,
        ),
        runningProgress = runningProgress,
        doneChapters = doneChapters,
        totalChapters = totalChapters,
        progress = progress,
    )
}
