package com.artur282.audilibros.biblioteca

import com.artur282.audilibros.conversion.ConversionStorage
import com.artur282.audilibros.data.BookEntity
import java.io.File

/**
 * Borra del disco todo lo que posee un libro: el origen copiado al importar,
 * la portada, el audio publicado con sus sidecars, el texto preparado y el
 * texto cacheado del modo lectura.
 *
 * Los sidecars JSON viven junto al audio (`audio/<bookId>/`), así que borrar
 * esa carpeta los elimina; los orígenes se buscan por prefijo para no dejar
 * restos de un cambio de formato. Las filas (libro, capítulos, cola, progreso,
 * marcadores y cruces) se borran aparte con `CASCADE` en Room.
 */
class BookDataCleaner(private val storage: ConversionStorage) {

    fun delete(book: BookEntity) {
        if (book.sourcePath.isNotBlank()) File(book.sourcePath).delete()
        book.coverPath?.let { ruta -> File(ruta).delete() }
        borrarOrigenesDe(book.id)
        File(storage.audioRoot, book.id).deleteRecursively()
        File(storage.stagedRoot, book.id).deleteRecursively()
        File(storage.readRoot, book.id).deleteRecursively()
    }

    private fun borrarOrigenesDe(bookId: String) {
        storage.sourcesRoot.listFiles()
            ?.filter { it.name.startsWith("$bookId.") }
            ?.forEach(File::delete)
    }
}
